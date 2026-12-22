package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.R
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
                throw IllegalStateException(context.getString(R.string.error_read_image))
            }
        }
        Uri.fromFile(targetFile).toString()
    }

    fun deleteLocalImageIfOwned(uriString: String) {
        if (uriString.isBlank()) return
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                val receiptsDir = File(context.filesDir, "receipts").canonicalFile
                if (file.canonicalFile.parentFile == receiptsDir && file.exists()) {
                    file.delete()
                }
            }
        } catch (_: Exception) {
            // Ignore cleanup errors for missing or external files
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

        // Collect all ML Kit lines with bounding boxes so multi-column thermal receipts
        // (e.g. "Total:" on left, "$349.99" on right) are merged back into logical visual rows.
        data class RawOcrLine(
            val text: String,
            val left: Int,
            val top: Int,
            val right: Int,
            val bottom: Int,
        ) {
            val centerY: Float get() = (top + bottom) / 2f
            val height: Float get() = (bottom - top).coerceAtLeast(1).toFloat()
        }

        val allLines = mutableListOf<RawOcrLine>()
        textResult?.textBlocks?.forEach { block ->
            block.lines.forEach { line ->
                val lineText = line.text.trim()
                val box = line.boundingBox
                if (lineText.isNotEmpty() && box != null) {
                    allLines.add(RawOcrLine(lineText, box.left, box.top, box.right, box.bottom))
                } else if (lineText.isNotEmpty()) {
                    allLines.add(RawOcrLine(lineText, 0, allLines.size * 30, width, allLines.size * 30 + 24))
                }
            }
        }

        allLines.sortWith(compareBy<RawOcrLine> { it.top }.thenBy { it.left })
        val mergedRows = mutableListOf<MutableList<RawOcrLine>>()
        for (item in allLines) {
            val targetRow = mergedRows.firstOrNull { row ->
                val ref = row.first()
                val tolerance = maxOf(ref.height, item.height) * 0.65f
                kotlin.math.abs(ref.centerY - item.centerY) <= tolerance
            }
            if (targetRow != null) {
                targetRow.add(item)
            } else {
                mergedRows.add(mutableListOf(item))
            }
        }

        val prioritizedTokens = mutableListOf<OcrTokenChip>()
        val regularTokens = mutableListOf<OcrTokenChip>()
        for (row in mergedRows) {
            row.sortBy { it.left }
            val mergedText = row.joinToString("  ") { it.text }.trim()
            if (mergedText.isNotEmpty()) {
                rawTextBuilder.appendLine(mergedText)
                val rowLeft = row.minOf { it.left }
                val rowTop = row.minOf { it.top }
                val rowRight = row.maxOf { it.right }
                val rowBottom = row.maxOf { it.bottom }
                val kind = classifyToken(mergedText)
                val chip = OcrTokenChip(
                    text = mergedText.take(44),
                    leftNorm = (rowLeft.toFloat() / width).coerceIn(0f, 1f),
                    topNorm = (rowTop.toFloat() / height).coerceIn(0f, 1f),
                    rightNorm = (rowRight.toFloat() / width).coerceIn(0f, 1f),
                    bottomNorm = (rowBottom.toFloat() / height).coerceIn(0f, 1f),
                    kind = kind,
                )
                if (kind != TokenKind.TEXT) {
                    prioritizedTokens.add(chip)
                } else if (regularTokens.size < 16) {
                    regularTokens.add(chip)
                }
            }
        }
        // Prioritize Grand Total / Total rows before Subtotal/Tax so Tap-to-Fill surfaces key totals first
        prioritizedTokens.sortBy { chip ->
            val lower = chip.text.lowercase()
            when {
                chip.kind == TokenKind.AMOUNT &&
                    (lower.contains("total") || lower.contains("amount due")) &&
                    !lower.contains("subtotal") && !lower.contains("sub-total") -> 0
                chip.kind == TokenKind.SERIAL -> 1
                chip.kind == TokenKind.DATE && !lower.contains("return") -> 2
                chip.kind == TokenKind.DATE -> 3
                chip.kind == TokenKind.AMOUNT -> 4
                else -> 5
            }
        }
        tokens.addAll(prioritizedTokens)
        tokens.addAll(regularTokens)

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
            val decoded = if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path, decodeOpts)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } ?: return null
            applyExifOrientation(uri, decoded)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            val exif = if (uri.scheme == "file" && uri.path != null) {
                ExifInterface(uri.path!!)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream)
                }
            }
            exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (_: OutOfMemoryError) {
            bitmap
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
            Regex("""(?i)(?:S/N|SN|IMEI|Serial)""").containsMatchIn(text) -> TokenKind.SERIAL
            Regex("""[$€£₫]?\s*\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?(?:\s*(?:₫|VND))?|[$€£]?\s*\d{1,6}[.,]\d{2}""").containsMatchIn(text) -> TokenKind.AMOUNT
            Regex("""\b\d{1,2}\s*[/\-–]\s*\d{1,2}\s*[/\-–]\s*\d{2,4}\b|\b(?:19|20)\d{2}\s*[-–]\s*\d{1,2}\s*[-–]\s*\d{1,2}\b|\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\.?\s+\d{1,2},?\s+(?:19|20)\d{2}\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> TokenKind.DATE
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
