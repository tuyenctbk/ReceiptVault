package com.example.data

import com.example.util.VaultDate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PolicySuggestion(
    val storeDisplayName: String,
    val returnDays: Int,
    val warrantyMonths: Int,
    val policyNote: String,
)

data class LocalHeuristicExtraction(
    val storeName: String,
    val itemTitle: String,
    val category: ReceiptCategory,
    val totalAmount: Double,
    val currency: String,
    val purchaseDateEpochDay: Long,
    val returnDeadlineEpochDay: Long?,
    val returnDateVerified: Boolean,
    val warrantyEndEpochDay: Long?,
    val warrantyDateVerified: Boolean,
    val serialNumber: String,
    val confidenceScore: Float,
    val engineLabel: String,
)

object StorePolicyKnowledgeBase {
    private val knownRetailers = listOf(
        PolicySuggestion("Apple Store", 14, 12, "14-day return window; 1-year limited warranty"),
        PolicySuggestion("Best Buy", 15, 12, "15-day standard electronics return; 1-yr manufacturer warranty"),
        PolicySuggestion("Amazon", 30, 12, "30-day return window for most items"),
        PolicySuggestion("Target", 90, 12, "90-day standard return (30 days for most electronics)"),
        PolicySuggestion("Walmart", 90, 12, "90-day return (30 days for consumer electronics)"),
        PolicySuggestion("Costco", 90, 24, "90-day electronics return; Costco 2-year appliance/TV warranty"),
        PolicySuggestion("Home Depot", 90, 12, "90-day return; manufacturer tool warranty"),
        PolicySuggestion("Lowe's", 90, 12, "90-day return (48h/30d major appliances)"),
        PolicySuggestion("IKEA", 180, 24, "180-day opened / 365-day unopened return policy"),
        PolicySuggestion("B&H Photo", 30, 12, "30-day return window; 1-year manufacturer warranty"),
        PolicySuggestion("Micro Center", 15, 12, "15-day laptop/CPU return; 30-day accessories"),
        PolicySuggestion("Uniqlo", 30, 0, "30-day unworn apparel return with tags"),
        PolicySuggestion("Nike", 60, 0, "60-day wear-test return window"),
        PolicySuggestion("CVS Pharmacy", 60, 0, "60-day return; FSA/HSA eligible items"),
        PolicySuggestion("Walgreens", 30, 0, "30-day return; FSA/HSA eligible items"),
        PolicySuggestion("Dien May Xanh", 30, 24, "30-day 1-for-1 defect exchange; 12-24m warranty"),
        PolicySuggestion("FPT Shop", 30, 12, "30-day defect exchange; 12-month official warranty"),
        PolicySuggestion("CellphoneS", 30, 12, "30-day 1-for-1 hardware exchange; 12-month warranty"),
    )

    fun lookupPolicy(storeName: String, category: ReceiptCategory): PolicySuggestion {
        val normalized = storeName.trim().lowercase(Locale.US)
        val matched = knownRetailers.firstOrNull { retailer ->
            normalized.contains(retailer.storeDisplayName.lowercase(Locale.US)) ||
                retailer.storeDisplayName.lowercase(Locale.US).split(" ").any { word ->
                    word.length >= 4 && normalized.contains(word)
                }
        }
        if (matched != null) {
            val adjustedReturn = when {
                (matched.storeDisplayName == "Target" || matched.storeDisplayName == "Walmart") &&
                    (category == ReceiptCategory.ELECTRONICS || category == ReceiptCategory.COMPUTING) -> 30
                else -> matched.returnDays
            }
            val warranty = if (category == ReceiptCategory.APPAREL || category == ReceiptCategory.HEALTH_FSA) {
                0
            } else {
                maxOf(matched.warrantyMonths, category.defaultWarrantyMonths)
            }
            return matched.copy(returnDays = adjustedReturn, warrantyMonths = warranty)
        }
        return PolicySuggestion(
            storeDisplayName = storeName.ifBlank { "Retailer" },
            returnDays = category.defaultReturnDays,
            warrantyMonths = category.defaultWarrantyMonths,
            policyNote = "Estimated ${category.displayName.lowercase(Locale.US)} rule (${category.defaultReturnDays}d return)",
        )
    }

    fun inferCategory(text: String, storeName: String): ReceiptCategory {
        val haystack = "$storeName\n$text".lowercase(Locale.US)
        return when {
            listOf("macbook", "laptop", "thinkpad", "ssd", "keyboard", "monitor", "micro center", "cpu", "gpu")
                .any { it in haystack } -> ReceiptCategory.COMPUTING
            listOf("headphone", "earbuds", "airpods", "sony wh", "bose", "speaker", "watch", "garmin")
                .any { it in haystack } -> ReceiptCategory.AUDIO
            listOf("iphone", "ipad", "pixel", "galaxy", "camera", "tv", "oled", "best buy", "apple", "b&h", "fpt", "cellphones")
                .any { it in haystack } -> ReceiptCategory.ELECTRONICS
            listOf("dyson", "espresso", "blender", "washer", "dryer", "fridge", "microwave", "vacuum", "dien may")
                .any { it in haystack } -> ReceiptCategory.APPLIANCES
            listOf("drill", "dewalt", "makita", "milwaukee", "home depot", "lowe", "wrench", "saw")
                .any { it in haystack } -> ReceiptCategory.TOOLS
            listOf("ikea", "desk", "chair", "sofa", "mattress", "lamp")
                .any { it in haystack } -> ReceiptCategory.HOME
            listOf("fsa", "hsa", "rx", "pharmacy", "cvs", "walgreens", "thermometer", "blood pressure")
                .any { it in haystack } -> ReceiptCategory.HEALTH_FSA
            listOf("nike", "adidas", "uniqlo", "zara", "jacket", "shoes", "shirt")
                .any { it in haystack } -> ReceiptCategory.APPAREL
            else -> ReceiptCategory.GENERAL
        }
    }

    fun parseLocalFastPath(
        rawOcrText: String,
        qrPayload: String = "",
        defaultCurrency: String = "USD",
    ): LocalHeuristicExtraction {
        val combined = buildString {
            if (qrPayload.isNotBlank()) appendLine(qrPayload)
            append(rawOcrText)
        }
        val lines = combined.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val matchedRetailer = knownRetailers.firstOrNull { r ->
            combined.lowercase(Locale.US).contains(r.storeDisplayName.lowercase(Locale.US))
        }
        val detectedStore = matchedRetailer?.storeDisplayName ?: lines.firstOrNull { line ->
            line.length in 3..36 &&
                !line.startsWith("http", ignoreCase = true) &&
                line.count { it.isLetter() } >= 3
        }.orEmpty().ifBlank { "Scanned Store" }

        val category = inferCategory(combined, detectedStore)

        val currency = when {
            combined.contains("EUR") || combined.contains("€") -> "EUR"
            combined.contains("GBP") || combined.contains("£") -> "GBP"
            combined.contains("VND") || combined.contains("₫") -> "VND"
            else -> defaultCurrency
        }

        val totalRegex = Regex("""(?i)(?:total|amount\s*due|grand\s*total|balance|paid)\s*[:\-]?\s*[$€£]?\s*(\d{1,3}(?:,\d{3})+(?:\.\d{2})?|\d{1,6}(?:[.,]\d{2})?)""")
        val moneyRegex = Regex("""[$€£]\s*(\d{1,3}(?:,\d{3})+(?:\.\d{2})?|\d{1,6}(?:[.,]\d{2})?)""")
        val totalFromLabel = totalRegex.findAll(combined)
            .mapNotNull { parseLocalizedAmount(it.groupValues[1]) }
            .maxOrNull()
        val maxCurrencyValue = moneyRegex.findAll(combined)
            .mapNotNull { parseLocalizedAmount(it.groupValues[1]) }
            .maxOrNull()
        val totalAmount = totalFromLabel ?: maxCurrencyValue ?: 0.0

        val detectedPurchaseDay = extractEpochDay(combined)
        val purchaseDay = detectedPurchaseDay ?: VaultDate.todayEpochDay()

        val explicitReturnDay = extractKeywordEpochDay(combined, listOf("return by", "return before", "return deadline", "refund until"))
        val explicitReturnDays = extractKeywordDays(combined, listOf("return within", "day return", "days return", "returns:"))
        val explicitWarrantyDay = extractKeywordEpochDay(combined, listOf("warranty until", "warranty exp", "warranty ends"))
        val explicitWarrantyYears = extractKeywordYears(combined, listOf("year warranty", "yr warranty", "years warranty"))

        val policy = lookupPolicy(detectedStore, category)

        val returnDeadlineEpochDay = when {
            explicitReturnDay != null -> explicitReturnDay
            explicitReturnDays != null -> VaultDate.plusDays(purchaseDay, explicitReturnDays)
            policy.returnDays > 0 -> VaultDate.plusDays(purchaseDay, policy.returnDays)
            else -> null
        }
        val returnVerified = explicitReturnDay != null || explicitReturnDays != null

        val warrantyEndEpochDay = when {
            explicitWarrantyDay != null -> explicitWarrantyDay
            explicitWarrantyYears != null -> VaultDate.plusYears(purchaseDay, explicitWarrantyYears)
            policy.warrantyMonths > 0 -> VaultDate.plusMonths(purchaseDay, policy.warrantyMonths)
            else -> null
        }
        val warrantyVerified = explicitWarrantyDay != null || explicitWarrantyYears != null

        val serialRegex = Regex("""(?i)(?:S/N|SN|Serial|IMEI)\s*[:#\-]?\s*([A-Z0-9\-]{6,22})""")
        val serialNumber = serialRegex.find(combined)?.groupValues?.getOrNull(1).orEmpty()

        val itemTitle = lines.firstOrNull { line ->
            !line.equals(detectedStore, ignoreCase = true) &&
                !line.contains("total", ignoreCase = true) &&
                !line.contains("subtotal", ignoreCase = true) &&
                !line.contains("tax", ignoreCase = true) &&
                !line.contains("receipt", ignoreCase = true) &&
                !line.startsWith("http", ignoreCase = true) &&
                line.count { it.isLetter() } >= 4 &&
                line.length in 4..48
        } ?: "${category.displayName} Purchase"

        var confidence = 0.25f
        if (matchedRetailer != null || detectedStore != "Scanned Store") confidence += 0.25f
        if (totalAmount > 0.0) confidence += 0.25f
        if (detectedPurchaseDay != null) confidence += 0.2f
        if (qrPayload.isNotBlank()) confidence += 0.15f

        val engineLabel = if (qrPayload.isNotBlank()) {
            "On-Device QR + OCR Fast Path"
        } else {
            "On-Device OCR Fast Path"
        }

        return LocalHeuristicExtraction(
            storeName = detectedStore,
            itemTitle = itemTitle,
            category = category,
            totalAmount = totalAmount,
            currency = currency,
            purchaseDateEpochDay = purchaseDay,
            returnDeadlineEpochDay = returnDeadlineEpochDay,
            returnDateVerified = returnVerified,
            warrantyEndEpochDay = warrantyEndEpochDay,
            warrantyDateVerified = warrantyVerified,
            serialNumber = serialNumber,
            confidenceScore = confidence.coerceAtMost(1f),
            engineLabel = engineLabel,
        )
    }

    private fun parseLocalizedAmount(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalized = when {
            trimmed.contains(',') && !trimmed.contains('.') && Regex("""^\d+,\d{2}$""").matches(trimmed) ->
                trimmed.replace(',', '.')
            else -> trimmed.replace(",", "")
        }
        return normalized.toDoubleOrNull()
    }

    private fun extractEpochDay(text: String): Long? {
        val isoRegex = Regex("""\b((?:19|20)\d{2})-(\d{1,2})-(\d{1,2})\b""")
        isoRegex.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            if (mo in 1..12 && d in 1..31) {
                VaultDate.parseIsoToEpochDay("$y-$mo-$d")?.let { return it }
            }
        }
        val slashRegex = Regex("""\b(\d{1,2})[/\-](\d{1,2})[/\-]((?:19|20)\d{2}|\d{2})\b""")
        slashRegex.find(text)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            val b = m.groupValues[2].toIntOrNull() ?: return@let
            val yRaw = m.groupValues[3].toIntOrNull() ?: return@let
            val year = if (yRaw < 100) 2000 + yRaw else yRaw
            val (month, day) = if (a > 12) b to a else a to b
            if (month in 1..12 && day in 1..31) {
                VaultDate.parseIsoToEpochDay("$year-$month-$day")?.let { return it }
            }
        }
        val namedMonthRegex = Regex("""\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{1,2}),?\s+((?:19|20)\d{2})\b""", RegexOption.IGNORE_CASE)
        namedMonthRegex.find(text)?.let { m ->
            val candidate = "${m.groupValues[1].take(3)} ${m.groupValues[2]} ${m.groupValues[3]}"
            val sdf = SimpleDateFormat("MMM d yyyy", Locale.US).apply { isLenient = false }
            runCatching {
                val date = sdf.parse(candidate) ?: return@let
                val cal = Calendar.getInstance().apply { time = date }
                return VaultDate.toEpochDay(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH),
                )
            }
        }
        return null
    }

    private fun extractKeywordEpochDay(text: String, keywords: List<String>): Long? {
        for (line in text.lines()) {
            val lower = line.lowercase(Locale.US)
            if (keywords.any { it in lower }) {
                extractEpochDay(line)?.let { return it }
            }
        }
        return null
    }

    private fun extractKeywordDays(text: String, keywords: List<String>): Int? {
        for (line in text.lines()) {
            val lower = line.lowercase(Locale.US)
            if (keywords.any { it in lower }) {
                val num = Regex("""\b(\d{1,3})\s*(?:day|days|d)\b""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (num != null && num in 1..365) return num
            }
        }
        return null
    }

    private fun extractKeywordYears(text: String, keywords: List<String>): Int? {
        for (line in text.lines()) {
            val lower = line.lowercase(Locale.US)
            if (keywords.any { it in lower }) {
                val num = Regex("""\b(\d{1,2})\s*(?:year|yr|years|yrs)\b""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (num != null && num in 1..10) return num
            }
        }
        return null
    }
}
