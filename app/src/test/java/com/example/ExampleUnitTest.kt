package com.example

import com.example.billing.BillingConnectionState
import com.example.billing.BillingManager
import com.example.billing.PlayBillingUiState
import com.example.billing.SupportBillingViewModel
import com.example.data.DonationEngagementManager
import com.example.data.DonationEngagementState
import com.example.data.PostOpDonationTrigger
import com.example.data.ReceiptCategory
import com.example.data.StorePolicyKnowledgeBase
import com.example.util.DonationChannels
import com.example.util.VaultDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class ExampleUnitTest {
    @Test
    fun `vault date math adds days and months accurately across leap years`() {
        val epoch = VaultDate.toEpochDay(2024, 2, 15)
        assertEquals("2024-02-15", VaultDate.formatIso(epoch))
        val plus30 = VaultDate.plusDays(epoch, 30)
        assertEquals("2024-03-16", VaultDate.formatIso(plus30))
        val plus1Year = VaultDate.plusMonths(epoch, 12)
        assertEquals("2025-02-15", VaultDate.formatIso(plus1Year))
    }

    @Test
    fun `local fast path extracts retailer amount date and policy`() {
        val sample = """
            BEST BUY #0412
            Sony WH-1000XM5 Headphones
            Purchase Date: 2025-05-10
            Total: $329.99
            S/N: SN984221AB
        """.trimIndent()

        val parsed = StorePolicyKnowledgeBase.parseLocalFastPath(sample)
        assertEquals("Best Buy", parsed.storeName)
        assertEquals(329.99, parsed.totalAmount, 0.01)
        assertEquals("SN984221AB", parsed.serialNumber)
        assertEquals(ReceiptCategory.AUDIO, parsed.category)
        assertEquals(VaultDate.toEpochDay(2025, 5, 10), parsed.purchaseDateEpochDay)
        assertEquals(VaultDate.toEpochDay(2025, 5, 25), parsed.returnDeadlineEpochDay)
        assertFalse(parsed.returnDateVerified)
    }

    @Test
    fun `donation safeguard blocks brand new users and respects cooldowns and supporter badge`() {
        val dayMs = TimeUnit.DAYS.toMillis(1)
        val install = 1_700_000_000_000L

        val newUser = DonationEngagementState(
            firstInstallMillis = install,
            appLaunchCount = 1,
            successfulOperationsCount = 1,
        )
        assertFalse(DonationEngagementManager.shouldShowHomeBanner(newUser, nowMillis = install + dayMs))
        assertEquals(
            PostOpDonationTrigger.None,
            DonationEngagementManager.evaluatePostOperationTrigger(newUser, nowMillis = install + dayMs),
        )

        val engaged = DonationEngagementState(
            firstInstallMillis = install,
            appLaunchCount = 3,
            successfulOperationsCount = 3,
        )
        assertTrue(DonationEngagementManager.shouldShowHomeBanner(engaged, nowMillis = install + 3 * dayMs))

        val dismissed = engaged.copy(lastBannerDismissedMillis = install + 3 * dayMs)
        assertFalse(DonationEngagementManager.shouldShowHomeBanner(dismissed, nowMillis = install + 10 * dayMs))
        assertTrue(DonationEngagementManager.shouldShowHomeBanner(dismissed, nowMillis = install + 17 * dayMs))

        val milestoneUser = engaged.copy(successfulOperationsCount = 7)
        assertEquals(
            PostOpDonationTrigger.MilestoneSheet(7),
            DonationEngagementManager.evaluatePostOperationTrigger(milestoneUser, nowMillis = install + 5 * dayMs),
        )

        val supporter = milestoneUser.copy(supporterUnlocked = true)
        assertFalse(DonationEngagementManager.shouldShowHomeBanner(supporter, nowMillis = install + 30 * dayMs))
        assertEquals(
            PostOpDonationTrigger.None,
            DonationEngagementManager.evaluatePostOperationTrigger(supporter, nowMillis = install + 30 * dayMs),
        )
    }

    @Test
    fun `paypal and kofi donation url builders handle presets custom decimals and edge cases`() {
        assertEquals("https://paypal.me/receiptvault/3USD", DonationChannels.buildPayPalUrl("3"))
        assertEquals("https://paypal.me/receiptvault/5USD", DonationChannels.buildPayPalUrl("5"))
        assertEquals("https://paypal.me/receiptvault/10USD", DonationChannels.buildPayPalUrl("10"))
        assertEquals("https://paypal.me/receiptvault/12.50USD", DonationChannels.buildPayPalUrl("12.5"))
        assertEquals("https://paypal.me/receiptvault/4.25USD", DonationChannels.buildPayPalUrl("4,25"))
        assertEquals("https://paypal.me/receiptvault/9USD", DonationChannels.buildPayPalUrl("$9.00"))
        assertEquals("https://paypal.me/receiptvault", DonationChannels.buildPayPalUrl(""))
        assertEquals("https://paypal.me/receiptvault", DonationChannels.buildPayPalUrl("0"))
        assertEquals("https://paypal.me/receiptvault", DonationChannels.buildPayPalUrl("-5"))
        assertEquals("https://paypal.me/receiptvault", DonationChannels.buildPayPalUrl("abc"))
        assertNull(DonationChannels.sanitizeAmount("999999"))
        assertEquals("https://ko-fi.com/receiptvault", DonationChannels.buildKoFiUrl())
    }

    @Test
    fun `billing manager and activity-scoped viewmodel guard against missing activity session`() {
        assertFalse(BillingManager.isValidActivitySession(null))
        assertFalse(BillingManager.isForegroundActivitySession(null))
        assertFalse(BillingManager.isResumedActivitySession(null))
        assertEquals(3, BillingManager.SUPPORTER_PRODUCT_IDS.size)

        val manager = BillingManager(onPurchaseVerified = {}, onStatusFeedback = {})
        assertEquals(PlayBillingUiState.Idle, manager.uiState.value)
        assertEquals(BillingConnectionState.DISCONNECTED, manager.connectionState.value)
        manager.ensureActiveSession(null)
        assertTrue(manager.uiState.value is PlayBillingUiState.Unavailable)
        manager.release()
        assertEquals(BillingConnectionState.CLOSED, manager.connectionState.value)

        val vm = SupportBillingViewModel()
        vm.ensureActiveSession(null)
        assertTrue(vm.billingState.value is PlayBillingUiState.Unavailable)
        vm.reconnect(null)
        assertTrue(vm.billingState.value is PlayBillingUiState.Unavailable)
    }

    @Test
    fun `vault date strictly rejects invalid calendar dates and accepts leap day`() {
        assertNull(VaultDate.parseIsoToEpochDay("2025-02-31"))
        assertNull(VaultDate.parseIsoToEpochDay("2025-02-29"))
        assertNull(VaultDate.parseIsoToEpochDay("2025-13-01"))
        assertNull(VaultDate.parseIsoToEpochDay("not-a-date"))
        assertEquals(VaultDate.toEpochDay(2024, 2, 29), VaultDate.parseIsoToEpochDay("2024-02-29"))
    }

    @Test
    fun `local fast path parses european comma decimals thousands separators and pre 2020 dates`() {
        val euroReceipt = """
            IKEA BERLIN
            MALM Desk Oak
            Date: 2025-06-14
            Total: €49,95
        """.trimIndent()
        val parsedEuro = StorePolicyKnowledgeBase.parseLocalFastPath(euroReceipt)
        assertEquals("IKEA", parsedEuro.storeName)
        assertEquals("EUR", parsedEuro.currency)
        assertEquals(49.95, parsedEuro.totalAmount, 0.001)

        val highValueReceipt = """
            APPLE STORE
            MacBook Air M3
            Date: 2019-11-24
            Grand Total: $1,299.99
        """.trimIndent()
        val parsedUsd = StorePolicyKnowledgeBase.parseLocalFastPath(highValueReceipt)
        assertEquals("Apple Store", parsedUsd.storeName)
        assertEquals("USD", parsedUsd.currency)
        assertEquals(1299.99, parsedUsd.totalAmount, 0.001)
        assertEquals(VaultDate.toEpochDay(2019, 11, 24), parsedUsd.purchaseDateEpochDay)
    }

    @Test
    fun `smart prompt engine forbids rate and share on app start and enforces strict cooldowns`() {
        val dayMs = TimeUnit.DAYS.toMillis(1)
        val install = 1_700_000_000_000L

        val eligibleState = com.example.engagement.PromptTrackingState(
            firstInstallMillis = install,
            totalLaunches = 8,
            positiveActionCount = 8,
        )

        // Strictly forbidden on APP_START
        assertNull(
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = eligibleState,
                trigger = com.example.engagement.PromptTriggerContext.APP_START,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 12 * dayMs,
            ),
        )

        // Eligible for RateApp after positive milestone
        assertEquals(
            com.example.engagement.AutoSuggestionPrompt.RateApp,
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = eligibleState,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 12 * dayMs,
            ),
        )

        // Session cap blocks second prompt in same session
        assertNull(
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = eligibleState,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = true,
                nowMillis = install + 12 * dayMs,
            ),
        )

        // Global 14d cooldown blocks Share even if Rate is already completed
        val justRated = eligibleState.copy(
            rateCompleted = true,
            lastAnyPromptMillis = install + 12 * dayMs,
        )
        assertNull(
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = justRated,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 20 * dayMs,
            ),
        )

        // After 14d global cooldown, ShareApp becomes eligible
        assertEquals(
            com.example.engagement.AutoSuggestionPrompt.ShareApp,
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = justRated,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 27 * dayMs,
            ),
        )

        // 45d Rate dismiss cooldown & max 2 lifetime cap & opt-out
        val dismissedOnce = eligibleState.copy(
            ratePromptCount = 1,
            lastRatePromptMillis = install + 12 * dayMs,
            lastAnyPromptMillis = install + 12 * dayMs,
            shareOptedOut = true,
        )
        assertNull(
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = dismissedOnce,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 40 * dayMs,
            ),
        )
        assertEquals(
            com.example.engagement.AutoSuggestionPrompt.RateApp,
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = dismissedOnce,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 60 * dayMs,
            ),
        )

        val maxedOut = dismissedOnce.copy(ratePromptCount = 2)
        assertNull(
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = maxedOut,
                trigger = com.example.engagement.PromptTriggerContext.POST_POSITIVE_ACTION,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 120 * dayMs,
            ),
        )

        // UpdateApp triggers only when genuinely newer version is available
        val withUpdate = eligibleState.copy(
            latestAvailableVersionCode = 2,
            latestAvailableVersionName = "1.1.0",
        )
        assertEquals(
            com.example.engagement.AutoSuggestionPrompt.UpdateApp(2, "1.1.0"),
            com.example.engagement.SmartPromptEngine.evaluateSuggestion(
                state = withUpdate,
                trigger = com.example.engagement.PromptTriggerContext.APP_START,
                currentVersionCode = 1,
                onboardingCompleted = true,
                isUserBusy = false,
                sessionPromptAlreadyShown = false,
                nowMillis = install + 3 * dayMs,
            ),
        )
    }

    @Test
    fun `store policy lookup does not false-match generic words like store or shop`() {
        val localShoe = StorePolicyKnowledgeBase.lookupPolicy("Local Shoe Store", ReceiptCategory.APPAREL)
        assertEquals("Local Shoe Store", localShoe.storeDisplayName)
        assertEquals(30, localShoe.returnDays)
        assertEquals(0, localShoe.warrantyMonths)

        val coffeeShop = StorePolicyKnowledgeBase.lookupPolicy("Corner Coffee Shop", ReceiptCategory.GENERAL)
        assertEquals("Corner Coffee Shop", coffeeShop.storeDisplayName)
        assertEquals(30, coffeeShop.returnDays)

        val apple = StorePolicyKnowledgeBase.lookupPolicy("Apple Store Fifth Ave", ReceiptCategory.ELECTRONICS)
        assertEquals("Apple Store", apple.storeDisplayName)
        assertEquals(14, apple.returnDays)
    }

    @Test
    fun `localized amount and currency parsing handles thousands separators VND and avoids EUR substring false positives`() {
        assertEquals(1299.99, StorePolicyKnowledgeBase.parseLocalizedAmount("$1,299.99")!!, 0.001)
        assertEquals(49.95, StorePolicyKnowledgeBase.parseLocalizedAmount("€49,95")!!, 0.001)
        assertEquals(1299.95, StorePolicyKnowledgeBase.parseLocalizedAmount("1.299,95")!!, 0.001)
        assertEquals(12_500_000.0, StorePolicyKnowledgeBase.parseLocalizedAmount("12.500.000₫")!!, 0.001)

        val neuralReceipt = """
            NEURAL TECH LABS EUROPE
            USB-C Hub Pro
            Return by: 2025-07-01
            Purchase Date: 2025-06-01
            Total: $89.50
        """.trimIndent()
        val parsed = StorePolicyKnowledgeBase.parseLocalFastPath(neuralReceipt, defaultCurrency = "USD")
        assertEquals("USD", parsed.currency)
        assertEquals(89.50, parsed.totalAmount, 0.001)
        assertEquals(VaultDate.toEpochDay(2025, 6, 1), parsed.purchaseDateEpochDay)
        assertEquals(VaultDate.toEpochDay(2025, 7, 1), parsed.returnDeadlineEpochDay)
        assertTrue(parsed.returnDateVerified)

        val vndReceipt = """
            FPT Shop
            iPhone 16 Pro
            Date: 2025-05-10
            Total: 28.990.000₫
        """.trimIndent()
        val parsedVnd = StorePolicyKnowledgeBase.parseLocalFastPath(vndReceipt, defaultCurrency = "USD")
        assertEquals("FPT Shop", parsedVnd.storeName)
        assertEquals("VND", parsedVnd.currency)
        assertEquals(28_990_000.0, parsedVnd.totalAmount, 0.01)
    }

    @Test
    fun `monthsBetween computes accurate warranty spans across leap years`() {
        val start = VaultDate.toEpochDay(2024, 1, 15)
        assertEquals(6, VaultDate.monthsBetween(start, VaultDate.plusMonths(start, 6)))
        assertEquals(12, VaultDate.monthsBetween(start, VaultDate.plusMonths(start, 12)))
        assertEquals(24, VaultDate.monthsBetween(start, VaultDate.plusMonths(start, 24)))
        assertEquals(36, VaultDate.monthsBetween(start, VaultDate.plusMonths(start, 36)))
    }

    @Test
    fun `local fast path ignores subtotal store header and future return dates`() {
        val bestBuy = """
            BEST BUY #0412
            Store: San Francisco Union Sq
            Order #: BBY01-80694421
            Purchase Date: 2026-12-01
            Sony WH-1000XM6 Headphones
            SKU: 6582910  Qty: 1
            S/N: SN984221XM6
            Subtotal: $321.83
            Sales Tax: $28.16
            Total: $349.99
            Return by: 2026-12-16
            1 Year Warranty Included
        """.trimIndent()
        val parsed = StorePolicyKnowledgeBase.parseLocalFastPath(bestBuy)
        assertEquals("Best Buy", parsed.storeName)
        assertEquals("Sony WH-1000XM6 Headphones", parsed.itemTitle)
        assertEquals(349.99, parsed.totalAmount, 0.001)
        assertEquals("SN984221XM6", parsed.serialNumber)
        assertEquals(VaultDate.toEpochDay(2026, 12, 1), parsed.purchaseDateEpochDay)
        assertEquals(VaultDate.toEpochDay(2026, 12, 16), parsed.returnDeadlineEpochDay)
        assertTrue(parsed.returnDateVerified)
        assertTrue(parsed.warrantyDateVerified)
    }

    @Test
    fun `local fast path handles hyphenated return policies month warranties day-first dates and serial tokens`() {
        val receipt = """
            AMAZON UK
            Kindle Paperwhite Signature
            Order Date: 16 Dec 2026
            Total: £189.99
            30-day return policy
            18-month warranty included
            Serial # G001-9988-ABCD
        """.trimIndent()

        val parsed = StorePolicyKnowledgeBase.parseLocalFastPath(receipt)
        assertEquals("Amazon", parsed.storeName)
        assertEquals("GBP", parsed.currency)
        assertEquals(189.99, parsed.totalAmount, 0.001)
        assertEquals(VaultDate.toEpochDay(2026, 12, 16), parsed.purchaseDateEpochDay)
        assertEquals(VaultDate.toEpochDay(2027, 1, 15), parsed.returnDeadlineEpochDay)
        assertEquals(VaultDate.plusMonths(VaultDate.toEpochDay(2026, 12, 16), 18), parsed.warrantyEndEpochDay)
        assertTrue(parsed.returnDateVerified)
        assertTrue(parsed.warrantyDateVerified)
        assertEquals("G001-9988-ABCD", parsed.serialNumber)

        assertEquals(
            VaultDate.toEpochDay(2026, 12, 16),
            StorePolicyKnowledgeBase.extractDateEpochDay("Return by: 2026-12-16"),
        )
        assertEquals("SN984221XM6", StorePolicyKnowledgeBase.extractSerialToken("S/N SN984221XM6"))
        assertEquals("C02Z91K8Q6LR", StorePolicyKnowledgeBase.extractSerialToken("Serial # C02Z91K8Q6LR"))

        val bhReceipt = """
            B&H PHOTO VIDEO
            420 Ninth Ave, New York
            Invoice #: BH-7741920
            Purchase Date: 2026-12-18
            Sony A7C II Mirrorless Camera
            Total: $1,499.00
        """.trimIndent()
        val parsedBh = StorePolicyKnowledgeBase.parseLocalFastPath(bhReceipt)
        assertEquals("B&H Photo", parsedBh.storeName)
        assertEquals("Sony A7C II Mirrorless Camera", parsedBh.itemTitle)

        val appleAddressReceipt = """
            APPLE STORE
            Fifth Avenue, New York
            Order #: W948201144
            Purchase Date: 2026-12-10
            MacBook Air M4 13-inch
            Grand Total: $1,199.00
        """.trimIndent()
        val parsedApple = StorePolicyKnowledgeBase.parseLocalFastPath(appleAddressReceipt)
        assertEquals("Apple Store", parsedApple.storeName)
        assertEquals("MacBook Air M4 13-inch", parsedApple.itemTitle)

        // Tolerate OCR whitespace around hyphens on thermal receipts
        val spacedOcrDates = """
            BEST BUY #0412
            Purchase Date: 2026 -12 -12
            Sony WH-1000XM6 Headphones
            Total: $349.99
            Return by: 2026-12- 27
        """.trimIndent()
        val parsedSpaced = StorePolicyKnowledgeBase.parseLocalFastPath(spacedOcrDates)
        assertEquals(VaultDate.toEpochDay(2026, 12, 12), parsedSpaced.purchaseDateEpochDay)
        assertEquals(VaultDate.toEpochDay(2026, 12, 27), parsedSpaced.returnDeadlineEpochDay)
        assertTrue(parsedSpaced.returnDateVerified)
        assertTrue(parsedSpaced.confidenceScore >= 0.85f)
    }
}
