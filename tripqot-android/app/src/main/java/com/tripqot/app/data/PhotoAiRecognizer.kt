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
    /** 写真内容から作成した旅行小記(場所が分かれば歴史・伝説を交えた風趣ある紹介) */
    val note: String?,
    val confidence: Double,
    /** 最寄り駅(分かれば)。不明なら null */
    val nearestStation: String? = null,
    /** 営業開始時刻(例: 09:00)。不明なら null */
    val businessHourOpen: String? = null,
    /** 営業終了時刻(例: 18:00)。不明なら null */
    val businessHourClose: String? = null,
)

/**
 * 写真(地点ごとの複数枚)を視覚モデル(OpenAI Chat Completions)へ送り、写っている場所を推定する。
 * EXIF に GPS が無い写真でも、画像の内容から地名・住所・国・旅行小記を補完するために使う。
 *
 * API キーはビルド時に BuildConfig へ埋め込まれる(keystore.properties 由来)。
 * 未設定の場合 [isConfigured] が false となり、呼び出し側は認識をスキップする。
 */
object PhotoAiRecognizer {

    private const val TAG = "PhotoAiRecognizer"
    private const val ENDPOINT = "https://api.openai.com/v1/chat/completions"

    /** 認識に使う画像の上限(圧縮済み JPEG でも肥大化を防ぐ) */
    private const val MAX_IMAGE_BYTES = 1_500_000

    /** 1リクエストで送る画像の最大枚数(同じ地点の写真をまとめて旅行小記に反映する) */
    private const val MAX_IMAGES_PER_REQUEST = 3

    /** 一時的な通信失敗に備えた再試行回数 */
    private const val MAX_ATTEMPTS = 2

    /** API キーが設定されているか */
    val isConfigured: Boolean get() = BuildConfig.OPENAI_API_KEY.isNotBlank()

    private const val SYSTEM_PROMPT =
        "あなたは旅行写真を解析し、場所の歴史や伝説を風趣ある言葉で語る旅行案内人です。" +
            "写真に写っている場所を特定し、旅行小記を作成して、指定されたJSONのみを返します。" +
            "アプリが扱う旅程は最大14泊(15日間)までです。1地点の紹介として書いてください。"

    private const val USER_PROMPT =
        "これらの写真に写っている観光地・施設・場所を特定し、旅行小記を作成してください。" +
            "旅程全体は最大14泊(15日間)想定で、地点名・小記は1スポット分として書いてください。" +
            "最重要: placeName / address / nearestStation を空にしないこと。" +
            "看板・標識・建物・風景・料理の店名などから推測し、施設名が不明でも市区町村や地域名を placeName に入れてください。" +
            "最寄り駅が分からなくても、地域の代表駅や写真から推測できる駅名を nearestStation に入れてください。\n" +
            "出力は次のJSON形式のみで、前後に説明文やコードブロックを付けないでください。\n" +
            "{\"placeName\":\"場所名(日本語。必須)\",\"address\":\"住所(日本語。分かる範囲で必須)\"," +
            "\"country\":\"国名(日本語。不明なら空文字)\",\"category\":\"観光|食事|宿泊|自然|買い物|その他\"," +
            "\"latitude\":緯度(数値。不明ならnull),\"longitude\":経度(数値。不明ならnull)," +
            "\"nearestStation\":\"最寄り駅名(日本語。路線名があれば併記可)\"," +
            "\"businessHourOpen\":\"営業開始(HH:mm。不明なら空文字)\"," +
            "\"businessHourClose\":\"営業終了(HH:mm。不明なら空文字)\"," +
            "\"note\":\"旅行小記(日本語・風趣ある文体。3〜6文程度)\",\"confidence\":0.0〜1.0の数値}\n" +
            "placeName は施設名 > 観光地名 > 市区町村 > 都道府県 の優先で最も具体的な名称を入れてください。" +
            "人物や料理の接写でも、店名・背景の標識から推測できる名称を書いてください。\n" +
            "address は都道府県から始まる日本語住所を優先。nearestStation は駅名のみでも可。\n" +
            "note は場所が特定できたかどうかに関わらず必ず記入してください。\n" +
            "【noteの書き方】場所が特定できた場合は最優先で次を書いてください:" +
            "(1)その場所の歴史的背景の簡潔な紹介、" +
            "(2)関連する名所・見どころと、そこにまつわる歴史エピソード、" +
            "(3)分かれば野史・伝承・伝説・逸話。" +
            "文体は堅い教科書調ではなく、旅の案内人が語るような風趣・ユーモアを交えた日本語で。" +
            "事実と伝承は混ぜず、伝承は「伝わるところでは」「伝説では」などと明示すること。" +
            "場所が特定できない場合のみ、写っている風景・料理・その場の様子を一人称の日記調で2〜3文書いてください。"

    /** 撮影地点の座標が分かっている場合は、その情報も手がかりとして与える */
    private fun userPrompt(latitude: Double?, longitude: Double?): String =
        if (latitude != null && longitude != null) {
            "この写真は緯度 $latitude ・経度 $longitude 付近で撮影されました。この座標も参考にしてください。\n" +
                USER_PROMPT
        } else {
            USER_PROMPT
        }

    /**
     * 写真から組み立てた地点一覧をもとに、旅程の短い説明文を生成する。
     * 目的・日程・特徴を含め、日本語 2〜4 文。失敗時は null。
     */
    suspend fun summarizeTrip(
        daysLabel: String,
        startAt: String,
        spotLines: List<String>,
        prefectures: List<String>,
    ): String? = withContext(Dispatchers.IO) {
        if (!isConfigured || spotLines.isEmpty()) return@withContext null
        val spotsText = spotLines.take(40).joinToString("\n") { "- $it" }
        val prefText = prefectures.joinToString("、").ifBlank { "不明" }
        val prompt =
            "次の旅程情報から、旅行プランの短い説明文を日本語で作成してください。" +
                "目的・日程の概要・旅の特徴を含め、2〜4文で書いてください。" +
                "誇張や事実にない情報は避け、地点名から自然に要約してください。\n" +
                "日程:$daysLabel / 出発日:$startAt / 都道府県:$prefText\n" +
                "地点一覧:\n$spotsText\n" +
                "出力は次のJSONのみ:\n" +
                "{\"description\":\"説明文\"}"
        try {
            val body = buildTextRequestBody(prompt)
            for (attempt in 1..MAX_ATTEMPTS) {
                val content = requestCompletion(body) ?: continue
                val json = extractJsonObject(content) ?: continue
                val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull()
                val desc = obj?.get("description")?.asString?.trim().orEmpty()
                if (desc.isNotBlank()) return@withContext desc.take(800)
                if (attempt < MAX_ATTEMPTS) Thread.sleep(400L * attempt)
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "summarizeTrip failed: ${e.message}")
            null
        }
    }

    private fun buildTextRequestBody(userText: String): String {
        val model = BuildConfig.OPENAI_SEARCH_MODEL
            .takeIf { it.isNotBlank() }
            ?: BuildConfig.OPENAI_VISION_MODEL
        return "{\"model\":\"${escape(model)}\",\"messages\":[" +
            "{\"role\":\"system\",\"content\":\"${escape("あなたは旅行プランの説明文を書く編集者です。指定JSONのみ返します。")}\"}," +
            "{\"role\":\"user\",\"content\":\"${escape(userText)}\"}" +
            "]}"
    }

    /**
     * 圧縮済み JPEG(同じ地点の複数枚)から地点と旅行小記を推定する。
     * 失敗・未設定時は null を返す(呼び出し側は EXIF 由来の情報をそのまま使う)。
     * [latitude] / [longitude] は EXIF の GPS(あれば AI の手がかりとして使う)。
     */
    suspend fun recognize(
        files: List<File>,
        latitude: Double? = null,
        longitude: Double? = null,
    ): RecognizedPlace? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        val usable = files
            .filter { it.exists() && it.length() > 0L && it.length() <= MAX_IMAGE_BYTES }
            .take(MAX_IMAGES_PER_REQUEST)
        if (usable.isEmpty()) return@withContext null
        try {
            val images = usable.map { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
            val body = buildRequestBody(images, latitude, longitude)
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

    private fun buildRequestBody(base64Images: List<String>, latitude: Double?, longitude: Double?): String {
        val sb = StringBuilder()
        sb.append("{\"model\":\"").append(escape(BuildConfig.OPENAI_VISION_MODEL)).append("\",\"messages\":[")
        sb.append("{\"role\":\"system\",\"content\":\"").append(escape(SYSTEM_PROMPT)).append("\"},")
        sb.append("{\"role\":\"user\",\"content\":[")
        sb.append("{\"type\":\"text\",\"text\":\"").append(escape(userPrompt(latitude, longitude))).append("\"}")
        base64Images.forEach { base64 ->
            sb.append(",{\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64,")
                .append(base64).append("\"}}")
        }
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
            // 一部モデルは content を配列で返す
            return when {
                content.isJsonPrimitive -> content.asString
                content.isJsonArray -> content.asJsonArray.joinToString("") { el ->
                    when {
                        el.isJsonPrimitive -> el.asString
                        el.isJsonObject -> el.asJsonObject.get("text")?.asString.orEmpty()
                        else -> ""
                    }
                }.ifBlank { return null }
                else -> null
            }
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
            val v = when {
                el.isJsonPrimitive -> {
                    val p = el.asJsonPrimitive
                    when {
                        p.isString -> p.asString
                        p.isNumber -> p.asString
                        p.isBoolean -> p.asBoolean.toString()
                        else -> p.toString()
                    }
                }
                else -> null
            }?.trim()
            return if (v.isNullOrEmpty() || v == "null" || v == "不明" || v == "なし") null else v
        }

        fun dbl(key: String): Double? {
            val el = obj.get(key) ?: return null
            if (el.isJsonNull || !el.isJsonPrimitive) return null
            return runCatching { el.asDouble }.getOrNull()
        }

        // モデルによって placeName / name のキーが揺れるため両方受ける
        val name = str("placeName") ?: str("name")
        val category = str("category")
        val spotType = when {
            category == null -> ""
            category.contains("宿泊") || category.contains("ホテル") -> "hotel"
            else -> ""
        }
        val note = str("note")
        val address = str("address")
        val country = str("country")
        val station = str("nearestStation") ?: str("station")
        if (name == null && note == null && address == null) return null
        // 名称が空でも住所の先頭から仮の地点名を補う(編集画面で名称が空のまま残るのを防ぐ)
        val resolvedName = name ?: address?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
        return RecognizedPlace(
            name = resolvedName,
            address = address,
            country = country,
            spotType = spotType,
            latitude = dbl("latitude"),
            longitude = dbl("longitude"),
            note = note,
            confidence = dbl("confidence") ?: 0.0,
            nearestStation = station,
            businessHourOpen = normalizeHour(str("businessHourOpen")),
            businessHourClose = normalizeHour(str("businessHourClose")),
        )
    }

    /** 営業時間を HH:mm っぽい文字列に正規化(取れなければ null) */
    private fun normalizeHour(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val m = Regex("""(\d{1,2})\s*[:：]\s*(\d{2})""").find(raw.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return "%02d:%02d".format(h, min)
    }

    /** ```json ... ``` などの装飾を取り除き、最初の { から最後の } までを返す */
    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }
}
