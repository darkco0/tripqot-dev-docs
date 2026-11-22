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
