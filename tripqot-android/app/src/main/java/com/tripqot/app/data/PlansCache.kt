package com.tripqot.app.data

import android.content.Context
import android.util.Log
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.tripqot.app.data.model.TripPlanOverview
import java.io.File

/**
 * ホーム一覧の端末キャッシュ(並び順ごと)。
 * 起動・タブ切替直後はキャッシュを先に表示し、ネットワーク取得後に差し替える。
 */
object PlansCache {
    private const val TAG = "PlansCache"
    private const val FILE_NAME = "home_plans_cache_v2.json"
    /** 旧単一キャッシュ(移行用) */
    private const val LEGACY_FILE = "home_plans_cache.json"
    private val gson = SafeGson.instance
    private val legacyType = object : TypeToken<CachePayload>() {}.type
    private val plansListType = object : TypeToken<List<TripPlanOverview>>() {}.type

    data class CachePayload(
        val orderBy: String = "firstPublishedOn",
        val plans: List<TripPlanOverview> = emptyList(),
        val total: Int = 0,
        val page: Int = 1,
    )

    fun load(context: Context, orderBy: String): CachePayload? {
        return try {
            migrateLegacyIfNeeded(context)
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return null
            val root = JsonParser.parseString(file.readText()).asJsonObject
            val byOrder = root.getAsJsonObject("byOrder") ?: return null
            val entry = byOrder.get(orderBy)?.takeUnless { it.isJsonNull }?.asJsonObject
                ?: byOrder.entrySet().firstOrNull {
                    it.key.equals(orderBy, ignoreCase = true)
                }?.value?.asJsonObject
                ?: return null
            // Map<String, CachePayload> を一括 fromJson すると値が LinkedTreeMap になり
            // ClassCast で落ちるため、エントリ単位で明示的にデコードする
            val plansEl = entry.get("plans") ?: return null
            val plans = gson.fromJson<List<TripPlanOverview>>(plansEl, plansListType).orEmpty()
            val deduped = dedupe(plans)
            if (deduped.isEmpty()) return null
            val total = entry.get("total")?.asJsonPrimitive?.asDouble?.toInt() ?: deduped.size
            val page = entry.get("page")?.asJsonPrimitive?.asDouble?.toInt() ?: 1
            CachePayload(
                orderBy = orderBy,
                plans = deduped,
                total = total,
                page = page.coerceAtLeast(1),
            )
        } catch (e: Exception) {
            Log.w(TAG, "cache load failed", e)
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
        if (plans.isEmpty() || orderBy.isBlank()) return
        try {
            migrateLegacyIfNeeded(context)
            val existing = linkedMapOf<String, CachePayload>()
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) {
                runCatching {
                    val root = JsonParser.parseString(file.readText()).asJsonObject
                    val byOrder = root.getAsJsonObject("byOrder") ?: return@runCatching
                    for ((key, value) in byOrder.entrySet()) {
                        if (!value.isJsonObject) continue
                        val entry = value.asJsonObject
                        val list = gson.fromJson<List<TripPlanOverview>>(
                            entry.get("plans"),
                            plansListType,
                        ).orEmpty()
                        if (list.isEmpty()) continue
                        existing[key] = CachePayload(
                            orderBy = key,
                            plans = dedupe(list),
                            total = entry.get("total")?.asJsonPrimitive?.asDouble?.toInt()
                                ?: list.size,
                            page = entry.get("page")?.asJsonPrimitive?.asDouble?.toInt() ?: 1,
                        )
                    }
                }
            }
            existing[orderBy] = CachePayload(
                orderBy = orderBy,
                plans = dedupe(plans),
                total = total,
                page = page,
            )
            while (existing.size > 4) {
                val oldest = existing.keys.firstOrNull { it != orderBy } ?: break
                existing.remove(oldest)
            }
            val storeJson = gson.toJson(mapOf("byOrder" to existing))
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(storeJson)
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                runCatching { tmp.delete() }
            }
            Log.i(TAG, "cache saved orderBy=$orderBy count=${plans.size}")
        } catch (e: Exception) {
            Log.w(TAG, "cache save failed", e)
        }
    }

    private fun dedupe(plans: List<TripPlanOverview>): List<TripPlanOverview> =
        plans.distinctBy {
            it.tripPlanID?.takeIf { id -> id.isNotBlank() }
                ?: "${it.username}:${it.tripPlanName}:${it.hashCode()}"
        }

    /** v1 単一ファイルがあれば v2 へ取り込み、旧ファイルを消す */
    private fun migrateLegacyIfNeeded(context: Context) {
        val legacy = File(context.filesDir, LEGACY_FILE)
        if (!legacy.exists()) return
        try {
            val payload = gson.fromJson<CachePayload>(legacy.readText(), legacyType)
            if (payload != null && payload.plans.isNotEmpty()) {
                val order = payload.orderBy.ifBlank { "firstPublishedOn" }
                save(
                    context = context,
                    orderBy = order,
                    plans = dedupe(payload.plans),
                    total = payload.total,
                    page = payload.page,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "legacy migrate failed", e)
        } finally {
            runCatching { legacy.delete() }
        }
    }
}
