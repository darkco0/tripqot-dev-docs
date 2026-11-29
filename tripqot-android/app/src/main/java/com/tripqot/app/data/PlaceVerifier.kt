package com.tripqot.app.data

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.tripqot.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Semaphore

/** ネット検索で照合した地点情報。source は照合元("openai" / "osm")。 */
data class VerifiedPlace(
    val name: String?,
    val address: String?,
    val country: String?,
    val source: String,
    val nearestStation: String? = null,
    val businessHourOpen: String? = null,
    val businessHourClose: String? = null,
)

/**
 * AI が写真から推定した地点を、ネット検索で照合する。
 * 1) OpenAI(ネット検索対応モデル)で照合 → 2) OpenStreetMap の地理コーディングで照合。
 * どちらも失敗した場合は null を返し、呼び出し側は AI 推定値のまま使う。
 *
 * API キーはビルド時に BuildConfig へ埋め込まれる(keystore.properties 由来)。
 */
object PlaceVerifier {

    private const val TAG = "PlaceVerifier"
    private const val OPENAI_ENDPOINT = "https://api.openai.com/v1/chat/completions"
    private const val NOMINATIM_SEARCH = "https://nominatim.openstreetmap.org/search"
    private const val NOMINATIM_REVERSE = "https://nominatim.openstreetmap.org/reverse"
    private const val USER_AGENT = "tripqot-app/1.0 (+https://tripqot.com)"
    private const val MAX_ADDRESS_LENGTH = 120

    /** Nominatim は 1req/s 制限があるため直列化する */
    private val osmGate = Semaphore(1)

    private val searchModel: String
        get() = BuildConfig.OPENAI_SEARCH_MODEL.ifBlank { BuildConfig.OPENAI_VISION_MODEL }

    /**
     * web_search_options に対応しているか。一部のモデル/エンドポイントは未対応で 400 を返すため、
     * 一度判明したら以降はパラメータ無しで呼び出して無駄なリクエストを避ける。
     * null = 未判定。
     */
    @Volatile
    private var webSearchSupported: Boolean? = null

    /** 地点をネット検索で照合する。照合できなければ null。 */
    suspend fun verify(place: RecognizedPlace): VerifiedPlace? = withContext(Dispatchers.IO) {
        val byOpenAi = if (BuildConfig.OPENAI_API_KEY.isNotBlank()) {
            runCatching { verifyByOpenAi(place) }.getOrNull()
        } else {
            null
        }
        // OpenAI の照合で名称が得られなかった場合は、地理コーディング(名称検索 → 座標の逆引き)でも照合する
        val byOsm = if (byOpenAi?.name.isNullOrBlank()) {
            runCatching { verifyByGeocoding(place) }.getOrNull()
        } else {
            null
        }
        byOpenAi?.takeIf { !it.name.isNullOrBlank() } ?: byOsm ?: byOpenAi
    }

    // ------------------------------------------------------------ OpenAI(ネット検索)

    private const val SYSTEM_PROMPT =
        "あなたは旅行地点の情報をネット検索で照合する専門家です。指定されたJSONのみを返します。"

    private fun buildOpenAiBody(place: RecognizedPlace, useWebSearch: Boolean): String {
        val prompt = StringBuilder()
        prompt.append("次の地点情報をネット検索で確認し、正しい名称・住所・国名・最寄り駅・営業時間に直してください。\n")
        prompt.append("名称: ").append(place.name.orEmpty()).append('\n')
        prompt.append("住所: ").append(place.address.orEmpty()).append('\n')
        prompt.append("国名: ").append(place.country.orEmpty()).append('\n')
        prompt.append("最寄り駅(参考): ").append(place.nearestStation.orEmpty()).append('\n')
        if (place.latitude != null && place.longitude != null) {
            prompt.append("緯度経度: ").append(place.latitude).append(',').append(place.longitude).append('\n')
        }
        prompt.append("出力は次のJSONのみで、前後に説明文やコードブロックを付けないでください。\n")
        prompt.append("{\"placeName\":\"正式名称(日本語。特定できなければ空文字)\",")
        prompt.append("\"address\":\"住所(日本語。不明なら空文字)\",\"country\":\"国名(日本語。不明なら空文字)\",")
        prompt.append("\"nearestStation\":\"最寄り駅名(日本語。不明なら空文字)\",")
        prompt.append("\"businessHourOpen\":\"営業開始(HH:mm。不明なら空文字)\",")
        prompt.append("\"businessHourClose\":\"営業終了(HH:mm。不明なら空文字)\"}")

        return buildString {
            append("{\"model\":\"").append(escape(searchModel)).append("\",")
            if (useWebSearch) append("\"web_search_options\":{},")
            append("\"messages\":[")
            append("{\"role\":\"system\",\"content\":\"").append(escape(SYSTEM_PROMPT)).append("\"},")
            append("{\"role\":\"user\",\"content\":\"").append(escape(prompt.toString())).append("\"}")
            append("]}")
        }
    }

    private fun verifyByOpenAi(place: RecognizedPlace): VerifiedPlace? {
        // web_search_options 未対応(400)の環境ではパラメータを外して再試行する
        val first = postOpenAi(buildOpenAiBody(place, useWebSearch = webSearchSupported != false))
        val response = if (first.first !in 200..299) {
            if (webSearchSupported != false) {
                Log.w(TAG, "OpenAI verify with web_search failed ${first.first}; retrying without it")
                webSearchSupported = false
            }
            postOpenAi(buildOpenAiBody(place, useWebSearch = false))
        } else {
            first
        }
        val (code, text) = response
        if (code !in 200..299) {
            Log.w(TAG, "OpenAI verify error $code: ${text.take(300)}")
            return null
        }
        if (webSearchSupported == null) webSearchSupported = true
        val root = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() ?: return null
        val choices = root.getAsJsonArray("choices") ?: return null
        if (choices.size() == 0) return null
        val message = choices[0].asJsonObject.getAsJsonObject("message") ?: return null
        val content = message.get("content")
        if (content == null || content.isJsonNull) return null
        val json = extractJsonObject(content.asString) ?: return null
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return null
        val name = str(obj, "placeName") ?: str(obj, "name") ?: place.name
        val address = (str(obj, "address") ?: place.address)?.take(MAX_ADDRESS_LENGTH)
        if (name == null && address == null) return null
        return VerifiedPlace(
            name = name,
            address = address,
            country = str(obj, "country") ?: place.country,
            source = "openai",
            nearestStation = str(obj, "nearestStation") ?: str(obj, "station") ?: place.nearestStation,
            businessHourOpen = str(obj, "businessHourOpen") ?: place.businessHourOpen,
            businessHourClose = str(obj, "businessHourClose") ?: place.businessHourClose,
        )
    }

    /** OpenAI Chat Completions へ POST し (HTTPステータス, レスポンス本文) を返す */
    private fun postOpenAi(jsonBody: String): Pair<Int, String> {
        val conn = (URL(OPENAI_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------ OpenStreetMap(地理コーディング)

    private fun verifyByGeocoding(place: RecognizedPlace): VerifiedPlace? {
        val name = place.name
        if (!name.isNullOrBlank()) {
            val url = "$NOMINATIM_SEARCH?q=${URLEncoder.encode(name, "UTF-8")}" +
                "&format=jsonv2&limit=1&addressdetails=1&accept-language=ja"
            val arr = get(url)?.let { body ->
                runCatching { JsonParser.parseString(body).asJsonArray }.getOrNull()
            }
            if (arr != null && arr.size() > 0) {
                val first = arr[0].asJsonObject
                val display = str(first, "display_name")?.take(MAX_ADDRESS_LENGTH)
                val country = first.getAsJsonObject("address")?.let { str(it, "country") }
                return VerifiedPlace(
                    name = str(first, "name") ?: name,
                    address = display ?: place.address,
                    country = country ?: place.country,
                    source = "osm",
                )
            }
        }
        return verifyByReverse(place)
    }

    /**
     * 地名/住所から緯度経度を取得(Nominatim search)。
     * 旅程全体マップ用。失敗時は null。
     */
    suspend fun geocodeQuery(query: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext null
        val encoded = URLEncoder.encode(q, Charsets.UTF_8.name())
        val url = "$NOMINATIM_SEARCH?q=$encoded&format=jsonv2&limit=1&accept-language=ja"
        val body = get(url) ?: return@withContext null
        val arr = runCatching { JsonParser.parseString(body).asJsonArray }.getOrNull()
            ?: return@withContext null
        if (arr.size() == 0) return@withContext null
        val obj = arr[0].asJsonObject
        val lat = runCatching { obj.get("lat").asString.toDouble() }.getOrNull()
        val lon = runCatching { obj.get("lon").asString.toDouble() }.getOrNull()
        if (lat == null || lon == null) null else lat to lon
    }

    private fun verifyByReverse(place: RecognizedPlace): VerifiedPlace? {
        val lat = place.latitude ?: return null
        val lon = place.longitude ?: return null
        val url = "$NOMINATIM_REVERSE?lat=$lat&lon=$lon&format=jsonv2&addressdetails=1&accept-language=ja"
        val obj = get(url)?.let { body ->
            runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
        } ?: return null
        val display = str(obj, "display_name")?.take(MAX_ADDRESS_LENGTH) ?: return null
        val country = obj.getAsJsonObject("address")?.let { str(it, "country") }
        // AI が地点名を出せなかった場合でも、座標から地名(施設名 → 市町村 → 都道府県…)を補う
        val derived = place.name ?: str(obj, "name") ?: nameFromAddress(obj.getAsJsonObject("address"))
            ?: display.substringBefore(',')
        return VerifiedPlace(derived, display, country ?: place.country, "osm")
    }

    /** Nominatim の address から地点名として使える最も具体的な要素を取り出す */
    private fun nameFromAddress(address: JsonObject?): String? {
        if (address == null) return null
        val keys = listOf(
            "tourism", "attraction", "historic", "building", "amenity", "leisure", "shop",
            "city", "town", "village", "municipality", "county", "state",
        )
        return keys.firstNotNullOfOrNull { str(address, it) }
    }

    /** Nominatim へ GET(直列 + レート制限配慮) */
    private fun get(url: String): String? {
        try {
            osmGate.acquire()
        } catch (_: InterruptedException) {
            return null
        }
        try {
            Thread.sleep(300)
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            return try {
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    Log.w(TAG, "geocode error $code")
                    null
                } else {
                    text
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "geocode failed: ${e.message}")
            return null
        } finally {
            osmGate.release()
        }
    }

    // ------------------------------------------------------------ ユーティリティ

    private fun str(obj: JsonObject, key: String): String? {
        val el = obj.get(key) ?: return null
        if (el.isJsonNull) return null
        val v = runCatching { el.asString }.getOrNull()?.trim() ?: return null
        return if (v.isEmpty() || v == "null") null else v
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

    /** ```json ... ``` などの装飾を取り除き、最初の { から最後の } までを返す */
    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }
}
