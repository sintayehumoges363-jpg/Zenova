package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImageResult(
    val localPath: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val width: Int,
    val height: Int
)

/**
 * Compresses and resizes user-picked images on-device before saving locally.
 * Zero broad storage permissions needed: reads strictly from the Photo Picker URI stream.
 */
object ImageCompressor {

    private const val MAX_EDGE_PX = 1080
    private const val JPEG_QUALITY = 74
    private const val MEDIA_DIR_NAME = "zenova_media"

    suspend fun compressAndSave(context: Context, sourceUri: Uri): CompressedImageResult? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver

                // Measure original size safely
                val originalBytes = resolver.openAssetFileDescriptor(sourceUri, "r")?.use { afd ->
                    afd.length.takeIf { it > 0L }
                } ?: resolver.openInputStream(sourceUri)?.use { input ->
                    var count = 0L
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        count += read
                    }
                    count
                } ?: 0L

                // First pass: decode bounds only
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                // Subsample power-of-2 to keep memory footprint tiny on low-RAM devices
                var sampleSize = 1
                var curMax = max(bounds.outWidth, bounds.outHeight)
                while (curMax / 2 >= MAX_EDGE_PX) {
                    curMax /= 2
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val rawBitmap = resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: return@runCatching null

                // Read EXIF orientation if available
                val rotationDegrees = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    runCatching {
                        resolver.openInputStream(sourceUri)?.use { exifStream ->
                            val exif = ExifInterface(exifStream)
                            when (exif.getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )) {
                                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                        } ?: 0f
                    }.getOrDefault(0f)
                } else 0f

                // Scale precisely down to MAX_EDGE_PX
                val largest = max(rawBitmap.width, rawBitmap.height)
                val scale = if (largest > MAX_EDGE_PX) MAX_EDGE_PX.toFloat() / largest else 1f
                val targetWidth = (rawBitmap.width * scale).roundToInt().coerceAtLeast(1)
                val targetHeight = (rawBitmap.height * scale).roundToInt().coerceAtLeast(1)

                val matrix = Matrix().apply {
                    if (scale < 1f) postScale(scale, scale)
                    if (rotationDegrees != 0f) postRotate(rotationDegrees)
                }

                val processed = if (scale < 1f || rotationDegrees != 0f) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                        .also { if (it != rawBitmap) rawBitmap.recycle() }
                } else {
                    rawBitmap
                }

                val mediaDir = File(context.filesDir, MEDIA_DIR_NAME).apply { mkdirs() }
                val outFile = File(mediaDir, "zn_${UUID.randomUUID().toString().take(8)}.jpg")

                FileOutputStream(outFile).use { out ->
                    processed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    out.flush()
                }

                val finalWidth = processed.width
                val finalHeight = processed.height
                processed.recycle()

                val finalBytes = outFile.length()
                val effectiveOriginal = if (originalBytes > finalBytes) originalBytes else finalBytes

                CompressedImageResult(
                    localPath = outFile.absolutePath,
                    originalBytes = effectiveOriginal,
                    compressedBytes = finalBytes,
                    width = finalWidth,
                    height = finalHeight
                )
            }.getOrNull()
        }

    fun deleteLocalFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.name == MEDIA_DIR_NAME) {
                file.delete()
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
