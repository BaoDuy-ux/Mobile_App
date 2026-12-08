package com.example.agriculture_management.platform.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

object CropImageStore {
    private const val CROP_IMAGES_DIR = "crop_images"
    private const val CAMERA_CAPTURES_DIR = "camera_captures"
    private const val MAX_DIMENSION_PX = 1024

    fun createTempCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_CAPTURES_DIR).apply { mkdirs() }
        val tempFile = File(dir, "capture_${UUID.randomUUID()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
    }

    suspend fun persistImageFromUri(
        context: Context,
        sourceUri: Uri,
        cleanupCacheUri: Boolean = false,
        targetDirName: String = CROP_IMAGES_DIR,
        filePrefix: String = "crop"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmap(context, sourceUri)
                ?: error("Không thể đọc dữ liệu hình ảnh đã chọn.")
            val destDir = File(context.filesDir, targetDirName).apply { mkdirs() }
            val destFile = File(destDir, "${filePrefix}_${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(destFile).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) {
                        "Không thể lưu hình ảnh vào bộ nhớ ứng dụng."
                    }
                }
            } finally {
                bitmap.recycle()
                if (cleanupCacheUri) {
                    cleanupTempFile(context, sourceUri)
                }
            }
            Uri.fromFile(destFile).toString()
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = max(info.size.width, info.size.height)
                if (maxSide > MAX_DIMENSION_PX) {
                    val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxSide / sampleSize > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        }
    }

    private fun cleanupTempFile(context: Context, uri: Uri) {
        runCatching {
            val fileName = uri.lastPathSegment ?: return
            val candidate = File(File(context.cacheDir, CAMERA_CAPTURES_DIR), fileName)
            if (candidate.exists()) candidate.delete()
        }
    }
}
