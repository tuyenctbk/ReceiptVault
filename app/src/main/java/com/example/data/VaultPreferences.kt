package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "receipt_vault_prefs")

data class VaultSettingsState(
    val ecoModeOnDeviceFirst: Boolean = true,
    val simulateQuotaExceeded: Boolean = false,
    val alertLeadDays: Int = 3,
    val defaultCurrency: String = "USD",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
)

data class DonationEngagementState(
    val firstInstallMillis: Long = 0L,
    val appLaunchCount: Int = 0,
    val successfulOperationsCount: Int = 0,
    val lastBannerDismissedMillis: Long = 0L,
    val lastAutoPromptMillis: Long = 0L,
    val lastMilestoneShown: Int = 0,
    val supporterUnlocked: Boolean = false,
    val supporterMethod: String = "",
)

class VaultPreferences(private val context: Context) {
    private object Keys {
        val ECO_MODE = booleanPreferencesKey("eco_mode_on_device_first")
        val SIMULATE_QUOTA = booleanPreferencesKey("simulate_quota_exceeded")
        val ALERT_LEAD_DAYS = intPreferencesKey("alert_lead_days")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val FIRST_INSTALL_MS = longPreferencesKey("first_install_millis")
        val LAUNCH_COUNT = intPreferencesKey("app_launch_count")
        val SUCCESS_OPS = intPreferencesKey("successful_ops_count")
        val LAST_BANNER_DISMISSED_MS = longPreferencesKey("last_banner_dismissed_ms")
        val LAST_AUTO_PROMPT_MS = longPreferencesKey("last_auto_prompt_ms")
        val LAST_MILESTONE_SHOWN = intPreferencesKey("last_milestone_shown")
        val SUPPORTER_UNLOCKED = booleanPreferencesKey("supporter_unlocked")
        val SUPPORTER_METHOD = stringPreferencesKey("supporter_method")
    }

    val settingsFlow: Flow<VaultSettingsState> = context.vaultDataStore.data.map { prefs ->
        VaultSettingsState(
            ecoModeOnDeviceFirst = prefs[Keys.ECO_MODE] ?: true,
            simulateQuotaExceeded = prefs[Keys.SIMULATE_QUOTA] ?: false,
            alertLeadDays = prefs[Keys.ALERT_LEAD_DAYS] ?: 3,
            defaultCurrency = prefs[Keys.DEFAULT_CURRENCY] ?: "USD",
            themeMode = AppThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
                ?: AppThemeMode.SYSTEM,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    val donationStateFlow: Flow<DonationEngagementState> = context.vaultDataStore.data.map { prefs ->
        DonationEngagementState(
            firstInstallMillis = prefs[Keys.FIRST_INSTALL_MS] ?: 0L,
            appLaunchCount = prefs[Keys.LAUNCH_COUNT] ?: 0,
            successfulOperationsCount = prefs[Keys.SUCCESS_OPS] ?: 0,
            lastBannerDismissedMillis = prefs[Keys.LAST_BANNER_DISMISSED_MS] ?: 0L,
            lastAutoPromptMillis = prefs[Keys.LAST_AUTO_PROMPT_MS] ?: 0L,
            lastMilestoneShown = prefs[Keys.LAST_MILESTONE_SHOWN] ?: 0,
            supporterUnlocked = prefs[Keys.SUPPORTER_UNLOCKED] ?: false,
            supporterMethod = prefs[Keys.SUPPORTER_METHOD] ?: "",
        )
    }

    suspend fun getSettingsSnapshot(): VaultSettingsState = settingsFlow.first()

    suspend fun getDonationSnapshot(): DonationEngagementState = donationStateFlow.first()

    suspend fun recordAppLaunch(nowMillis: Long = System.currentTimeMillis()) {
        context.vaultDataStore.edit { prefs ->
            if ((prefs[Keys.FIRST_INSTALL_MS] ?: 0L) == 0L) {
                prefs[Keys.FIRST_INSTALL_MS] = nowMillis
            }
            prefs[Keys.LAUNCH_COUNT] = (prefs[Keys.LAUNCH_COUNT] ?: 0) + 1
        }
    }

    suspend fun incrementSuccessfulOperations(): DonationEngagementState {
        context.vaultDataStore.edit { prefs ->
            if ((prefs[Keys.FIRST_INSTALL_MS] ?: 0L) == 0L) {
                prefs[Keys.FIRST_INSTALL_MS] = System.currentTimeMillis()
            }
            prefs[Keys.SUCCESS_OPS] = (prefs[Keys.SUCCESS_OPS] ?: 0) + 1
        }
        return getDonationSnapshot()
    }

    suspend fun dismissHomeBanner(nowMillis: Long = System.currentTimeMillis()) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.LAST_BANNER_DISMISSED_MS] = nowMillis
        }
    }

    suspend fun markAutoPromptShown(milestone: Int, nowMillis: Long = System.currentTimeMillis()) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_PROMPT_MS] = nowMillis
            if (milestone > (prefs[Keys.LAST_MILESTONE_SHOWN] ?: 0)) {
                prefs[Keys.LAST_MILESTONE_SHOWN] = milestone
            }
        }
    }

    suspend fun unlockSupporter(method: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.SUPPORTER_UNLOCKED] = true
            prefs[Keys.SUPPORTER_METHOD] = method
        }
    }

    suspend fun setEcoMode(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.ECO_MODE] = enabled }
    }

    suspend fun setSimulateQuotaExceeded(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.SIMULATE_QUOTA] = enabled }
    }

    suspend fun setAlertLeadDays(days: Int) {
        context.vaultDataStore.edit { it[Keys.ALERT_LEAD_DAYS] = days.coerceIn(1, 14) }
    }

    suspend fun setDefaultCurrency(currency: String) {
        context.vaultDataStore.edit { it[Keys.DEFAULT_CURRENCY] = currency }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.vaultDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.vaultDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
