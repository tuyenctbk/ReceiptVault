package com.example.data

import com.example.util.VaultDate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PolicySuggestion(
    val storeDisplayName: String,
    val returnDays: Int,
    val warrantyMonths: Int,
    val isKnownRetailer: Boolean = false,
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
    val hasQrPayload: Boolean = false,
)

object StorePolicyKnowledgeBase {
    private val knownRetailers = listOf(
        PolicySuggestion("Apple Store", 14, 12, isKnownRetailer = true),
        PolicySuggestion("Best Buy", 15, 12, isKnownRetailer = true),
        PolicySuggestion("Amazon", 30, 12, isKnownRetailer = true),
        PolicySuggestion("Target", 90, 12, isKnownRetailer = true),
        PolicySuggestion("Walmart", 90, 12, isKnownRetailer = true),
        PolicySuggestion("Costco", 90, 24, isKnownRetailer = true),
        PolicySuggestion("Home Depot", 90, 12, isKnownRetailer = true),
        PolicySuggestion("Lowe's", 90, 12, isKnownRetailer = true),
        PolicySuggestion("IKEA", 180, 24, isKnownRetailer = true),
        PolicySuggestion("B&H Photo", 30, 12, isKnownRetailer = true),
        PolicySuggestion("Micro Center", 15, 12, isKnownRetailer = true),
        PolicySuggestion("Uniqlo", 30, 0, isKnownRetailer = true),
        PolicySuggestion("Nike", 60, 0, isKnownRetailer = true),
        PolicySuggestion("CVS Pharmacy", 60, 0, isKnownRetailer = true),
        PolicySuggestion("Walgreens", 30, 0, isKnownRetailer = true),
        PolicySuggestion("Dien May Xanh", 30, 24, isKnownRetailer = true),
        PolicySuggestion("FPT Shop", 30, 12, isKnownRetailer = true),
        PolicySuggestion("CellphoneS", 30, 12, isKnownRetailer = true),
    )

    private val retailerAliases: Map<String, List<String>> = mapOf(
        "Apple Store" to listOf("apple store", "apple.com", "apple retail", "apple"),
        "Best Buy" to listOf("best buy", "bestbuy"),
        "Amazon" to listOf("amazon"),
        "Target" to listOf("target"),
        "Walmart" to listOf("walmart", "wal-mart"),
        "Costco" to listOf("costco"),
        "Home Depot" to listOf("home depot", "homedepot"),
        "Lowe's" to listOf("lowe's", "lowes"),
        "IKEA" to listOf("ikea"),
        "B&H Photo" to listOf("b&h photo", "b&h", "bhphoto"),
        "Micro Center" to listOf("micro center", "microcenter"),
        "Uniqlo" to listOf("uniqlo"),
        "Nike" to listOf("nike"),
        "CVS Pharmacy" to listOf("cvs pharmacy", "cvs/pharmacy", "cvs"),
        "Walgreens" to listOf("walgreens"),
        "Dien May Xanh" to listOf("dien may xanh", "điện máy xanh", "dienmayxanh"),
        "FPT Shop" to listOf("fpt shop", "fptshop"),
        "CellphoneS" to listOf("cellphones"),
    )

    private fun findMatchingRetailer(text: String): PolicySuggestion? {
        val normalized = text.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return null
        return knownRetailers.firstOrNull { retailer ->
            val aliases = retailerAliases[retailer.storeDisplayName]
                ?: listOf(retailer.storeDisplayName.lowercase(Locale.US))
            aliases.any { alias ->
                if (alias.length <= 4 && alias.all { it.isLetter() }) {
                    Regex("""\b${Regex.escape(alias)}\b""").containsMatchIn(normalized)
                } else {
                    normalized.contains(alias)
                }
            }
        }
    }

    fun lookupPolicy(storeName: String, category: ReceiptCategory): PolicySuggestion {
        val matched = findMatchingRetailer(storeName)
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
            storeDisplayName = storeName.trim(),
            returnDays = category.defaultReturnDays,
            warrantyMonths = category.defaultWarrantyMonths,
            isKnownRetailer = false,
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

        val matchedRetailer = findMatchingRetailer(combined)
        val detectedStore = matchedRetailer?.storeDisplayName ?: lines.firstOrNull { line ->
            line.length in 3..36 &&
                !line.startsWith("http", ignoreCase = true) &&
                line.count { it.isLetter() } >= 3
        }.orEmpty()

        val category = inferCategory(combined, detectedStore)

        val currency = when {
            combined.contains("€") || Regex("""\bEUR\b""").containsMatchIn(combined) -> "EUR"
            combined.contains("£") || Regex("""\bGBP\b""").containsMatchIn(combined) -> "GBP"
            combined.contains("₫") || Regex("""\bVND\b""").containsMatchIn(combined) -> "VND"
            combined.contains("$") || Regex("""\bUSD\b""").containsMatchIn(combined) -> "USD"
            else -> defaultCurrency
        }

        val amountPattern = """(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?|\d{1,9}(?:[.,]\d{2})?)"""
        val totalRegex = Regex("""(?i)(?:(?<!sub)\btotal\b|amount\s*due|grand\s*total|balance\s*due|total\s*paid|tổng\s*cộng|thành\s*tiền)\s*[:\-]?\s*[$€£₫]?\s*$amountPattern""")
        val moneyRegex = Regex("""[$€£₫]\s*$amountPattern|$amountPattern\s*(?:VND|₫|USD|EUR|GBP)\b""", RegexOption.IGNORE_CASE)
        val totalFromLabel = combined.lines()
            .filterNot { it.contains("subtotal", ignoreCase = true) || it.contains("sub-total", ignoreCase = true) }
            .flatMap { line -> totalRegex.findAll(line).toList() }
            .mapNotNull { parseLocalizedAmount(it.groupValues[1]) }
            .maxOrNull()
        val maxCurrencyValue = moneyRegex.findAll(combined)
            .mapNotNull { m ->
                val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
                parseLocalizedAmount(raw)
            }
            .maxOrNull()
        val totalAmount = totalFromLabel ?: maxCurrencyValue ?: 0.0

        val detectedPurchaseDay = extractPurchaseEpochDay(combined)
        val purchaseDay = detectedPurchaseDay ?: VaultDate.todayEpochDay()

        val explicitReturnDay = extractKeywordEpochDay(combined, listOf("return by", "return before", "return deadline", "refund until"))
        val explicitReturnDays = extractKeywordDays(combined, listOf("return within", "day return", "days return", "day refund", "days refund", "returns:"))
        val explicitWarrantyDay = extractKeywordEpochDay(combined, listOf("warranty until", "warranty exp", "warranty ends"))
        val explicitWarrantyYears = extractKeywordYears(combined, listOf("year warranty", "yr warranty", "years warranty", "yrs warranty"))
        val explicitWarrantyMonths = extractKeywordMonths(combined, listOf("month warranty", "months warranty", "mo warranty"))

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
            explicitWarrantyMonths != null -> VaultDate.plusMonths(purchaseDay, explicitWarrantyMonths)
            policy.warrantyMonths > 0 -> VaultDate.plusMonths(purchaseDay, policy.warrantyMonths)
            else -> null
        }
        val warrantyVerified = explicitWarrantyDay != null || explicitWarrantyYears != null || explicitWarrantyMonths != null

        val serialRegex = Regex("""(?i)(?:S/N|SN|Serial|IMEI)\s*[:#\-]?\s*([A-Z0-9\-]{6,22})""")
        val serialNumber = serialRegex.find(combined)?.groupValues?.getOrNull(1).orEmpty()

        val metadataPrefixes = listOf(
            "store:", "store #", "order #", "order:", "receipt", "invoice", "purchase date",
            "date:", "sku", "qty", "s/n", "sn:", "serial", "imei", "return ", "refund",
            "warranty", "subtotal", "sub-total", "sales tax", "tax:", "total:", "total ",
            "grand total", "balance", "thank you", "address:", "tel:", "phone:", "cashier",
            "register", "visa", "mastercard", "change", "payment", "auth",
        )
        val metadataContains = listOf(
            "subtotal", "sub-total", "sales tax", "grand total", "thank you",
            "purchase date", "return by", "return before", "return deadline", "warranty",
        )
        val addressWordRegex = Regex("""\b(?:ave|avenue|st|street|blvd|boulevard|rd|road|dr|drive|ln|lane|hwy|highway|pkwy|parkway|suite|ste|plaza|sq|square|mall|ny|ca|tx|fl|wa|il|uk)\b""", RegexOption.IGNORE_CASE)
        val streetNumberRegex = Regex("""^\d{2,5}\s+[A-Za-z]""")
        val zipOrPhoneRegex = Regex("""\b\d{5}(?:-\d{4})?\b|\(\d{3}\)\s*\d{3}[\s\-]\d{4}""")
        val itemTitle = lines.firstOrNull { line ->
            val lower = line.lowercase(Locale.US)
            val looksLikeAddress = streetNumberRegex.containsMatchIn(line) ||
                zipOrPhoneRegex.containsMatchIn(line) ||
                (line.contains(',') && addressWordRegex.containsMatchIn(line))
            (detectedStore.isBlank() || !lower.contains(detectedStore.lowercase(Locale.US))) &&
                metadataPrefixes.none { lower.startsWith(it) } &&
                metadataContains.none { lower.contains(it) } &&
                !looksLikeAddress &&
                !lower.startsWith("http") &&
                !Regex("""^[$€£₫]?\s*[\d,.\s]+$""").matches(line) &&
                line.count { it.isLetter() } >= 4 &&
                line.length in 4..56
        }.orEmpty()

        var confidence = 0.25f
        if (matchedRetailer != null || detectedStore.isNotBlank()) confidence += 0.25f
        if (totalAmount > 0.0) confidence += 0.25f
        if (detectedPurchaseDay != null) confidence += 0.2f
        if (qrPayload.isNotBlank()) confidence += 0.15f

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
            hasQrPayload = qrPayload.isNotBlank(),
        )
    }

    fun parseLocalizedAmount(raw: String): Double? {
        val trimmed = raw.trim()
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("₫", "")
            .replace(" ", "")
        if (trimmed.isEmpty()) return null
        val normalized = when {
            // European decimal comma with optional dot thousands: 1.299,95 or 49,95
            Regex("""^\d{1,3}(?:\.\d{3})*,\d{1,2}$""").matches(trimmed) ->
                trimmed.replace(".", "").replace(',', '.')
            Regex("""^\d+,\d{1,2}$""").matches(trimmed) ->
                trimmed.replace(',', '.')
            // Dot thousands only (e.g. VND 12.500.000)
            Regex("""^\d{1,3}(?:\.\d{3})+$""").matches(trimmed) ->
                trimmed.replace(".", "")
            // Standard US/international thousands commas: 1,299.99 or 5,490,000
            else -> trimmed.replace(",", "")
        }
        return normalized.toDoubleOrNull()?.takeIf { !it.isNaN() && it >= 0.0 }
    }

    private fun extractPurchaseEpochDay(text: String): Long? {
        val today = VaultDate.todayEpochDay()
        val excludeKeywords = listOf("return", "refund", "warranty", "expir", "valid until")
        val preferKeywords = listOf("purchase", "bought", "date", "order", "invoice", "issued")
        val lines = text.lines()
        val preferredDates = mutableListOf<Long>()
        val otherDates = mutableListOf<Long>()
        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            if (excludeKeywords.any { it in lower }) continue
            val day = extractEpochDay(line) ?: continue
            if (preferKeywords.any { it in lower }) {
                preferredDates.add(day)
            } else {
                otherDates.add(day)
            }
        }
        // Prefer dates on or before today (purchase dates are not in the future)
        preferredDates.firstOrNull { it <= today }?.let { return it }
        otherDates.firstOrNull { it <= today }?.let { return it }
        preferredDates.firstOrNull()?.let { return it }
        otherDates.firstOrNull()?.let { return it }
        return extractEpochDay(text)?.takeIf { it <= today }
    }

    fun extractDateEpochDay(text: String): Long? = extractEpochDay(text)

    fun extractSerialToken(text: String): String {
        val serialRegex = Regex("""(?i)(?:S/N|SN|Serial(?:\s*(?:No\.?|Number))?|IMEI)\s*[:#\-]?\s*([A-Z0-9\-]{4,24})""")
        serialRegex.find(text)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        val stripped = text.replace(Regex("""(?i)^(?:S/N|SN|Serial(?:\s*(?:No\.?|Number))?|IMEI)\s*[:#\-]?\s*"""), "").trim()
        return stripped
    }

    private fun extractEpochDay(text: String): Long? {
        val isoRegex = Regex("""\b((?:19|20)\d{2})\s*[-–]\s*(\d{1,2})\s*[-–]\s*(\d{1,2})\b""")
        isoRegex.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            if (mo in 1..12 && d in 1..31) {
                VaultDate.parseIsoToEpochDay("$y-$mo-$d")?.let { return it }
            }
        }
        val slashRegex = Regex("""\b(\d{1,2})\s*[/\-–]\s*(\d{1,2})\s*[/\-–]\s*((?:19|20)\d{2}|\d{2})\b""")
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
        val namedMonthRegex = Regex("""\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\.?\s+(\d{1,2}),?\s+((?:19|20)\d{2})\b""", RegexOption.IGNORE_CASE)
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
        val dayFirstMonthRegex = Regex("""\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\.?,?\s+((?:19|20)\d{2})\b""", RegexOption.IGNORE_CASE)
        dayFirstMonthRegex.find(text)?.let { m ->
            val candidate = "${m.groupValues[2].take(3)} ${m.groupValues[1]} ${m.groupValues[3]}"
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
                val num = Regex("""\b(\d{1,3})[\s\-]*(?:day|days|d)\b""", RegexOption.IGNORE_CASE)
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
                val num = Regex("""\b(\d{1,2})[\s\-]*(?:year|yr|years|yrs)\b""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (num != null && num in 1..10) return num
            }
        }
        return null
    }

    private fun extractKeywordMonths(text: String, keywords: List<String>): Int? {
        for (line in text.lines()) {
            val lower = line.lowercase(Locale.US)
            if (keywords.any { it in lower }) {
                val num = Regex("""\b(\d{1,3})[\s\-]*(?:month|months|mo)\b""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (num != null && num in 1..120) return num
            }
        }
        return null
    }
}
