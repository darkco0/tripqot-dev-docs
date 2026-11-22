package com.tripqot.app.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Web版 affiliate/affiliate.tsx の HotelInfo 相当 */
data class HotelInfo(
    val name: String,
    val link: String,
    val image: String? = null,
    val score: Double? = null,
    val reviewLink: String? = null,
    val minCharge: String? = null,
    val address: String? = null,
    val nearestStation: String? = null,
)

/** Web版 affiliate/affiliate.tsx の HotelsInfo 相当 */
data class HotelsInfo(
    val recordCount: Int,
    val pageCount: Int,
    val page: Int,
    val hotels: List<HotelInfo>,
)

/**
 * 楽天トラベル簡易ホテル検索 API(Web版 affiliate/rakuten.tsx と同じ)。
 * 連盟ID(affiliateId)を付与して予約リンクを生成する。
 */
object RakutenHotels {

    private const val API_URL =
        "https://app.rakuten.co.jp/services/api/Travel/SimpleHotelSearch/20170426"
    private const val APP_ID = "1089347018261398276"
    private const val AFF_ID = "36a49abb.66d5ea48.36a49abc.f0465066"

    /** 半径は km。Web版 RadiusItems と同じ "0.3"/"0.5"/"1.0"/"2.0"/"3.0"。 */
    suspend fun search(lat: Double, lng: Double, radius: String, page: Int = 1): HotelsInfo =
        withContext(Dispatchers.IO) {
            val query = listOf(
                "applicationId" to APP_ID,
                "format" to "json",
                "affiliateId" to AFF_ID,
                "datumType" to "1",
                "latitude" to lat.toString(),
                "longitude" to lng.toString(),
                "sort" to "standard",
                "responseType" to "small",
                "searchRadius" to radius,
                "page" to page.toString(),
            ).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

            val conn = (URL("$API_URL?$query").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
            }
            try {
                if (conn.responseCode != 200) return@withContext HotelsInfo(0, 0, page, emptyList())
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parse(body, page)
            } finally {
                conn.disconnect()
            }
        }

    private fun parse(body: String, page: Int): HotelsInfo {
        val root = JsonParser.parseString(body).asJsonObject
        val paging = root.getAsJsonObject("pagingInfo")
        val recordCount = paging?.get("recordCount")?.asInt ?: 0
        val pageCount = paging?.get("pageCount")?.asInt ?: 0
        val curPage = paging?.get("page")?.asInt ?: page

        val hotels = mutableListOf<HotelInfo>()
        val hotelsArr = root.getAsJsonArray("hotels")
        if (hotelsArr != null) {
            for (el in hotelsArr) {
                val inner = el.asJsonObject.getAsJsonArray("hotel") ?: continue
                for (hh in inner) {
                    val b = hh.asJsonObject.getAsJsonObject("hotelBasicInfo") ?: continue
                    hotels.add(
                        HotelInfo(
                            name = b.get("hotelName")?.asString.orEmpty(),
                            link = b.get("hotelInformationUrl")?.asString.orEmpty(),
                            image = b.get("hotelImageUrl")?.asString,
                            score = b.get("reviewAverage")?.asDouble,
                            reviewLink = b.get("reviewUrl")?.asString,
                            minCharge = b.get("hotelMinCharge")?.asInt
                                ?.let { "¥" + String.format(java.util.Locale.JAPAN, "%,d", it) },
                            address = ((b.get("address1")?.asString ?: "") + (b.get("address2")?.asString ?: ""))
                                .ifBlank { null },
                            nearestStation = b.get("nearestStation")?.asString,
                        ),
                    )
                }
            }
        }
        return HotelsInfo(recordCount, pageCount, curPage, hotels)
    }
}
