package com.flipme.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val mediaDir: File
        get() = File(context.filesDir, "media").apply { if (!exists()) mkdirs() }

    /**
     * Resolves either an http(s) URL or a local file path inside app's media directory.
     */
    fun resolveImageModel(imageRef: String): Any? {
        val trimmed = imageRef.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val file = if (trimmed.startsWith("/")) File(trimmed) else File(mediaDir, trimmed)
        return if (file.exists()) file else null
    }

    /**
     * Copies and compresses an image picked via Android Photo Picker into WebP inside mediaDir.
     * Returns the stored file's relative name.
     */
    suspend fun savePickedImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val fileName = "img_${UUID.randomUUID().toString().take(12)}.webp"
        val targetFile = File(mediaDir, fileName)
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val scaled = scaleDownIfNeeded(bitmap, maxDim = 1280)
            FileOutputStream(targetFile).use { out ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                scaled.compress(format, 82, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            fileName
        }.getOrNull()
    }

    /**
     * Saves a raw media file (e.g. extracted from an Anki .apkg archive) into mediaDir.
     */
    fun saveRawMedia(originalName: String, input: InputStream): String {
        val ext = originalName.substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
            ?: "bin"
        val fileName = "anki_${UUID.randomUUID().toString().take(10)}.$ext"
        val targetFile = File(mediaDir, fileName)
        FileOutputStream(targetFile).use { out ->
            input.copyTo(out)
        }
        return fileName
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
