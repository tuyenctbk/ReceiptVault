package com.example.engagement

import java.util.concurrent.TimeUnit

enum class PromptTriggerContext {
    /** Cold launch or foreground resume — strictly forbids Rate & Share prompts. */
    APP_START,

    /** Resting moment immediately after user completes a meaningful value action (e.g., save receipt, export CSV). */
    POST_POSITIVE_ACTION,
}

enum class PromptUserOutcome {
    ACCEPTED,
    DISMISSED_LATER,
    NEVER_ASK_AGAIN,
}

sealed interface AutoSuggestionPrompt {
    val typeName: String

    data class UpdateApp(
        val targetVersionCode: Int,
        val targetVersionName: String,
    ) : AutoSuggestionPrompt {
        override val typeName: String = "update_$targetVersionCode"
    }

    data object RateApp : AutoSuggestionPrompt {
        override val typeName: String = "rate_app"
    }

    data object ShareApp : AutoSuggestionPrompt {
        override val typeName: String = "share_app"
    }
}

/**
 * Ultra-low-frequency smart scheduling algorithm for Update, Rate, and Share suggestions.
 *
 * Anti-nag guarantees:
 * 1. Never shows Rate or Share at app start (only after positive value milestones).
 * 2. Never shows more than ONE auto-suggestion per app session.
 * 3. Enforces a strict 14-day global cooldown across ALL prompt types.
 * 4. Enforces generous per-type cooldowns (45d Rate, 60d Share, 14d Update) and lifetime caps (max 2).
 * 5. Never interrupts onboarding or active editing/capture screens.
 * 6. Permanently respects "Don't ask again" and completion states.
 */
object SmartPromptEngine {
    const val GLOBAL_COOLDOWN_DAYS = 14L

    const val RATE_MIN_INSTALL_DAYS = 5L
    const val RATE_MIN_LAUNCHES = 4
    const val RATE_MIN_POSITIVE_ACTIONS = 4
    const val RATE_DISMISS_COOLDOWN_DAYS = 45L
    const val RATE_MAX_LIFETIME_PROMPTS = 2

    const val SHARE_MIN_INSTALL_DAYS = 10L
    const val SHARE_MIN_LAUNCHES = 6
    const val SHARE_MIN_POSITIVE_ACTIONS = 7
    const val SHARE_DISMISS_COOLDOWN_DAYS = 60L
    const val SHARE_MAX_LIFETIME_PROMPTS = 2

    const val UPDATE_MIN_LAUNCHES = 2
    const val UPDATE_DISMISS_COOLDOWN_DAYS = 14L
    const val UPDATE_MAX_PROMPTS_PER_VERSION = 2

    fun evaluateSuggestion(
        state: PromptTrackingState,
        trigger: PromptTriggerContext,
        currentVersionCode: Int,
        onboardingCompleted: Boolean,
        isUserBusy: Boolean,
        sessionPromptAlreadyShown: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): AutoSuggestionPrompt? {
        if (!onboardingCompleted || isUserBusy || sessionPromptAlreadyShown) {
            return null
        }

        // Enforce strict global cooldown between any two auto-suggestions
        if (state.lastAnyPromptMillis > 0L) {
            val daysSinceAny = TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastAnyPromptMillis).coerceAtLeast(0L))
            if (daysSinceAny < GLOBAL_COOLDOWN_DAYS) {
                return null
            }
        }

        // 1. Update App (only when a genuinely newer version is available)
        if (isUpdateEligible(state, currentVersionCode, nowMillis)) {
            return AutoSuggestionPrompt.UpdateApp(
                targetVersionCode = state.latestAvailableVersionCode,
                targetVersionName = state.latestAvailableVersionName.ifBlank { "v${state.latestAvailableVersionCode}" },
            )
        }

        // Strictly forbid Rate & Share prompts on APP_START
        if (trigger != PromptTriggerContext.POST_POSITIVE_ACTION) {
            return null
        }

        val daysSinceInstall = if (state.firstInstallMillis > 0L) {
            TimeUnit.MILLISECONDS.toDays((nowMillis - state.firstInstallMillis).coerceAtLeast(0L))
        } else {
            0L
        }

        // 2. Rate App (after sustained usage + completed positive milestone)
        if (isRateEligible(state, daysSinceInstall, nowMillis)) {
            return AutoSuggestionPrompt.RateApp
        }

        // 3. Share App (for established, engaged users)
        if (isShareEligible(state, daysSinceInstall, nowMillis)) {
            return AutoSuggestionPrompt.ShareApp
        }

        return null
    }

    private fun isUpdateEligible(
        state: PromptTrackingState,
        currentVersionCode: Int,
        nowMillis: Long,
    ): Boolean {
        val target = state.latestAvailableVersionCode
        if (target <= currentVersionCode) return false
        if (state.totalLaunches < UPDATE_MIN_LAUNCHES) return false
        if (state.updateOptedOutVersionCode >= target) return false

        if (state.lastPromptedVersionCode == target) {
            if (state.updatePromptCountForVersion >= UPDATE_MAX_PROMPTS_PER_VERSION) return false
            if (state.lastUpdatePromptMillis > 0L) {
                val daysSince = TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastUpdatePromptMillis).coerceAtLeast(0L))
                if (daysSince < UPDATE_DISMISS_COOLDOWN_DAYS) return false
            }
        }
        return true
    }

    private fun isRateEligible(
        state: PromptTrackingState,
        daysSinceInstall: Long,
        nowMillis: Long,
    ): Boolean {
        if (state.rateCompleted || state.rateOptedOut) return false
        if (state.ratePromptCount >= RATE_MAX_LIFETIME_PROMPTS) return false
        if (daysSinceInstall < RATE_MIN_INSTALL_DAYS) return false
        if (state.totalLaunches < RATE_MIN_LAUNCHES) return false
        if (state.positiveActionCount < RATE_MIN_POSITIVE_ACTIONS) return false
        if (state.lastRatePromptMillis > 0L) {
            val daysSince = TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastRatePromptMillis).coerceAtLeast(0L))
            if (daysSince < RATE_DISMISS_COOLDOWN_DAYS) return false
        }
        return true
    }

    private fun isShareEligible(
        state: PromptTrackingState,
        daysSinceInstall: Long,
        nowMillis: Long,
    ): Boolean {
        if (state.shareCompleted || state.shareOptedOut) return false
        if (state.sharePromptCount >= SHARE_MAX_LIFETIME_PROMPTS) return false
        if (daysSinceInstall < SHARE_MIN_INSTALL_DAYS) return false
        if (state.totalLaunches < SHARE_MIN_LAUNCHES) return false
        if (state.positiveActionCount < SHARE_MIN_POSITIVE_ACTIONS) return false
        if (state.lastSharePromptMillis > 0L) {
            val daysSince = TimeUnit.MILLISECONDS.toDays((nowMillis - state.lastSharePromptMillis).coerceAtLeast(0L))
            if (daysSince < SHARE_DISMISS_COOLDOWN_DAYS) return false
        }
        return true
    }
}
