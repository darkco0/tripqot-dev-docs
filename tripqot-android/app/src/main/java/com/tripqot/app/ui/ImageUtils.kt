package com.tripqot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IMAGE_DIM = 2500
private const val MAX_IMAGE_BYTES = 300 * 1024

/**
 * 写真(EXIF の撮影日時・GPS 位置情報)を読み取るために実行時要求する権限。
 * Android 13(API 33)以降は READ_MEDIA_IMAGES、Android 12 以前は READ_EXTERNAL_STORAGE。
 * 選択自体はシステムファイル選択(SAF)で行うため権限が無くても動作するが、
 * ギャラリーの写真へアクセスする意図をユーザに明示するため先に要求する。
 */
fun galleryReadPermissions(): Array<String> =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES)
    } else {
        arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
    }

/**
 * Web版 post-trip-plan-photo.tsx の browser-image-compression と同じ条件
 * (maxSizeMB 0.3 / maxWidthOrHeight 2500 / fileType image/jpeg) で圧縮したJPEGを返す。
 */
fun compressImageToJpeg(context: Context, uri: Uri): File {
    val bitmap = loadScaledBitmap(context, uri)
    val outFile = File.createTempFile("tripqot_photo_", ".jpg", context.cacheDir)
    var quality = 90
    while (true) {
        FileOutputStream(outFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (outFile.length() <= MAX_IMAGE_BYTES || quality <= 40) break
        quality -= 10
    }
    bitmap.recycle()
    return outFile
}

/**
 * クイック作成用に読み取った写真情報(Web版 create-button.tsx の PhotoInfo 相当)。
 * file は圧縮済み JPEG。dateTime は EXIF の撮影日時、latitude/longitude は GPS。
 */
data class PhotoInput(
    val file: File,
    val lastModifiedSec: Long,
    val dateTime: java.util.Date?,
    val latitude: Double?,
    val longitude: Double?,
)

/**
 * ギャラリーで選択した複数写真から撮影日時(EXIF)・GPS を読み取り、
 * 圧縮済み JPEG とともに返す(Web版 create-button.tsx の readPhotosInfo 相当)。
 * EXIF が読めない写真は日時/GPS なしとして扱い、圧縮に失敗した写真は除外する。
 */
fun readPhotoInputs(context: Context, uris: List<Uri>): List<PhotoInput> {
    val result = mutableListOf<PhotoInput>()
    for (uri in uris) {
        var dateTime: java.util.Date? = null
        var latitude: Double? = null
        var longitude: Double? = null
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                dateTime = parseExifDateTime(
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
                )
                val latLong = FloatArray(2)
                if (exif.getLatLong(latLong)) {
                    latitude = latLong[0].toDouble()
                    longitude = latLong[1].toDouble()
                }
            }
        } catch (_: Exception) {
            // EXIF が読めない写真は日時/GPS なしとして扱う
        }
        val file = try {
            compressImageToJpeg(context, uri)
        } catch (_: Exception) {
            continue
        }
        val lastModified = readLastModifiedSec(context, uri)
            ?: ((dateTime?.time ?: System.currentTimeMillis()) / 1000)
        result.add(PhotoInput(file, lastModified, dateTime, latitude, longitude))
    }
    return result
}

/** EXIF の "yyyy:MM:dd HH:mm:ss" 形式を Date に変換する */
private fun parseExifDateTime(value: String?): java.util.Date? {
    if (value.isNullOrBlank()) return null
    return try {
        java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US).parse(value)
    } catch (_: Exception) {
        null
    }
}

/** MediaStore から最終更新日時(秒)を取得する */
private fun readLastModifiedSec(context: Context, uri: Uri): Long? =
    try {
        context.contentResolver
            .query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    } catch (_: Exception) {
        null
    }

private fun loadScaledBitmap(context: Context, uri: Uri): Bitmap {
    val cr = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IllegalStateException("画像を読み込めませんでした")
    }

    var sample = 1
    val larger = max(bounds.outWidth, bounds.outHeight)
    while (larger / (sample * 2) >= MAX_IMAGE_DIM) sample *= 2

    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IllegalStateException("画像を読み込めませんでした")

    // EXIF の向きを反映する（カメラ撮影画像の回転対策）
    val orientation = cr.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } ?: ExifInterface.ORIENTATION_NORMAL

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
    }
    val rotated = if (matrix.isIdentity) {
        decoded
    } else {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            .also { if (it != decoded) decoded.recycle() }
    }

    val width = rotated.width
    val height = rotated.height
    val maxSide = max(width, height)
    return if (maxSide > MAX_IMAGE_DIM) {
        val scale = MAX_IMAGE_DIM.toFloat() / maxSide
        Bitmap.createScaledBitmap(rotated, (width * scale).roundToInt(), (height * scale).roundToInt(), true)
            .also { if (it != rotated) rotated.recycle() }
    } else {
        rotated
    }
}

/**
 * 地点に紐づく動画の参照。videos フィールド(改行区切り)の1件を表す。
 * 外部URL(YouTube/TikTok等)またはアップロード動画の S3 キー(planID/videoID)のいずれか。
 */
sealed interface SpotVideoRef {
    /** YouTube(埋め込みURL) */
    data class YouTube(val embedUrl: String) : SpotVideoRef

    /** TikTok(埋め込みURL) */
    data class TikTok(val embedUrl: String) : SpotVideoRef

    /** それ以外の外部URL */
    data class Web(val url: String) : SpotVideoRef

    /** アップロード動画(S3キー planID/videoID) */
    data class S3(val key: String) : SpotVideoRef
}

private val YOUTUBE_ID_REGEX =
    Regex("(?:youtube\\.com/(?:watch\\?v=|embed/|shorts/|live/)|youtu\\.be/)([A-Za-z0-9_-]{6,})")
private val TIKTOK_ID_REGEX = Regex("tiktok\\.com/(?:@[^/]+/)?(?:video|embed/v2)/(\\d+)")

/** 動画リスト(改行区切り文字列)を個別の動画(外部URL or S3キー)へ分解する */
fun parseSpotVideos(videos: String?): List<String> =
    videos?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

/** 動画リストを改行区切り文字列へ変換する(空要素は除去) */
fun joinSpotVideos(videos: List<String>): String =
    videos.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

/** 動画文字列(外部URL or S3キー)を再生種別へ分類する */
fun parseSpotVideoRef(video: String): SpotVideoRef {
    val v = video.trim()
    if (v.startsWith("http://", ignoreCase = true) || v.startsWith("https://", ignoreCase = true)) {
        YOUTUBE_ID_REGEX.find(v)?.groupValues?.getOrNull(1)?.let {
            return SpotVideoRef.YouTube("https://www.youtube.com/embed/$it")
        }
        TIKTOK_ID_REGEX.find(v)?.groupValues?.getOrNull(1)?.let {
            return SpotVideoRef.TikTok("https://www.tiktok.com/embed/v2/$it")
        }
        return SpotVideoRef.Web(v)
    }
    return SpotVideoRef.S3(v)
}

/** 動画一覧に表示するラベル(Web版 spot.tsx の動画表示相当) */
fun spotVideoLabel(video: String): String = when (val ref = parseSpotVideoRef(video)) {
    is SpotVideoRef.YouTube -> "YouTube"
    is SpotVideoRef.TikTok -> "TikTok"
    is SpotVideoRef.Web -> video
    is SpotVideoRef.S3 -> "アップロード動画"
}
