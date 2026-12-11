package com.example.data

import java.util.concurrent.TimeUnit

sealed interface PostOpDonationTrigger {
    data object None : PostOpDonationTrigger
    data object SubtlePostOpCard : PostOpDonationTrigger
    data class MilestoneSheet(val milestoneCount: Int) : PostOpDonationTrigger
}

/**
 * Smart non-intrusive engagement rules:
 * - NEVER prompts at app start or for brand-new/casual users.
 * - Permanently silenced once the user unlocks Active Supporter status.
 * - Enforces multi-day cooldowns so users are never bothered repeatedly.
 */
object DonationEngagementManager {
    private const val MIN_OPS_FOR_BANNER = 3
    private const val MIN_LAUNCHES_FOR_BANNER = 3
    private const val MIN_DAYS_SINCE_INSTALL_FOR_BANNER = 2L
    private const val BANNER_DISMISS_COOLDOWN_DAYS = 14L
    private const val AUTO_PROMPT_COOLDOWN_DAYS = 30L
    private val MILESTONES = listOf(7, 10, 25, 50, 100)

    fun shouldShowHomeBanner(
        state: DonationEngagementState,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (state.supporterUnlocked) return false
        if (state.firstInstallMillis <= 0L) return false
        if (state.successfulOperationsCount < MIN_OPS_FOR_BANNER) return false
        if (state.appLaunchCount < MIN_LAUNCHES_FOR_BANNER) return false

        val daysSinceInstall = TimeUnit.MILLISECONDS.toDays(
            (nowMillis - state.firstInstallMillis).coerceAtLeast(0L)
        )
        if (daysSinceInstall < MIN_DAYS_SINCE_INSTALL_FOR_BANNER) return false

        if (state.lastBannerDismissedMillis > 0L) {
            val daysSinceDismiss = TimeUnit.MILLISECONDS.toDays(
                (nowMillis - state.lastBannerDismissedMillis).coerceAtLeast(0L)
            )
            if (daysSinceDismiss < BANNER_DISMISS_COOLDOWN_DAYS) return false
        }
        return true
    }

    fun evaluatePostOperationTrigger(
        state: DonationEngagementState,
        nowMillis: Long = System.currentTimeMillis(),
    ): PostOpDonationTrigger {
        if (state.supporterUnlocked) return PostOpDonationTrigger.None
        val ops = state.successfulOperationsCount
        if (ops < MIN_OPS_FOR_BANNER) return PostOpDonationTrigger.None

        val autoPromptCooldownElapsed = state.lastAutoPromptMillis <= 0L ||
            TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastAutoPromptMillis).coerceAtLeast(0L)) >= AUTO_PROMPT_COOLDOWN_DAYS

        val hitMilestone = MILESTONES.firstOrNull { it == ops && it > state.lastMilestoneShown }
        if (hitMilestone != null && autoPromptCooldownElapsed) {
            return PostOpDonationTrigger.MilestoneSheet(hitMilestone)
        }

        val bannerCooldownElapsed = state.lastBannerDismissedMillis <= 0L ||
            TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastBannerDismissedMillis).coerceAtLeast(0L)) >= BANNER_DISMISS_COOLDOWN_DAYS

        // Show a gentle embedded card on peak-satisfaction moments only when not recently dismissed
        if (ops >= MIN_OPS_FOR_BANNER && bannerCooldownElapsed && autoPromptCooldownElapsed) {
            return PostOpDonationTrigger.SubtlePostOpCard
        }

        return PostOpDonationTrigger.None
    }
}
