package com.kelvinyuu.uofaretracker.core.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class OcrExtractionResult(
    val fullText: String,
    val lineCount: Int,
)

/**
 * Bundled offline Chinese + Latin OCR recognizer backed by ML Kit Text Recognition v2.
 * Requires no network connection or Google Play Services model download.
 */
@Singleton
class OfflineOcrRecognizer @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun recognizeFromUri(uri: Uri): Result<OcrExtractionResult> = runCatching {
        val bitmap = withContext(Dispatchers.IO) {
            decodeDownsampledBitmap(uri, MAX_OCR_DIMENSION_PX)
        }
        val recognizer = TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build(),
        )
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val visionText = awaitTask(recognizer.process(image))
            val lines = visionText.textBlocks
                .flatMap { it.lines }
                .map { it.text.trim() }
                .filter { it.isNotEmpty() }
            val fullText = if (lines.isNotEmpty()) {
                lines.joinToString("\n")
            } else {
                visionText.text.trim()
            }
            OcrExtractionResult(
                fullText = fullText,
                lineCount = lines.size,
            )
        } finally {
            runCatching { recognizer.close() }
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun decodeDownsampledBitmap(uri: Uri, maxDimensionPx: Int): Bitmap {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: throw IOException("Unable to open image URI: $uri")

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IOException("Invalid image dimensions for URI: $uri")
        }

        val sampleSize = computeInSampleSize(srcWidth, srcHeight, maxDimensionPx)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IOException("Failed to decode bitmap from URI: $uri")

        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= maxDimensionPx) {
            return decoded
        }

        val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return scaled
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDimensionPx: Int): Int {
        var inSampleSize = 1
        var halfW = width
        var halfH = height
        while (max(halfW, halfH) > maxDimensionPx * 2) {
            inSampleSize *= 2
            halfW /= 2
            halfH /= 2
        }
        return inSampleSize
    }

    private suspend fun awaitTask(task: Task<Text>): Text =
        suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }.addOnFailureListener { exception ->
                if (continuation.isActive) {
                    continuation.resumeWithException(exception)
                }
            }.addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.cancel()
                }
            }
        }

    companion object {
        private const val MAX_OCR_DIMENSION_PX = 2048
    }
}
