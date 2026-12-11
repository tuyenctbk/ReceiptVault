package com.example.data

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.R
import java.util.UUID

enum class ExtractionStatus(
    val label: String,
    @StringRes val labelRes: Int,
) {
    AI_VERIFIED("AI Extracted", R.string.status_extraction_ai),
    LOCAL_FAST_PATH("On-Device Fast Path", R.string.status_extraction_local),
    QUEUED_FOR_AI("Saved locally • AI queued", R.string.status_extraction_queued),
    MANUAL("Manual Entry", R.string.status_extraction_manual),
}

enum class ReceiptCategory(
    val displayName: String,
    @StringRes val labelRes: Int,
    val defaultReturnDays: Int,
    val defaultWarrantyMonths: Int,
) {
    ELECTRONICS("Electronics", R.string.cat_electronics, 15, 12),
    APPLIANCES("Appliances", R.string.cat_appliances, 30, 24),
    COMPUTING("Computing", R.string.cat_computing, 15, 12),
    AUDIO("Audio & Wearables", R.string.cat_audio, 30, 12),
    HOME("Home & Furniture", R.string.cat_home, 90, 12),
    APPAREL("Apparel & Shoes", R.string.cat_apparel, 30, 0),
    TOOLS("Tools & Hardware", R.string.cat_tools, 90, 24),
    HEALTH_FSA("Health / FSA", R.string.cat_health_fsa, 30, 0),
    GENERAL("General Retail", R.string.cat_general, 30, 0),
    ;

    companion object {
        fun fromRaw(raw: String?): ReceiptCategory =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) ||
                    it.displayName.equals(raw, ignoreCase = true)
            } ?: GENERAL
    }
}

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val storeName: String,
    val itemTitle: String,
    val category: String = ReceiptCategory.GENERAL.name,
    val totalAmount: Double = 0.0,
    val currency: String = "USD",
    val purchaseDateEpochDay: Long,
    val returnDeadlineEpochDay: Long? = null,
    val returnDateVerified: Boolean = false,
    val warrantyEndEpochDay: Long? = null,
    val warrantyDateVerified: Boolean = false,
    val serialNumber: String = "",
    val notes: String = "",
    val imageUri: String = "",
    val extraAttachmentUris: String = "",
    val rawOcrText: String = "",
    val ocrTokensJson: String = "",
    val qrPayload: String = "",
    val extractionStatus: String = ExtractionStatus.LOCAL_FAST_PATH.name,
    val extractionEngineUsed: String = "",
    val aiRetryCount: Int = 0,
    val archived: Boolean = false,
    val alertThreeDaysEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val parsedCategory: ReceiptCategory
        get() = ReceiptCategory.fromRaw(category)

    val parsedExtractionStatus: ExtractionStatus
        get() = ExtractionStatus.entries.firstOrNull { it.name == extractionStatus }
            ?: ExtractionStatus.LOCAL_FAST_PATH

    val attachmentUriList: List<String>
        get() = extraAttachmentUris.split("|").map { it.trim() }.filter { it.isNotEmpty() }
}
