package com.myworld.planet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.max

/**
 * 图片落盘：用户通过系统选择器主动选择的图片才会被复制到应用私有目录。
 * 原图会做尺寸与方向修正后保存，另外生成列表用缩略图；不会覆盖任何原始文件。
 */
class ImageStore(private val context: Context) {

    data class Saved(val fullPath: String, val thumbPath: String) : java.io.Serializable

    data class ExifInfo(
        val capturedAt: Long?,
        val latitude: Double?,
        val longitude: Double?,
    ) : java.io.Serializable

    private val imageDir: File
        get() = File(context.filesDir, "images").apply { mkdirs() }

    fun saveFromUri(uri: Uri): Saved? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val opened = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
        }.onFailure {
            android.util.Log.w("MyWorldImage", "open bounds failed: ${it.javaClass.simpleName}")
        }.getOrNull()
        if (opened == null && bounds.outWidth <= 0) {
            android.util.Log.w("MyWorldImage", "bounds unavailable for ${uri.scheme}/${uri.authority}")
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            android.util.Log.w("MyWorldImage", "invalid bounds ${bounds.outWidth}x${bounds.outHeight}")
            return null
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, 1600)
        }
        val decoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        }.onFailure {
            android.util.Log.w("MyWorldImage", "decode failed: ${it.javaClass.simpleName}")
        }.getOrNull()
        if (decoded == null) {
            android.util.Log.w("MyWorldImage", "decode returned null")
            return null
        }

        val oriented = applyExifRotation(uri, decoded)
        if (oriented !== decoded) decoded.recycle()

        val baseName = UUID.randomUUID().toString()
        val full = File(imageDir, "$baseName.jpg")
        FileOutputStream(full).use { output ->
            oriented.compress(Bitmap.CompressFormat.JPEG, 88, output)
        }

        val thumbWidth = 480
        val thumbHeight = max(1, (oriented.height * (thumbWidth.toFloat() / oriented.width)).toInt())
        val thumbBitmap = Bitmap.createScaledBitmap(oriented, thumbWidth, thumbHeight, true)
        val thumb = File(imageDir, "${baseName}_thumb.jpg")
        FileOutputStream(thumb).use { output ->
            thumbBitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
        }
        thumbBitmap.recycle()
        oriented.recycle()
        return Saved(full.absolutePath, thumb.absolutePath)
    }

    /** 读取 EXIF；不主动扫描相册，仅针对用户选择的这一张图片。 */
    fun readExif(uri: Uri): ExifInfo {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                val dateText = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                val capturedAt = dateText?.let {
                    runCatching {
                        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.getDefault()).parse(it)?.time
                    }.getOrNull()
                }
                val latLong = FloatArray(2)
                val hasGps = exif.getLatLong(latLong)
                ExifInfo(
                    capturedAt = capturedAt,
                    latitude = if (hasGps) latLong[0].toDouble() else null,
                    longitude = if (hasGps) latLong[1].toDouble() else null,
                )
            }
        }.getOrNull() ?: ExifInfo(null, null, null)
    }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun calculateSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= maxSide || h / 2 >= maxSide) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }
}
