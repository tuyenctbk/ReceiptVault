package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class OcrTokenChip(
    val text: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val kind: TokenKind,
)

enum class TokenKind {
    AMOUNT,
    DATE,
    SERIAL,
    TEXT,
}

data class OnDeviceScanResult(
    val rawText: String,
    val qrPayload: String,
    val tokens: List<OcrTokenChip>,
    val tokensJson: String,
    val imageWidth: Int,
    val imageHeight: Int,
)

class OnDeviceOcrEngine(private val context: Context) {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    suspend fun persistImageLocally(sourceUri: Uri): String = withContext(Dispatchers.IO) {
        val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
        val targetFile = File(receiptsDir, "receipt_${UUID.randomUUID()}.jpg")
        val decoded = decodeSampledBitmap(sourceUri, maxDim = 1800)
        if (decoded != null) {
            val scaled = scaleDownIfNeeded(decoded, maxDim = 1800)
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        } else {
            val copied = context.contentResolver.openInputStream(sourceUri)?.use { fallbackIn ->
                FileOutputStream(targetFile).use { out ->
                    fallbackIn.copyTo(out)
                }
            }
            if (copied == null || !targetFile.exists() || targetFile.length() == 0L) {
                targetFile.delete()
                throw IllegalStateException("Unable to read selected image file.")
            }
        }
        Uri.fromFile(targetFile).toString()
    }

    fun deleteLocalImageIfOwned(uriString: String) {
        if (uriString.isBlank()) return
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                val receiptsDir = File(context.filesDir, "receipts").canonicalFile
                if (file.canonicalFile.parentFile == receiptsDir && file.exists()) {
                    file.delete()
                }
            }
        }
    }

    suspend fun scanUri(uri: Uri): OnDeviceScanResult = withContext(Dispatchers.Default) {
        val bitmap = loadBitmapFromUri(uri)
        val width = bitmap?.width?.coerceAtLeast(1) ?: 1000
        val height = bitmap?.height?.coerceAtLeast(1) ?: 1400
        val inputImage = if (bitmap != null) {
            InputImage.fromBitmap(bitmap, 0)
        } else {
            InputImage.fromFilePath(context, uri)
        }

        val textResult = runCatching { textRecognizer.process(inputImage).await() }.getOrNull()
        val barcodes = runCatching { barcodeScanner.process(inputImage).await() }.getOrNull().orEmpty()

        val qrPayload = barcodes
            .mapNotNull { it.rawValue?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")

        val tokens = mutableListOf<OcrTokenChip>()
        val rawTextBuilder = StringBuilder()

        textResult?.textBlocks?.forEach { block ->
            block.lines.forEach { line ->
                val lineText = line.text.trim()
                if (lineText.isNotEmpty()) {
                    rawTextBuilder.appendLine(lineText)
                }
                val box = line.boundingBox
                if (box != null && lineText.isNotEmpty()) {
                    val kind = classifyToken(lineText)
                    if (kind != TokenKind.TEXT || tokens.size < 24) {
                        tokens.add(
                            OcrTokenChip(
                                text = lineText.take(44),
                                leftNorm = (box.left.toFloat() / width).coerceIn(0f, 1f),
                                topNorm = (box.top.toFloat() / height).coerceIn(0f, 1f),
                                rightNorm = (box.right.toFloat() / width).coerceIn(0f, 1f),
                                bottomNorm = (box.bottom.toFloat() / height).coerceIn(0f, 1f),
                                kind = kind,
                            )
                        )
                    }
                }
            }
        }

        bitmap?.recycle()
        val serialized = serializeTokens(tokens)
        OnDeviceScanResult(
            rawText = rawTextBuilder.toString().trim(),
            qrPayload = qrPayload,
            tokens = tokens,
            tokensJson = serialized,
            imageWidth = width,
            imageHeight = height,
        )
    }

    fun loadBitmapForAi(uriString: String, maxDim: Int = 1280): Bitmap? {
        if (uriString.isBlank()) return null
        val uri = Uri.parse(uriString)
        val raw = loadBitmapFromUri(uri) ?: return null
        val scaled = scaleDownIfNeeded(raw, maxDim)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun loadBitmapFromUri(uri: Uri, maxDim: Int = 1800): Bitmap? {
        return decodeSampledBitmap(uri, maxDim)
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path, bounds)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            }
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            if (largest > maxDim && maxDim > 0) {
                while (largest / (sampleSize * 2) >= maxDim) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path, decodeOpts)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun classifyToken(text: String): TokenKind {
        return when {
            Regex("""[$€£]?\s*\d{1,5}[.,]\d{2}""").containsMatchIn(text) -> TokenKind.AMOUNT
            Regex("""\b\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4}\b|\b202\d-\d{1,2}-\d{1,2}\b""").containsMatchIn(text) -> TokenKind.DATE
            Regex("""(?i)(?:S/N|SN|IMEI|Serial)""").containsMatchIn(text) -> TokenKind.SERIAL
            else -> TokenKind.TEXT
        }
    }

    companion object {
        fun serializeTokens(tokens: List<OcrTokenChip>): String {
            val array = JSONArray()
            tokens.take(28).forEach { chip ->
                array.put(
                    JSONObject().apply {
                        put("text", chip.text)
                        put("l", chip.leftNorm.toDouble())
                        put("t", chip.topNorm.toDouble())
                        put("r", chip.rightNorm.toDouble())
                        put("b", chip.bottomNorm.toDouble())
                        put("kind", chip.kind.name)
                    }
                )
            }
            return array.toString()
        }

        fun deserializeTokens(json: String): List<OcrTokenChip> {
            if (json.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    OcrTokenChip(
                        text = obj.optString("text"),
                        leftNorm = obj.optDouble("l", 0.0).toFloat(),
                        topNorm = obj.optDouble("t", 0.0).toFloat(),
                        rightNorm = obj.optDouble("r", 0.0).toFloat(),
                        bottomNorm = obj.optDouble("b", 0.0).toFloat(),
                        kind = TokenKind.entries.firstOrNull { it.name == obj.optString("kind") }
                            ?: TokenKind.TEXT,
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
