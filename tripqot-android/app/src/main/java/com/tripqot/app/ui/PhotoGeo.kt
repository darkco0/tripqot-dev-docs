package com.tripqot.app.ui

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface

/**
 * ギャラリー写真の EXIF GPS を旅程に残すためのユーティリティ。
 * Spot.address のジオコーディングではなく、写真由来の座標で Timeline 風ルートを組む。
 *
 * 保存形式: 写真 note の末尾に `__TQGEO__:lat,lng` を付与(ユーザーメモと共存)。
 */

private const val GEO_PREFIX = "__TQGEO__:"
private val GEO_REGEX = Regex("""(?:^|\s)__TQGEO__:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)\s*$""")

/** 写真メモから GPS を取り出す */
fun parsePhotoGeo(note: String?): Pair<Double, Double>? {
    val m = GEO_REGEX.find(note.orEmpty()) ?: return null
    val lat = m.groupValues[1].toDoubleOrNull() ?: return null
    val lng = m.groupValues[2].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return lat to lng
}

/** 写真メモから GPS マーカーを除いたユーザー向け文言 */
fun photoNoteForDisplay(note: String?): String =
    note.orEmpty().replace(GEO_REGEX, "").trim()

/** ユーザーメモを保存するとき、既存の GPS マーカーを維持して結合する */
fun mergePhotoNoteWithGeo(userNote: String, existingNote: String?): String? {
    val geo = parsePhotoGeo(existingNote)
    val text = userNote.trim()
    return when {
        geo == null && text.isEmpty() -> null
        geo == null -> text
        text.isEmpty() -> "$GEO_PREFIX${geo.first},${geo.second}"
        else -> "$text $GEO_PREFIX${geo.first},${geo.second}"
    }
}

/** 新規写真用: GPS があればマーカー文字列を返す */
fun photoGeoNote(latitude: Double?, longitude: Double?): String? {
    if (latitude == null || longitude == null) return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return "$GEO_PREFIX$latitude,$longitude"
}

/**
 * 端末ギャラリーから DATE_MODIFIED(秒) が近い写真の EXIF GPS を探す。
 * 作成端末に元写真が残っている既存旅程向けのフォールバック。
 */
fun findGalleryGpsByModifiedSec(context: Context, lastModifiedSec: Long): Pair<Double, Double>? {
    if (lastModifiedSec <= 0L) return null
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DATE_MODIFIED,
    )
    val lo = (lastModifiedSec - 2).coerceAtLeast(0)
    val hi = lastModifiedSec + 2
    return try {
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Images.Media.DATE_MODIFIED} BETWEEN ? AND ?",
            arrayOf(lo.toString(), hi.toString()),
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                readExifGps(context, uri)?.let { return it }
            }
            null
        }
    } catch (e: Exception) {
        Log.w("PhotoGeo", "gallery GPS lookup failed", e)
        null
    }
}

/** ローカル JPEG ファイルから EXIF GPS を読む(AI 認識の手がかり用) */
fun readExifGpsFromFile(file: java.io.File): Pair<Double, Double>? {
    return try {
        if (!file.exists() || file.length() <= 0L) return null
        val latLong = ExifInterface(file.absolutePath).latLong ?: return null
        val lat = latLong[0]
        val lng = latLong[1]
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) null else lat to lng
    } catch (e: Exception) {
        Log.w("PhotoGeo", "EXIF GPS read failed: ${file.name}", e)
        null
    }
}

/** ギャラリー Uri から EXIF GPS を読む(圧縮前に呼ぶこと。圧縮 JPEG は GPS が落ちる) */
fun readExifGpsFromUri(context: Context, uri: Uri): Pair<Double, Double>? {
    val original = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        try {
            MediaStore.setRequireOriginal(uri)
        } catch (_: Exception) {
            uri
        }
    } else {
        uri
    }
    return try {
        context.contentResolver.openInputStream(original)?.use { stream ->
            val latLong = ExifInterface(stream).latLong ?: return null
            val lat = latLong[0]
            val lng = latLong[1]
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) null else lat to lng
        }
    } catch (e: Exception) {
        Log.w("PhotoGeo", "EXIF GPS read failed: $uri", e)
        null
    }
}

private fun readExifGps(context: Context, uri: Uri): Pair<Double, Double>? =
    readExifGpsFromUri(context, uri)
