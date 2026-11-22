package com.tripqot.app.data

import android.util.Base64
import android.util.Log
import com.google.gson.JsonParser
import com.tripqot.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** AI(OpenAI 視覚モデル)が写真から判定した地点情報 */
data class RecognizedPlace(
    val name: String?,
    val address: String?,
    val country: String?,
    /** 既存の spotType に合わせた値。宿泊施設なら "hotel"、それ以外は "" */
    val spotType: String,
    val latitude: Double?,
    val longitude: Double?,
    /** 写真内容から生成した地点の紹介文 */
    val description: String?,
    val confidence: Double,
)

/**
 * 写真1枚を視覚モデル(OpenAI Chat Completions)へ送り、写っている場所を推定する。
 * EXIF に GPS が無い写真でも、画像の内容から地名・住所・国・紹介文を補完するために使う。
 *
 * API キーはビルド時に BuildConfig へ埋め込まれる(keystore.properties 由来)。
 * 未設定の場合 [isConfigured] が false となり、呼び出し側は認識をスキップする。
 */
object PhotoAiRecognizer {

    private const val TAG = "PhotoAiRecognizer"
    private const val ENDPOINT = "https://api.openai.com/v1/chat/completions"

    /** 認識に使う画像の上限(圧縮済み JPEG でも肥大化を防ぐ) */
    private const val MAX_IMAGE_BYTES = 1_500_000

    /** 一時的な通信失敗に備えた再試行回数 */
    private const val MAX_ATTEMPTS = 2

    /** API キーが設定されているか */
    val isConfigured: Boolean get() = BuildConfig.OPENAI_API_KEY.isNotBlank()

    private const val SYSTEM_PROMPT =
        "あなたは旅行写真を解析する専門家です。写真に写っている場所を特定し、指定されたJSONのみを返します。"

    private const val USER_PROMPT =
        "この写真に写っている観光地・施設・場所を特定してください。出力は次のJSON形式のみで、前後に説明文や" +
            "コードブロックを付けないでください。\n" +
            "{\"placeName\":\"場所名(日本語。特定できなければ空文字)\",\"address\":\"住所(日本語。不明なら空文字)\"," +
            "\"country\":\"国名(日本語。不明なら空文字)\",\"category\":\"観光|食事|宿泊|自然|買い物|その他\"," +
            "\"latitude\":緯度(数値。不明ならnull),\"longitude\":経度(数値。不明ならnull)," +
            "\"description\":\"この場所の1〜2文の紹介(日本語)\",\"confidence\":0.0〜1.0の数値}\n" +
            "placeName は分かる範囲で最も具体的な名称を入れてください。施設名まで特定できなくても、" +
            "写っている街・地域・都道府県・国名(例:「京都市」「北海道」「フランス」)を必ず入れてください。" +
            "人物の写真や料理の接写など、場所の手がかりが全く無い写真のみ placeName を空文字にしてください。"

    /** 撮影地点の座標が分かっている場合は、その情報も手がかりとして与える */
    private fun userPrompt(latitude: Double?, longitude: Double?): String =
        if (latitude != null && longitude != null) {
            "この写真は緯度 $latitude ・経度 $longitude 付近で撮影されました。この座標も参考に特定してください。\n" +
                USER_PROMPT
        } else {
            USER_PROMPT
        }

    /**
     * 圧縮済み JPEG から地点を推定する。失敗・未設定時は null を返す(呼び出し側は EXIF 由来の情報をそのまま使う)。
     * [latitude] / [longitude] は EXIF の GPS(あれば AI の手がかりとして使う)。
     */
    suspend fun recognize(
        file: File,
        latitude: Double? = null,
        longitude: Double? = null,
    ): RecognizedPlace? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        if (!file.exists() || file.length() == 0L || file.length() > MAX_IMAGE_BYTES) return@withContext null
        try {
            val base64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val body = buildRequestBody(base64, latitude, longitude)
            for (attempt in 1..MAX_ATTEMPTS) {
                val content = requestCompletion(body)
                if (content != null) {
                    val parsed = parsePlace(content)
                    if (parsed == null) Log.w(TAG, "place not recognized: ${content.take(200)}")
                    return@withContext parsed
                }
                if (attempt < MAX_ATTEMPTS) {
                    Log.w(TAG, "recognize attempt $attempt failed, retrying")
                    Thread.sleep(600L * attempt)
                }
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "recognize failed: ${e.message}")
            null
        }
    }

    private fun buildRequestBody(base64: String, latitude: Double?, longitude: Double?): String {
        val sb = StringBuilder()
        sb.append("{\"model\":\"").append(escape(BuildConfig.OPENAI_VISION_MODEL)).append("\",\"messages\":[")
        sb.append("{\"role\":\"system\",\"content\":\"").append(escape(SYSTEM_PROMPT)).append("\"},")
        sb.append("{\"role\":\"user\",\"content\":[")
        sb.append("{\"type\":\"text\",\"text\":\"").append(escape(userPrompt(latitude, longitude))).append("\"},")
        sb.append("{\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64,")
            .append(base64).append("\"}}")
        sb.append("]}]}")
        return sb.toString()
    }

    private fun escape(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (c in value) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        return sb.toString()
    }

    /** Chat Completions を呼び出し、assistant の content を返す */
    private fun requestCompletion(jsonBody: String): String? {
        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
        }
        try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "OpenAI error $code: ${text.take(300)}")
                return null
            }
            val root = JsonParser.parseString(text).asJsonObject
            val choices = root.getAsJsonArray("choices") ?: return null
            if (choices.size() == 0) return null
            val message = choices[0].asJsonObject.getAsJsonObject("message") ?: return null
            val content = message.get("content")
            if (content == null || content.isJsonNull) return null
            return content.asString
        } finally {
            conn.disconnect()
        }
    }

    /** モデルが返した JSON(コードブロック等を含む場合あり)から地点情報を取り出す */
    private fun parsePlace(raw: String): RecognizedPlace? {
        val json = extractJsonObject(raw) ?: return null
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return null

        fun str(key: String): String? {
            val el = obj.get(key) ?: return null
            if (el.isJsonNull) return null
            val v = el.asString.trim()
            return if (v.isEmpty() || v == "null") null else v
        }

        fun dbl(key: String): Double? {
            val el = obj.get(key) ?: return null
            if (el.isJsonNull || !el.isJsonPrimitive) return null
            return runCatching { el.asDouble }.getOrNull()
        }

        val name = str("placeName")
        val category = str("category")
        val spotType = when {
            category == null -> ""
            category.contains("宿泊") || category.contains("ホテル") -> "hotel"
            else -> ""
        }
        val description = str("description")
        val address = str("address")
        val country = str("country")
        if (name == null && description == null && address == null) return null
        return RecognizedPlace(
            name = name,
            address = address,
            country = country,
            spotType = spotType,
            latitude = dbl("latitude"),
            longitude = dbl("longitude"),
            description = description,
            confidence = dbl("confidence") ?: 0.0,
        )
    }

    /** ```json ... ``` などの装飾を取り除き、最初の { から最後の } までを返す */
    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }
}
