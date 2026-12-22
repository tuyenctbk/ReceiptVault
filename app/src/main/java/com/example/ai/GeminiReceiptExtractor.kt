package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.R
import com.example.data.ReceiptCategory
import com.example.data.ReceiptEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.example.util.VaultDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

private const val TAG = "GeminiExtractor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class StructuredReceiptAiResult(
    val storeName: String,
    val itemTitle: String,
    val category: ReceiptCategory,
    val totalAmount: Double,
    val currency: String,
    val purchaseDateIso: String?,
    val returnDaysFromPurchase: Int?,
    val returnDateExplicitlyPrinted: Boolean,
    val warrantyMonthsFromPurchase: Int?,
    val warrantyDateExplicitlyPrinted: Boolean,
    val serialNumber: String,
    val policySummary: String,
    val modelUsed: String,
)

sealed interface AiExtractionOutcome {
    data class Success(val result: StructuredReceiptAiResult) : AiExtractionOutcome
    data class QuotaOrTransientExhausted(val reason: String) : AiExtractionOutcome
    data class FatalError(val message: String) : AiExtractionOutcome
}

class GeminiReceiptExtractor(
    private val context: Context,
) {

    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "storeName" to Schema.string(description = "Merchant or store name"),
            "itemTitle" to Schema.string(description = "Primary purchased product or summary"),
            "category" to Schema.enumeration(
                values = ReceiptCategory.entries.map { it.name },
                description = "Best matching purchase category",
            ),
            "totalAmount" to Schema.double(description = "Final paid total amount as number"),
            "currency" to Schema.string(description = "3-letter ISO currency code such as USD, EUR, VND"),
            "purchaseDateIso" to Schema.string(description = "Purchase date in YYYY-MM-DD", nullable = true),
            "returnDaysFromPurchase" to Schema.integer(description = "Return window in days if known or printed", nullable = true),
            "returnDateExplicitlyPrinted" to Schema.boolean(description = "True only if return deadline/policy is explicitly printed on receipt"),
            "warrantyMonthsFromPurchase" to Schema.integer(description = "Manufacturer warranty length in months", nullable = true),
            "warrantyDateExplicitlyPrinted" to Schema.boolean(description = "True only if warranty term/expiry is explicitly printed"),
            "serialNumber" to Schema.string(description = "Serial or IMEI if present, empty string otherwise"),
            "policySummary" to Schema.string(description = "Short 1-sentence return & warranty summary"),
        ),
        optionalProperties = listOf(
            "purchaseDateIso",
            "returnDaysFromPurchase",
            "warrantyMonthsFromPurchase",
            "serialNumber",
        ),
    )

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = receiptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val primaryClaimModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackClaimModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
        )
    }

    suspend fun extractStructured(
        ocrText: String,
        qrPayload: String,
        bitmap: Bitmap?,
        simulateQuotaExceeded: Boolean,
    ): AiExtractionOutcome {
        if (simulateQuotaExceeded) {
            return AiExtractionOutcome.QuotaOrTransientExhausted(
                context.getString(R.string.ai_error_simulated_quota)
            )
        }

        val hasStrongOcrText = ocrText.length >= 35 || qrPayload.isNotBlank()
        val promptText = buildString {
            appendLine("Extract purchase, return deadline, and warranty metadata from this receipt.")
            appendLine("IMPORTANT: Only set returnDateExplicitlyPrinted=true or warrantyDateExplicitlyPrinted=true if explicitly printed in the receipt/invoice. Otherwise set false and provide realistic store/category estimates.")
            appendLine("Today's date is ${VaultDate.formatIso(VaultDate.todayEpochDay())}.")
            if (qrPayload.isNotBlank()) {
                appendLine("\nQR/Barcode Payload:\n$qrPayload")
            }
            if (ocrText.isNotBlank()) {
                appendLine("\nOn-Device OCR Text:\n$ocrText")
            }
        }

        return try {
            val (modelUsed, jsonString) = runWithFallback(
                primary = primaryStructuredModel,
                fallback = fallbackStructuredModel,
            ) { model ->
                val buffer = StringBuilder()
                // Text-first saves ~10x vision tokens when ML Kit OCR is rich; attach bitmap only when sparse
                val flow = if (hasStrongOcrText || bitmap == null) {
                    model.generateContentStream(promptText)
                } else {
                    val multimodal = content {
                        image(bitmap)
                        text(promptText)
                    }
                    model.generateContentStream(multimodal)
                }
                flow.collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return AiExtractionOutcome.QuotaOrTransientExhausted(
                    context.getString(R.string.ai_error_empty)
                )
            }
            val parsed = parseStructuredJson(jsonString, modelUsed)
            AiExtractionOutcome.Success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "AI extraction timed out across primary + fallback", e)
            AiExtractionOutcome.QuotaOrTransientExhausted(
                context.getString(R.string.ai_error_timeout)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI extraction failed", e)
            if (isTransientOrQuotaFailure(e)) {
                AiExtractionOutcome.QuotaOrTransientExhausted(
                    e.localizedMessage ?: context.getString(R.string.ai_error_quota)
                )
            } else {
                AiExtractionOutcome.FatalError(
                    e.localizedMessage ?: context.getString(R.string.ai_error_unavailable)
                )
            }
        }
    }

    suspend fun draftWarrantyClaimEmail(
        receipt: ReceiptEntity,
        issueDescription: String,
        simulateQuotaExceeded: Boolean,
    ): Result<String> {
        if (simulateQuotaExceeded) {
            return Result.success(buildOfflineFallbackClaimDraft(receipt, issueDescription))
        }

        val prompt = buildString {
            appendLine("Write a concise, polite, firm warranty or return claim email ready for the customer to send.")
            appendLine("Write the email in ${Locale.getDefault().getDisplayLanguage(Locale.ENGLISH)}.")
            appendLine("Include a clear Subject line, purchase summary, and requested resolution (repair, replacement, or refund).")
            appendLine("Store: ${receipt.storeName}")
            appendLine("Item: ${receipt.itemTitle}")
            appendLine("Category: ${context.getString(receipt.parsedCategory.labelRes)}")
            appendLine("Amount Paid: ${receipt.currency} ${String.format(Locale.US, "%.2f", receipt.totalAmount)}")
            appendLine("Purchase Date: ${VaultDate.formatIso(receipt.purchaseDateEpochDay)}")
            if (receipt.serialNumber.isNotBlank()) appendLine("Serial / IMEI: ${receipt.serialNumber}")
            receipt.warrantyEndEpochDay?.let {
                appendLine("Warranty Coverage Through: ${VaultDate.formatIso(it)}")
            }
            appendLine("Issue Reported: $issueDescription")
        }

        return try {
            val (_, draft) = runWithFallback(
                primary = primaryClaimModel,
                fallback = fallbackClaimModel,
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (draft.isBlank()) {
                Result.success(buildOfflineFallbackClaimDraft(receipt, issueDescription))
            } else {
                Result.success(draft.trim())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to deterministic offline claim draft", e)
            Result.success(buildOfflineFallbackClaimDraft(receipt, issueDescription))
        }
    }

    private fun buildOfflineFallbackClaimDraft(
        receipt: ReceiptEntity,
        issueDescription: String,
    ): String {
        val purchaseDate = VaultDate.formatShort(receipt.purchaseDateEpochDay)
        val serialLine = if (receipt.serialNumber.isNotBlank()) {
            context.getString(R.string.claim_fallback_serial_line, receipt.serialNumber)
        } else {
            ""
        }
        val paidFormatted = if (receipt.currency.equals("VND", ignoreCase = true)) {
            "${receipt.currency} ${String.format(Locale.US, "%,d", receipt.totalAmount.toLong())}"
        } else {
            "${receipt.currency} ${String.format(Locale.US, "%,.2f", receipt.totalAmount)}"
        }
        return context.getString(
            R.string.claim_fallback_draft,
            receipt.itemTitle,
            receipt.storeName,
            purchaseDate,
            paidFormatted,
            serialLine,
            issueDescription,
        )
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): Pair<String, T> {
        try {
            val res = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            return context.getString(R.string.engine_ai_primary) to res
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientOrQuotaFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient/quota error; failing over to gemini-3.5-flash-lite", e)
        }
        val fallbackRes = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return context.getString(R.string.engine_ai_fallback) to fallbackRes
    }

    private fun isTransientOrQuotaFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
    }

    private fun parseStructuredJson(jsonString: String, modelUsed: String): StructuredReceiptAiResult {
        val cleaned = extractJsonObject(jsonString)
        val json = JSONObject(cleaned)
        val returnDays = if (json.has("returnDaysFromPurchase") && !json.isNull("returnDaysFromPurchase")) {
            json.optInt("returnDaysFromPurchase", -1).takeIf { it > 0 }
        } else null
        val warrantyMonths = if (json.has("warrantyMonthsFromPurchase") && !json.isNull("warrantyMonthsFromPurchase")) {
            json.optInt("warrantyMonthsFromPurchase", -1).takeIf { it >= 0 }
        } else null

        val rawCurrency = json.optString("currency", "USD").trim().uppercase(Locale.US)
        val safeCurrency = if (rawCurrency.length == 3 && rawCurrency.all { it.isLetter() }) rawCurrency else "USD"

        return StructuredReceiptAiResult(
            storeName = json.optString("storeName").trim().ifBlank { context.getString(R.string.default_store_name) },
            itemTitle = json.optString("itemTitle").trim().ifBlank { context.getString(R.string.default_item_title) },
            category = ReceiptCategory.fromRaw(json.optString("category")),
            totalAmount = json.optDouble("totalAmount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0,
            currency = safeCurrency,
            purchaseDateIso = json.optString("purchaseDateIso").trim().takeIf { it.isNotBlank() && it != "null" },
            returnDaysFromPurchase = returnDays,
            returnDateExplicitlyPrinted = json.optBoolean("returnDateExplicitlyPrinted", false),
            warrantyMonthsFromPurchase = warrantyMonths,
            warrantyDateExplicitlyPrinted = json.optBoolean("warrantyDateExplicitlyPrinted", false),
            serialNumber = json.optString("serialNumber").trim().takeIf { it != "null" }.orEmpty(),
            policySummary = json.optString("policySummary").trim(),
            modelUsed = modelUsed,
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            trimmed.substring(firstBrace, lastBrace + 1)
        } else {
            trimmed
        }
    }
}
