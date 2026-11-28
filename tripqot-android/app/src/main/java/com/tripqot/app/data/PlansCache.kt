package com.tripqot.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tripqot.app.data.model.TripPlanOverview
import java.io.File

/**
 * ホーム「新着」一覧の端末キャッシュ。
 * 起動直後はキャッシュを先に表示し、ネットワーク取得後に差し替える。
 */
object PlansCache {
    private const val FILE_NAME = "home_plans_cache.json"
    private val gson = Gson()
    private val listType = object : TypeToken<CachePayload>() {}.type

    data class CachePayload(
        val orderBy: String = "firstPublishedOn",
        val plans: List<TripPlanOverview> = emptyList(),
        val total: Int = 0,
        val page: Int = 1,
    )

    fun load(context: Context, orderBy: String): CachePayload? {
        return try {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return null
            val payload = gson.fromJson<CachePayload>(file.readText(), listType) ?: return null
            if (payload.orderBy != orderBy || payload.plans.isEmpty()) null else payload
        } catch (_: Exception) {
            null
        }
    }

    fun save(
        context: Context,
        orderBy: String,
        plans: List<TripPlanOverview>,
        total: Int,
        page: Int,
    ) {
        if (plans.isEmpty()) return
        try {
            val payload = CachePayload(
                orderBy = orderBy,
                plans = plans,
                total = total,
                page = page,
            )
            File(context.filesDir, FILE_NAME).writeText(gson.toJson(payload))
        } catch (_: Exception) {
            // キャッシュ保存失敗は無視する
        }
    }
}
