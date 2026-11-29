package com.tripqot.app.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tripqot.app.data.model.TripPlan
import java.io.File

/**
 * 旅程詳細・ルート概要の端末キャッシュ。
 * 優先してキャッシュを表示し、プル更新時のみネット再取得する。
 * 保存から [TTL_MS]（2週間）を超えたファイルは削除する。
 */
object TripLocalCache {
    private const val TAG = "TripLocalCache"
    private const val DETAIL_DIR = "trip_detail_cache"
    private const val MAP_DIR = "trip_route_map_cache"
    /** 2週間 */
    private const val TTL_MS = 14L * 24 * 60 * 60 * 1000
    private val gson = Gson()

    data class DetailPayload(
        val savedAt: Long = System.currentTimeMillis(),
        val plan: TripPlan? = null,
    )

    data class MapPointPayload(
        val label: String = "",
        val lat: Double = 0.0,
        val lng: Double = 0.0,
        val dayIndex: Int = 0,
    )

    data class MapPayload(
        val savedAt: Long = System.currentTimeMillis(),
        val planUpdatedOn: String? = null,
        val points: List<MapPointPayload> = emptyList(),
    )

    fun loadDetail(context: Context, owner: String, planId: String): TripPlan? {
        prune(context)
        return try {
            val file = detailFile(context, owner, planId)
            if (!file.exists()) return null
            val payload = gson.fromJson(file.readText(), DetailPayload::class.java) ?: return null
            if (isExpired(payload.savedAt)) {
                file.delete()
                return null
            }
            payload.plan
        } catch (e: Exception) {
            Log.w(TAG, "loadDetail failed", e)
            null
        }
    }

    fun saveDetail(context: Context, plan: TripPlan) {
        val owner = plan.username?.takeIf { it.isNotBlank() } ?: return
        val planId = plan.tripPlanID?.takeIf { it.isNotBlank() } ?: return
        try {
            val dir = File(context.filesDir, DETAIL_DIR).also { it.mkdirs() }
            val file = File(dir, detailFileName(owner, planId))
            file.writeText(
                gson.toJson(
                    DetailPayload(savedAt = System.currentTimeMillis(), plan = plan),
                ),
            )
            prune(context)
        } catch (e: Exception) {
            Log.w(TAG, "saveDetail failed", e)
        }
    }

    fun loadMapPoints(
        context: Context,
        planId: String,
        planUpdatedOn: String?,
    ): List<MapPointPayload>? {
        prune(context)
        return try {
            val file = mapFile(context, planId)
            if (!file.exists()) return null
            val payload = gson.fromJson(file.readText(), MapPayload::class.java) ?: return null
            if (isExpired(payload.savedAt)) {
                file.delete()
                return null
            }
            // 旅程が更新されていたらキャッシュ無効
            if (payload.planUpdatedOn != planUpdatedOn) return null
            if (payload.points.size < 2) return null
            payload.points
        } catch (e: Exception) {
            Log.w(TAG, "loadMapPoints failed", e)
            null
        }
    }

    fun saveMapPoints(
        context: Context,
        planId: String,
        planUpdatedOn: String?,
        points: List<MapPointPayload>,
    ) {
        if (planId.isBlank() || points.size < 2) return
        try {
            val dir = File(context.filesDir, MAP_DIR).also { it.mkdirs() }
            File(dir, mapFileName(planId)).writeText(
                gson.toJson(
                    MapPayload(
                        savedAt = System.currentTimeMillis(),
                        planUpdatedOn = planUpdatedOn,
                        points = points,
                    ),
                ),
            )
            prune(context)
        } catch (e: Exception) {
            Log.w(TAG, "saveMapPoints failed", e)
        }
    }

    fun invalidateMap(context: Context, planId: String) {
        if (planId.isBlank()) return
        runCatching { mapFile(context, planId).delete() }
    }

    /** 2週間より古いキャッシュを削除する */
    fun prune(context: Context) {
        val now = System.currentTimeMillis()
        pruneDir(File(context.filesDir, DETAIL_DIR), now)
        pruneDir(File(context.filesDir, MAP_DIR), now)
    }

    private fun pruneDir(dir: File, now: Long) {
        if (!dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            try {
                if (!file.isFile) return@forEach
                // ファイル更新時刻でも TTL 判定(破損 JSON も掃除)
                if (now - file.lastModified() > TTL_MS) {
                    file.delete()
                    return@forEach
                }
                val text = file.readText()
                val savedAt = when {
                    text.contains("\"savedAt\"") -> {
                        val type = object : TypeToken<Map<String, Any>>() {}.type
                        val map = gson.fromJson<Map<String, Any>>(text, type)
                        (map["savedAt"] as? Number)?.toLong()
                    }
                    else -> null
                }
                if (savedAt != null && isExpired(savedAt, now)) file.delete()
            } catch (_: Exception) {
                runCatching { file.delete() }
            }
        }
    }

    private fun isExpired(savedAt: Long, now: Long = System.currentTimeMillis()): Boolean =
        now - savedAt > TTL_MS

    private fun detailFile(context: Context, owner: String, planId: String): File =
        File(File(context.filesDir, DETAIL_DIR).also { it.mkdirs() }, detailFileName(owner, planId))

    private fun mapFile(context: Context, planId: String): File =
        File(File(context.filesDir, MAP_DIR).also { it.mkdirs() }, mapFileName(planId))

    private fun detailFileName(owner: String, planId: String): String =
        "${safe(owner)}__${safe(planId)}.json"

    private fun mapFileName(planId: String): String = "${safe(planId)}.json"

    private fun safe(s: String): String =
        s.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
}
