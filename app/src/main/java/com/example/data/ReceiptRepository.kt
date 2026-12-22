package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.ai.AiExtractionOutcome
import com.example.ai.GeminiReceiptExtractor
import com.example.ai.OnDeviceOcrEngine
import com.example.util.VaultDate
import com.example.worker.ReceiptWorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class ScanIngestionSummary(
    val receipt: ReceiptEntity,
    val usedCloudAi: Boolean,
    val queuedDueToQuota: Boolean,
    val statusBanner: String,
)

class ReceiptRepository(private val context: Context) {
    private val db = VaultDatabase.getInstance(context)
    private val dao = db.receiptDao()
    private val prefs = VaultPreferences(context)
    private val ocrEngine = OnDeviceOcrEngine(context)
    private val aiExtractor = GeminiReceiptExtractor(context)

    val allReceipts: Flow<List<ReceiptEntity>> = dao.observeAllReceipts()
    val settingsFlow: Flow<VaultSettingsState> = prefs.settingsFlow
    val donationStateFlow: Flow<DonationEngagementState> = prefs.donationStateFlow

    fun observeReceipt(id: String): Flow<ReceiptEntity?> = dao.observeReceiptById(id)

    suspend fun getSettingsSnapshot(): VaultSettingsState = prefs.getSettingsSnapshot()

    suspend fun recordAppLaunch() = prefs.recordAppLaunch()

    suspend fun dismissHomeBanner() = prefs.dismissHomeBanner()

    suspend fun markAutoPromptShown(milestone: Int) = prefs.markAutoPromptShown(milestone)

    suspend fun unlockSupporter(method: String) = prefs.unlockSupporter(method)

    suspend fun setEcoMode(enabled: Boolean) = prefs.setEcoMode(enabled)

    suspend fun setSimulateQuotaExceeded(enabled: Boolean) = prefs.setSimulateQuotaExceeded(enabled)

    suspend fun setAlertLeadDays(days: Int) = prefs.setAlertLeadDays(days)

    suspend fun setDefaultCurrency(currency: String) = prefs.setDefaultCurrency(currency.trim().uppercase(Locale.US))

    suspend fun setThemeMode(mode: com.example.ui.theme.AppThemeMode) = prefs.setThemeMode(mode)

    suspend fun setOnboardingCompleted(completed: Boolean) = prefs.setOnboardingCompleted(completed)

    /**
     * Resilient 5-Layer Ingestion Pipeline:
     * 1. Persist image locally immediately so nothing is ever lost.
     * 2. Run On-Device ML Kit OCR + Barcode/QR scanner ($0 cost).
     * 3. Run Local Fast-Path Heuristic + Store Policy Knowledge Base.
     * 4. If Eco Mode allows or confidence < 0.85, try Gemini AI Logic (with automatic Flash-Lite failover).
     * 5. If AI quota is exceeded or offline, save immediately with QUEUED_FOR_AI + enqueue WorkManager.
     */
    suspend fun ingestCapturedImage(
        sourceUri: Uri,
        forceCloudAi: Boolean = false,
    ): ScanIngestionSummary {
        val settings = prefs.getSettingsSnapshot()
        val persistedUri = ocrEngine.persistImageLocally(sourceUri)
        val scanResult = ocrEngine.scanUri(Uri.parse(persistedUri))

        val local = StorePolicyKnowledgeBase.parseLocalFastPath(
            rawOcrText = scanResult.rawText,
            qrPayload = scanResult.qrPayload,
            defaultCurrency = settings.defaultCurrency,
        )
        val localStore = local.storeName.ifBlank { context.getString(R.string.default_store_name) }
        val localItem = local.itemTitle.ifBlank {
            context.getString(R.string.default_category_purchase, context.getString(local.category.labelRes))
        }
        val localEngine = context.getString(
            if (local.hasQrPayload) R.string.engine_ocr_qr_fast else R.string.engine_ocr_fast
        )
        val localPolicyNote = formatPolicySummary(localStore, local.category)

        val shouldSkipCloudForEco = settings.ecoModeOnDeviceFirst &&
            !forceCloudAi &&
            local.confidenceScore >= 0.85f &&
            scanResult.rawText.length >= 25

        if (shouldSkipCloudForEco) {
            val entity = ReceiptEntity(
                storeName = localStore,
                itemTitle = localItem,
                category = local.category.name,
                totalAmount = local.totalAmount,
                currency = local.currency,
                purchaseDateEpochDay = local.purchaseDateEpochDay,
                returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                returnDateVerified = local.returnDateVerified,
                warrantyEndEpochDay = local.warrantyEndEpochDay,
                warrantyDateVerified = local.warrantyDateVerified,
                serialNumber = local.serialNumber,
                notes = localPolicyNote,
                imageUri = persistedUri,
                rawOcrText = scanResult.rawText,
                ocrTokensJson = scanResult.tokensJson,
                qrPayload = scanResult.qrPayload,
                extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                extractionEngineUsed = localEngine,
            )
            return ScanIngestionSummary(
                receipt = entity,
                usedCloudAi = false,
                queuedDueToQuota = false,
                statusBanner = context.getString(R.string.banner_local_eco),
            )
        }

        val bitmap = ocrEngine.loadBitmapForAi(persistedUri)
        val outcome = aiExtractor.extractStructured(
            ocrText = scanResult.rawText,
            qrPayload = scanResult.qrPayload,
            bitmap = bitmap,
            simulateQuotaExceeded = BuildConfig.DEBUG && settings.simulateQuotaExceeded,
        )
        bitmap?.recycle()

        return when (outcome) {
            is AiExtractionOutcome.Success -> {
                val res = outcome.result
                val purchaseDay = VaultDate.parseIsoToEpochDay(res.purchaseDateIso)
                    ?: local.purchaseDateEpochDay

                val returnDay = res.returnDaysFromPurchase?.let {
                    VaultDate.plusDays(purchaseDay, it)
                } ?: local.returnDeadlineEpochDay

                val warrantyDay = res.warrantyMonthsFromPurchase?.takeIf { it > 0 }?.let {
                    VaultDate.plusMonths(purchaseDay, it)
                } ?: local.warrantyEndEpochDay

                val entity = ReceiptEntity(
                    storeName = res.storeName,
                    itemTitle = res.itemTitle,
                    category = res.category.name,
                    totalAmount = if (res.totalAmount > 0.0) res.totalAmount else local.totalAmount,
                    currency = res.currency,
                    purchaseDateEpochDay = purchaseDay,
                    returnDeadlineEpochDay = returnDay,
                    returnDateVerified = res.returnDateExplicitlyPrinted,
                    warrantyEndEpochDay = warrantyDay,
                    warrantyDateVerified = res.warrantyDateExplicitlyPrinted,
                    serialNumber = res.serialNumber.ifBlank { local.serialNumber },
                    notes = res.policySummary,
                    imageUri = persistedUri,
                    rawOcrText = scanResult.rawText,
                    ocrTokensJson = scanResult.tokensJson,
                    qrPayload = scanResult.qrPayload,
                    extractionStatus = ExtractionStatus.AI_VERIFIED.name,
                    extractionEngineUsed = res.modelUsed,
                )
                ScanIngestionSummary(
                    receipt = entity,
                    usedCloudAi = true,
                    queuedDueToQuota = false,
                    statusBanner = context.getString(R.string.banner_ai_done),
                )
            }
            is AiExtractionOutcome.QuotaOrTransientExhausted -> {
                val entity = ReceiptEntity(
                    storeName = localStore,
                    itemTitle = localItem,
                    category = local.category.name,
                    totalAmount = local.totalAmount,
                    currency = local.currency,
                    purchaseDateEpochDay = local.purchaseDateEpochDay,
                    returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                    returnDateVerified = local.returnDateVerified,
                    warrantyEndEpochDay = local.warrantyEndEpochDay,
                    warrantyDateVerified = local.warrantyDateVerified,
                    serialNumber = local.serialNumber,
                    notes = localPolicyNote,
                    imageUri = persistedUri,
                    rawOcrText = scanResult.rawText,
                    ocrTokensJson = scanResult.tokensJson,
                    qrPayload = scanResult.qrPayload,
                    extractionStatus = ExtractionStatus.QUEUED_FOR_AI.name,
                    extractionEngineUsed = context.getString(R.string.engine_ocr_ai_queued),
                )
                ScanIngestionSummary(
                    receipt = entity,
                    usedCloudAi = false,
                    queuedDueToQuota = true,
                    statusBanner = context.getString(R.string.banner_ai_queued),
                )
            }
            is AiExtractionOutcome.FatalError -> {
                val entity = ReceiptEntity(
                    storeName = localStore,
                    itemTitle = localItem,
                    category = local.category.name,
                    totalAmount = local.totalAmount,
                    currency = local.currency,
                    purchaseDateEpochDay = local.purchaseDateEpochDay,
                    returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                    returnDateVerified = local.returnDateVerified,
                    warrantyEndEpochDay = local.warrantyEndEpochDay,
                    warrantyDateVerified = local.warrantyDateVerified,
                    serialNumber = local.serialNumber,
                    notes = localPolicyNote,
                    imageUri = persistedUri,
                    rawOcrText = scanResult.rawText,
                    ocrTokensJson = scanResult.tokensJson,
                    qrPayload = scanResult.qrPayload,
                    extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                    extractionEngineUsed = context.getString(R.string.engine_ocr_fallback),
                )
                ScanIngestionSummary(
                    receipt = entity,
                    usedCloudAi = false,
                    queuedDueToQuota = false,
                    statusBanner = context.getString(R.string.banner_local_fallback),
                )
            }
        }
    }

    suspend fun ingestSharedPlainText(
        sharedText: String,
        forceCloudAi: Boolean = false,
    ): ScanIngestionSummary {
        val settings = prefs.getSettingsSnapshot()
        val local = StorePolicyKnowledgeBase.parseLocalFastPath(
            rawOcrText = sharedText,
            qrPayload = "",
            defaultCurrency = settings.defaultCurrency,
        )
        val localStore = local.storeName.ifBlank { context.getString(R.string.default_store_name) }
        val localItem = local.itemTitle.ifBlank {
            context.getString(R.string.default_category_purchase, context.getString(local.category.labelRes))
        }
        val localPolicyNote = formatPolicySummary(localStore, local.category)

        val shouldSkipCloudForEco = settings.ecoModeOnDeviceFirst &&
            !forceCloudAi &&
            local.confidenceScore >= 0.85f &&
            sharedText.trim().length >= 25

        if (shouldSkipCloudForEco) {
            val entity = ReceiptEntity(
                storeName = localStore,
                itemTitle = localItem,
                category = local.category.name,
                totalAmount = local.totalAmount,
                currency = local.currency,
                purchaseDateEpochDay = local.purchaseDateEpochDay,
                returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                returnDateVerified = local.returnDateVerified,
                warrantyEndEpochDay = local.warrantyEndEpochDay,
                warrantyDateVerified = local.warrantyDateVerified,
                serialNumber = local.serialNumber,
                notes = localPolicyNote,
                rawOcrText = sharedText,
                extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                extractionEngineUsed = context.getString(R.string.engine_shared_text_fast),
            )
            return ScanIngestionSummary(
                receipt = entity,
                usedCloudAi = false,
                queuedDueToQuota = false,
                statusBanner = context.getString(R.string.banner_local_eco),
            )
        }

        val outcome = aiExtractor.extractStructured(
            ocrText = sharedText,
            qrPayload = "",
            bitmap = null,
            simulateQuotaExceeded = BuildConfig.DEBUG && settings.simulateQuotaExceeded,
        )
        val entity = when (outcome) {
            is AiExtractionOutcome.Success -> {
                val res = outcome.result
                val purchaseDay = VaultDate.parseIsoToEpochDay(res.purchaseDateIso)
                    ?: local.purchaseDateEpochDay
                ReceiptEntity(
                    storeName = res.storeName,
                    itemTitle = res.itemTitle,
                    category = res.category.name,
                    totalAmount = if (res.totalAmount > 0.0) res.totalAmount else local.totalAmount,
                    currency = res.currency,
                    purchaseDateEpochDay = purchaseDay,
                    returnDeadlineEpochDay = res.returnDaysFromPurchase?.let { VaultDate.plusDays(purchaseDay, it) }
                        ?: local.returnDeadlineEpochDay,
                    returnDateVerified = res.returnDateExplicitlyPrinted,
                    warrantyEndEpochDay = res.warrantyMonthsFromPurchase?.takeIf { it > 0 }?.let { VaultDate.plusMonths(purchaseDay, it) }
                        ?: local.warrantyEndEpochDay,
                    warrantyDateVerified = res.warrantyDateExplicitlyPrinted,
                    serialNumber = res.serialNumber.ifBlank { local.serialNumber },
                    notes = res.policySummary,
                    rawOcrText = sharedText,
                    extractionStatus = ExtractionStatus.AI_VERIFIED.name,
                    extractionEngineUsed = res.modelUsed,
                )
            }
            is AiExtractionOutcome.QuotaOrTransientExhausted -> {
                ReceiptEntity(
                    storeName = localStore,
                    itemTitle = localItem,
                    category = local.category.name,
                    totalAmount = local.totalAmount,
                    currency = local.currency,
                    purchaseDateEpochDay = local.purchaseDateEpochDay,
                    returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                    returnDateVerified = local.returnDateVerified,
                    warrantyEndEpochDay = local.warrantyEndEpochDay,
                    warrantyDateVerified = local.warrantyDateVerified,
                    serialNumber = local.serialNumber,
                    notes = localPolicyNote,
                    rawOcrText = sharedText,
                    extractionStatus = ExtractionStatus.QUEUED_FOR_AI.name,
                    extractionEngineUsed = context.getString(R.string.engine_shared_text_queued),
                )
            }
            is AiExtractionOutcome.FatalError -> {
                ReceiptEntity(
                    storeName = localStore,
                    itemTitle = localItem,
                    category = local.category.name,
                    totalAmount = local.totalAmount,
                    currency = local.currency,
                    purchaseDateEpochDay = local.purchaseDateEpochDay,
                    returnDeadlineEpochDay = local.returnDeadlineEpochDay,
                    returnDateVerified = local.returnDateVerified,
                    warrantyEndEpochDay = local.warrantyEndEpochDay,
                    warrantyDateVerified = local.warrantyDateVerified,
                    serialNumber = local.serialNumber,
                    notes = localPolicyNote,
                    rawOcrText = sharedText,
                    extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                    extractionEngineUsed = context.getString(R.string.engine_shared_text_fast),
                )
            }
        }
        return ScanIngestionSummary(
            receipt = entity,
            usedCloudAi = outcome is AiExtractionOutcome.Success,
            queuedDueToQuota = outcome is AiExtractionOutcome.QuotaOrTransientExhausted,
            statusBanner = when (outcome) {
                is AiExtractionOutcome.Success -> context.getString(R.string.banner_ai_done)
                is AiExtractionOutcome.QuotaOrTransientExhausted -> context.getString(R.string.banner_ai_queued)
                is AiExtractionOutcome.FatalError -> context.getString(R.string.banner_text_imported)
            },
        )
    }

    suspend fun saveReceipt(receipt: ReceiptEntity, countAsSuccessOp: Boolean = true): DonationEngagementState {
        dao.upsertReceipt(receipt.copy(updatedAtMillis = System.currentTimeMillis()))
        if (receipt.parsedExtractionStatus == ExtractionStatus.QUEUED_FOR_AI && !receipt.archived) {
            ReceiptWorkScheduler.enqueueAiPolish(context)
        }
        ReceiptWorkScheduler.runImmediateDeadlineCheck(context)
        return if (countAsSuccessOp) {
            prefs.incrementSuccessfulOperations()
        } else {
            prefs.getDonationSnapshot()
        }
    }

    suspend fun addAttachmentPhoto(receiptId: String, sourceUri: Uri): ReceiptEntity? {
        val existing = dao.getReceiptById(receiptId) ?: return null
        val persisted = ocrEngine.persistImageLocally(sourceUri)
        val combined = (existing.attachmentUriList + persisted).joinToString("|")
        val updated = existing.copy(
            extraAttachmentUris = combined,
            updatedAtMillis = System.currentTimeMillis(),
        )
        dao.upsertReceipt(updated)
        return updated
    }

    suspend fun retryQueuedAiNow(): Int {
        ReceiptWorkScheduler.enqueueAiPolish(context)
        return dao.getQueuedReceiptsForAi().size
    }

    suspend fun deleteReceipt(id: String) = withContext(Dispatchers.IO) {
        val existing = dao.getReceiptById(id)
        dao.deleteReceiptById(id)
        if (existing != null) {
            ocrEngine.deleteLocalImageIfOwned(existing.imageUri)
            existing.attachmentUriList.forEach { ocrEngine.deleteLocalImageIfOwned(it) }
        }
    }

    suspend fun discardDraft(receipt: ReceiptEntity) = withContext(Dispatchers.IO) {
        dao.deleteReceiptById(receipt.id)
        ocrEngine.deleteLocalImageIfOwned(receipt.imageUri)
        receipt.attachmentUriList.forEach { ocrEngine.deleteLocalImageIfOwned(it) }
    }

    suspend fun draftWarrantyClaim(receipt: ReceiptEntity, issue: String): Result<String> {
        val settings = prefs.getSettingsSnapshot()
        return aiExtractor.draftWarrantyClaimEmail(
            receipt = receipt,
            issueDescription = issue,
            simulateQuotaExceeded = BuildConfig.DEBUG && settings.simulateQuotaExceeded,
        )
    }

    private fun formatPolicySummary(storeName: String, category: ReceiptCategory): String {
        val policy = StorePolicyKnowledgeBase.lookupPolicy(storeName, category)
        return when {
            policy.isKnownRetailer && policy.returnDays > 0 && policy.warrantyMonths > 0 ->
                context.getString(R.string.policy_return_warranty_summary, policy.returnDays, policy.warrantyMonths)
            policy.isKnownRetailer && policy.returnDays > 0 ->
                context.getString(R.string.policy_return_only_summary, policy.returnDays)
            else ->
                context.getString(R.string.policy_estimated_rule, context.getString(category.labelRes), policy.returnDays)
        }
    }

    suspend fun recordSuccessfulOperation(): DonationEngagementState =
        prefs.incrementSuccessfulOperations()

    suspend fun exportVaultCsvUri(): Uri = withContext(Dispatchers.IO) {
        val receipts = dao.getAllReceiptsOnce()
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val csvFile = File(exportDir, "receipt_vault_export.csv")
        val sb = StringBuilder()
        sb.appendLine("id,store,item,category,total,currency,purchase_date,return_deadline,return_verified,warranty_end,warranty_verified,serial_number,status,archived")
        receipts.forEach { r ->
            fun csv(s: String) = "\"${s.replace("\"", "\"\"")}\""
            val pDate = VaultDate.formatIso(r.purchaseDateEpochDay)
            val rDate = r.returnDeadlineEpochDay?.let { VaultDate.formatIso(it) }.orEmpty()
            val wDate = r.warrantyEndEpochDay?.let { VaultDate.formatIso(it) }.orEmpty()
            sb.appendLine(
                listOf(
                    csv(r.id),
                    csv(r.storeName),
                    csv(r.itemTitle),
                    csv(context.getString(r.parsedCategory.labelRes)),
                    String.format(Locale.US, "%.2f", r.totalAmount),
                    csv(r.currency),
                    csv(pDate),
                    csv(rDate),
                    r.returnDateVerified.toString(),
                    csv(wDate),
                    r.warrantyDateVerified.toString(),
                    csv(r.serialNumber),
                    csv(context.getString(r.parsedExtractionStatus.labelRes)),
                    r.archived.toString(),
                ).joinToString(",")
            )
        }
        csvFile.writeText(sb.toString())
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
    }
}
