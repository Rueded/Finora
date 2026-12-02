package com.example.aiexpensetracker.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageUtils {
    private const val MAX_RECEIPT_DIMENSION = 1600

    // 将选中的图片保存到 App 私有目录，并对超大图做轻量无损感官压缩，加速 OCR 与双端云同步
    fun saveImageToInternalStorage(context: Context, uri: Uri): String? {
        return try {
            val fileName = "receipt_${UUID.randomUUID()}.jpg"
            val file = File(context.filesDir, fileName)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val decoded = if (maxDim > MAX_RECEIPT_DIMENSION) {
                var sampleSize = 1
                while ((maxDim / sampleSize) > MAX_RECEIPT_DIMENSION * 2) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } else {
                null
            }

            if (decoded != null) {
                val scale = MAX_RECEIPT_DIMENSION.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1)
                val finalBmp = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    decoded
                }
                FileOutputStream(file).use { out ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                if (finalBmp !== decoded) finalBmp.recycle()
                decoded.recycle()
                file.absolutePath
            } else {
                val inputStream = context.contentResolver.openInputStream(uri) ?: return null
                FileOutputStream(file).use { out ->
                    inputStream.use { it.copyTo(out) }
                }
                file.absolutePath
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}