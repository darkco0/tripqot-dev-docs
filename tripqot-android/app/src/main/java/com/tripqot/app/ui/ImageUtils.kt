package com.tripqot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IMAGE_DIM = 2500
private const val MAX_IMAGE_BYTES = 300 * 1024

/**
 * 写真(EXIF の撮影日時・GPS 位置情報)を読み取るために実行時要求する権限。
 * Android 13(API 33)以降は READ_MEDIA_IMAGES、Android 12 以前は READ_EXTERNAL_STORAGE。
 * Android 14(API 34)以降は部分アクセス(選択した写真のみ)にも対応するため
 * READ_MEDIA_VISUAL_USER_SELECTED も併せて要求する。
 * Android 10(API 29)以降はこれに加えて ACCESS_MEDIA_LOCATION が無いと、
 * 写真ストリームから GPS 位置情報がマスクされ latLong が常に null になる。
 */
fun galleryReadPermissions(): Array<String> = when {
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        android.Manifest.permission.READ_MEDIA_IMAGES,
        android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        android.Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU -> arrayOf(
        android.Manifest.permission.READ_MEDIA_IMAGES,
        android.Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q -> arrayOf(
        android.Manifest.permission.READ_EXTERNAL_STORAGE,
        android.Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    else -> arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
}

/**
 * Android 10(API 29)以降、写真の GPS 位置情報は既定でマスクされる。
 * MediaStore の Uri は [android.provider.MediaStore.setRequireOriginal] で
 * 元の(マスク前の)ストリームを要求できる(ACCESS_MEDIA_LOCATION が必要)。
 * 適用できない場合はそのまま返し、GPS だけ読めない状態に静かにフォールバックする。
 */
private fun resolveOriginalUri(uri: Uri): Uri {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return uri
    return try {
        android.provider.MediaStore.setRequireOriginal(uri)
    } catch (e: Exception) {
        Log.w("ImageUtils", "setRequireOriginal を適用できませんでした: $uri", e)
        uri
    }
}

/** 端末ギャラリー(MediaStore)の写真1件。uri は MediaStore の content:// URI。 */
data class GalleryImage(
    val id: Long,
    val uri: Uri,
    val dateAddedSec: Long,
    /** MediaStore DATE_TAKEN(ms)。0 の場合は未設定。 */
    val dateTakenMs: Long = 0L,
) {
    /** 並び・日付グループ用の時刻(ms)。撮影日時優先、無ければ追加日時。 */
    val sortEpochMs: Long
        get() = if (dateTakenMs > 0L) dateTakenMs else dateAddedSec * 1000L

    /** 端末タイムゾーンでの暦日(epoch day)。X 風の日ごとグループに使う。 */
    val dayEpochDay: Long
        get() = java.time.Instant.ofEpochMilli(sortEpochMs)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toEpochDay()
}

/**
 * 端末のギャラリー(MediaStore.Images)から写真を新しい順に取得する。
 * Photo Picker と違い MediaStore の URI を直接扱えるため、ACCESS_MEDIA_LOCATION と
 * setRequireOriginal を併せて使うことで EXIF の GPS を確実に取得できる。
 * 権限が無い場合や部分アクセス時は、アクセス可能な写真だけが返る。
 */
fun queryGalleryImages(context: Context, limit: Int = 1000): List<GalleryImage> {
    val collection = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        android.provider.MediaStore.Images.Media._ID,
        android.provider.MediaStore.Images.Media.DATE_ADDED,
        android.provider.MediaStore.Images.Media.DATE_TAKEN,
    )
    val images = mutableListOf<GalleryImage>()
    try {
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${android.provider.MediaStore.Images.Media.DATE_TAKEN} DESC, " +
                "${android.provider.MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID)
            val addedColumn =
                cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATE_ADDED)
            val takenColumn =
                cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATE_TAKEN)
            while (cursor.moveToNext() && images.size < limit) {
                val id = cursor.getLong(idColumn)
                images.add(
                    GalleryImage(
                        id = id,
                        uri = android.content.ContentUris.withAppendedId(collection, id),
                        dateAddedSec = cursor.getLong(addedColumn),
                        dateTakenMs = cursor.getLong(takenColumn).coerceAtLeast(0L),
                    ),
                )
            }
        }
    } catch (e: Exception) {
        Log.w("ImageUtils", "ギャラリーの写真を取得できませんでした", e)
    }
    return images.sortedByDescending { it.sortEpochMs }
}

/**
 * Web版 post-trip-plan-photo.tsx の browser-image-compression と同じ条件
 * (maxSizeMB 0.3 / maxWidthOrHeight 2500 / fileType image/jpeg) で圧縮したJPEGを返す。
 * 圧縮後も元写真の GPS・撮影日時を EXIF として書き戻す。
 */
fun compressImageToJpeg(context: Context, uri: Uri): File {
    val meta = readExifMeta(context, uri)
    val bitmap = loadScaledBitmap(context, uri)
    val outFile = File.createTempFile("tripqot_photo_", ".jpg", context.cacheDir)
    var quality = 90
    while (true) {
        FileOutputStream(outFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (outFile.length() <= MAX_IMAGE_BYTES || quality <= 40) break
        quality -= 10
    }
    bitmap.recycle()
    writeExifMeta(outFile, meta)
    return outFile
}

/** 圧縮前に控えておく EXIF(位置・撮影時刻) */
private data class ExifMeta(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val dateTimeOriginal: String? = null,
    val dateTime: String? = null,
)

private fun readExifMeta(context: Context, uri: Uri): ExifMeta {
    return try {
        context.contentResolver.openInputStream(resolveOriginalUri(uri))?.use { stream ->
            val exif = ExifInterface(stream)
            val latLong = exif.latLong
            ExifMeta(
                latitude = latLong?.getOrNull(0),
                longitude = latLong?.getOrNull(1),
                dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
                dateTime = exif.getAttribute(ExifInterface.TAG_DATETIME),
            )
        } ?: ExifMeta()
    } catch (e: Exception) {
        Log.w("ImageUtils", "EXIF meta read failed: $uri", e)
        ExifMeta()
    }
}

/** 圧縮 JPEG へ GPS・撮影日時を書き戻す */
private fun writeExifMeta(file: File, meta: ExifMeta) {
    if (meta.latitude == null && meta.longitude == null &&
        meta.dateTimeOriginal.isNullOrBlank() && meta.dateTime.isNullOrBlank()
    ) {
        return
    }
    try {
        val exif = ExifInterface(file.absolutePath)
        val lat = meta.latitude
        val lng = meta.longitude
        if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
            exif.setLatLong(lat, lng)
        }
        meta.dateTimeOriginal?.takeIf { it.isNotBlank() }?.let {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, it)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, it)
        }
        val dt = meta.dateTime?.takeIf { it.isNotBlank() }
            ?: meta.dateTimeOriginal?.takeIf { it.isNotBlank() }
        dt?.let { exif.setAttribute(ExifInterface.TAG_DATETIME, it) }
        exif.saveAttributes()
    } catch (e: Exception) {
        Log.w("ImageUtils", "EXIF meta write failed: ${file.name}", e)
    }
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
            context.contentResolver.openInputStream(resolveOriginalUri(uri))?.use { stream ->
                val exif = ExifInterface(stream)
                dateTime = parseExifDateTime(
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
                )
                // ACCESS_MEDIA_LOCATION が無い/適用できない場合は null になる
                val latLong = exif.latLong
                if (latLong != null) {
                    latitude = latLong[0]
                    longitude = latLong[1]
                }
            }
        } catch (e: Exception) {
            // EXIF が読めない写真は日時/GPS なしとして扱う
            Log.w("ImageUtils", "EXIF を読み取れませんでした: $uri", e)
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
 * 外部URL(YouTube/TikTok等)またはアップロード動画の ID / S3 キー。
 */
sealed interface SpotVideoRef {
    /** YouTube(埋め込みURL) */
    data class YouTube(val embedUrl: String) : SpotVideoRef

    /** TikTok(埋め込みURL) */
    data class TikTok(val embedUrl: String) : SpotVideoRef

    /** それ以外の外部URL */
    data class Web(val url: String) : SpotVideoRef

    /**
     * アップロード動画。
     * [stored] は Web 互換の videoID、または旧 Android の `planId/videoId`。
     */
    data class S3(val stored: String) : SpotVideoRef
}

/** 地点動画の最大長(秒)。アップロード時に強制する。 */
const val MAX_SPOT_VIDEO_SECONDS = 30

/** 1地点あたり登録できる動画は1件まで(外部URL / アップロード共通) */
const val MAX_SPOT_VIDEOS = 1

/** 端末アップロードで許可する動画 MIME(主流フォーマット) */
val ALLOWED_SPOT_VIDEO_MIME_TYPES = setOf(
    "video/mp4",
    "video/quicktime", // .mov
    "video/webm",
    "video/3gpp",
    "video/3gpp2",
    "video/x-m4v",
    "video/mpeg",
)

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

/**
 * S3 protected 上の実キーを返す。
 * Web は videoID のみ保存し取得時に `tripPlanID/videoID` を組み立てる。
 * 旧 Android は既に `planId/videoId` を保存している場合がある。
 */
fun resolveSpotVideoStorageKey(planId: String?, stored: String): String {
    val key = stored.trim()
    if (key.isEmpty()) return key
    if (key.contains('/')) return key
    return if (!planId.isNullOrBlank()) "$planId/$key" else key
}

/** 動画一覧に表示するラベル(Web版 spot.tsx の動画表示相当) */
fun spotVideoLabel(video: String): String = when (val ref = parseSpotVideoRef(video)) {
    is SpotVideoRef.YouTube -> "YouTube"
    is SpotVideoRef.TikTok -> "TikTok"
    is SpotVideoRef.Web -> video
    is SpotVideoRef.S3 -> "アップロード動画"
}
