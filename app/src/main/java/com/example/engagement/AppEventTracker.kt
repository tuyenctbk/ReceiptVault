package com.example.engagement

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AppEventTracker"
private const val MAX_RECENT_EVENTS = 60

private val Context.engagementDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "receipt_vault_engagement_log",
)

enum class AppEventType {
    APP_LAUNCH,
    ONBOARDING_COMPLETED,
    RECEIPT_SAVED,
    CLAIM_DRAFTED,
    CSV_EXPORTED,
    CALENDAR_EXPORTED,
    UPDATE_AVAILABLE_DETECTED,
    PROMPT_SHOWN,
    PROMPT_ACCEPTED,
    PROMPT_DISMISSED,
    PROMPT_NEVER_ASK,
}

data class LoggedAppEvent(
    val timestampMillis: Long,
    val type: AppEventType,
    val detail: String = "",
)

data class PromptTrackingState(
    val firstInstallMillis: Long = 0L,
    val totalLaunches: Int = 0,
    val positiveActionCount: Int = 0,
    val lastAnyPromptMillis: Long = 0L,
    val ratePromptCount: Int = 0,
    val lastRatePromptMillis: Long = 0L,
    val rateCompleted: Boolean = false,
    val rateOptedOut: Boolean = false,
    val sharePromptCount: Int = 0,
    val lastSharePromptMillis: Long = 0L,
    val shareCompleted: Boolean = false,
    val shareOptedOut: Boolean = false,
    val updatePromptCountForVersion: Int = 0,
    val lastUpdatePromptMillis: Long = 0L,
    val lastPromptedVersionCode: Int = 0,
    val updateOptedOutVersionCode: Int = 0,
    val latestAvailableVersionCode: Int = 0,
    val latestAvailableVersionName: String = "",
    val recentEventsCount: Int = 0,
)

/**
 * Privacy-first on-device event logger and engagement state store.
 * Keeps a compact rolling ring buffer of milestone events + prompt cooldown metadata
 * in DataStore without transmitting personal data to third-party analytics servers.
 */
class AppEventTracker(private val context: Context) {
    private object Keys {
        val FIRST_INSTALL_MS = longPreferencesKey("eng_first_install_ms")
        val TOTAL_LAUNCHES = intPreferencesKey("eng_total_launches")
        val POSITIVE_ACTIONS = intPreferencesKey("eng_positive_actions")
        val LAST_ANY_PROMPT_MS = longPreferencesKey("eng_last_any_prompt_ms")

        val RATE_COUNT = intPreferencesKey("eng_rate_count")
        val LAST_RATE_MS = longPreferencesKey("eng_last_rate_ms")
        val RATE_COMPLETED = booleanPreferencesKey("eng_rate_completed")
        val RATE_OPTED_OUT = booleanPreferencesKey("eng_rate_opted_out")

        val SHARE_COUNT = intPreferencesKey("eng_share_count")
        val LAST_SHARE_MS = longPreferencesKey("eng_last_share_ms")
        val SHARE_COMPLETED = booleanPreferencesKey("eng_share_completed")
        val SHARE_OPTED_OUT = booleanPreferencesKey("eng_share_opted_out")

        val UPDATE_COUNT_FOR_VER = intPreferencesKey("eng_update_count_ver")
        val LAST_UPDATE_MS = longPreferencesKey("eng_last_update_ms")
        val LAST_PROMPTED_VER = intPreferencesKey("eng_last_prompted_ver")
        val UPDATE_OPTED_OUT_VER = intPreferencesKey("eng_update_opted_out_ver")
        val LATEST_AVAIL_VER = intPreferencesKey("eng_latest_avail_ver")
        val LATEST_AVAIL_VER_NAME = stringPreferencesKey("eng_latest_avail_ver_name")

        val RECENT_EVENTS_JSON = stringPreferencesKey("eng_recent_events_json")
    }

    val trackingStateFlow: Flow<PromptTrackingState> = context.engagementDataStore.data.map { prefs ->
        val rawEvents = prefs[Keys.RECENT_EVENTS_JSON].orEmpty()
        val eventCount = runCatching {
            if (rawEvents.isBlank()) 0 else JSONArray(rawEvents).length()
        }.getOrDefault(0)

        PromptTrackingState(
            firstInstallMillis = prefs[Keys.FIRST_INSTALL_MS] ?: 0L,
            totalLaunches = prefs[Keys.TOTAL_LAUNCHES] ?: 0,
            positiveActionCount = prefs[Keys.POSITIVE_ACTIONS] ?: 0,
            lastAnyPromptMillis = prefs[Keys.LAST_ANY_PROMPT_MS] ?: 0L,
            ratePromptCount = prefs[Keys.RATE_COUNT] ?: 0,
            lastRatePromptMillis = prefs[Keys.LAST_RATE_MS] ?: 0L,
            rateCompleted = prefs[Keys.RATE_COMPLETED] ?: false,
            rateOptedOut = prefs[Keys.RATE_OPTED_OUT] ?: false,
            sharePromptCount = prefs[Keys.SHARE_COUNT] ?: 0,
            lastSharePromptMillis = prefs[Keys.LAST_SHARE_MS] ?: 0L,
            shareCompleted = prefs[Keys.SHARE_COMPLETED] ?: false,
            shareOptedOut = prefs[Keys.SHARE_OPTED_OUT] ?: false,
            updatePromptCountForVersion = prefs[Keys.UPDATE_COUNT_FOR_VER] ?: 0,
            lastUpdatePromptMillis = prefs[Keys.LAST_UPDATE_MS] ?: 0L,
            lastPromptedVersionCode = prefs[Keys.LAST_PROMPTED_VER] ?: 0,
            updateOptedOutVersionCode = prefs[Keys.UPDATE_OPTED_OUT_VER] ?: 0,
            latestAvailableVersionCode = prefs[Keys.LATEST_AVAIL_VER] ?: 0,
            latestAvailableVersionName = prefs[Keys.LATEST_AVAIL_VER_NAME] ?: "",
            recentEventsCount = eventCount,
        )
    }

    suspend fun getSnapshot(): PromptTrackingState = trackingStateFlow.first()

    suspend fun logEvent(
        type: AppEventType,
        detail: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): PromptTrackingState {
        Log.i(TAG, "event=${type.name}${if (detail.isNotBlank()) " detail=$detail" else ""}")
        context.engagementDataStore.edit { prefs ->
            if ((prefs[Keys.FIRST_INSTALL_MS] ?: 0L) == 0L) {
                prefs[Keys.FIRST_INSTALL_MS] = nowMillis
            }
            when (type) {
                AppEventType.APP_LAUNCH -> {
                    prefs[Keys.TOTAL_LAUNCHES] = (prefs[Keys.TOTAL_LAUNCHES] ?: 0) + 1
                }
                AppEventType.RECEIPT_SAVED,
                AppEventType.CLAIM_DRAFTED,
                AppEventType.CSV_EXPORTED,
                AppEventType.CALENDAR_EXPORTED -> {
                    prefs[Keys.POSITIVE_ACTIONS] = (prefs[Keys.POSITIVE_ACTIONS] ?: 0) + 1
                }
                else -> Unit
            }
            prefs[Keys.RECENT_EVENTS_JSON] = appendBoundedEvent(
                existingJson = prefs[Keys.RECENT_EVENTS_JSON].orEmpty(),
                event = LoggedAppEvent(nowMillis, type, detail),
            )
        }
        return getSnapshot()
    }

    suspend fun recordAvailableUpdate(
        versionCode: Int,
        versionName: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        context.engagementDataStore.edit { prefs ->
            val prevVersion = prefs[Keys.LATEST_AVAIL_VER] ?: 0
            prefs[Keys.LATEST_AVAIL_VER] = versionCode
            prefs[Keys.LATEST_AVAIL_VER_NAME] = versionName
            if (versionCode != prevVersion) {
                prefs[Keys.UPDATE_COUNT_FOR_VER] = 0
                prefs[Keys.RECENT_EVENTS_JSON] = appendBoundedEvent(
                    existingJson = prefs[Keys.RECENT_EVENTS_JSON].orEmpty(),
                    event = LoggedAppEvent(nowMillis, AppEventType.UPDATE_AVAILABLE_DETECTED, "$versionName($versionCode)"),
                )
            }
        }
    }

    suspend fun recordPromptShown(
        prompt: AutoSuggestionPrompt,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        Log.i(TAG, "event=PROMPT_SHOWN type=${prompt.typeName}")
        context.engagementDataStore.edit { prefs ->
            prefs[Keys.LAST_ANY_PROMPT_MS] = nowMillis
            when (prompt) {
                is AutoSuggestionPrompt.RateApp -> {
                    prefs[Keys.RATE_COUNT] = (prefs[Keys.RATE_COUNT] ?: 0) + 1
                    prefs[Keys.LAST_RATE_MS] = nowMillis
                }
                is AutoSuggestionPrompt.ShareApp -> {
                    prefs[Keys.SHARE_COUNT] = (prefs[Keys.SHARE_COUNT] ?: 0) + 1
                    prefs[Keys.LAST_SHARE_MS] = nowMillis
                }
                is AutoSuggestionPrompt.UpdateApp -> {
                    val prevPromptedVer = prefs[Keys.LAST_PROMPTED_VER] ?: 0
                    val nextCount = if (prevPromptedVer == prompt.targetVersionCode) {
                        (prefs[Keys.UPDATE_COUNT_FOR_VER] ?: 0) + 1
                    } else {
                        1
                    }
                    prefs[Keys.LAST_PROMPTED_VER] = prompt.targetVersionCode
                    prefs[Keys.UPDATE_COUNT_FOR_VER] = nextCount
                    prefs[Keys.LAST_UPDATE_MS] = nowMillis
                }
            }
            prefs[Keys.RECENT_EVENTS_JSON] = appendBoundedEvent(
                existingJson = prefs[Keys.RECENT_EVENTS_JSON].orEmpty(),
                event = LoggedAppEvent(nowMillis, AppEventType.PROMPT_SHOWN, prompt.typeName),
            )
        }
    }

    suspend fun recordPromptOutcome(
        prompt: AutoSuggestionPrompt,
        outcome: PromptUserOutcome,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val eventType = when (outcome) {
            PromptUserOutcome.ACCEPTED -> AppEventType.PROMPT_ACCEPTED
            PromptUserOutcome.DISMISSED_LATER -> AppEventType.PROMPT_DISMISSED
            PromptUserOutcome.NEVER_ASK_AGAIN -> AppEventType.PROMPT_NEVER_ASK
        }
        Log.i(TAG, "event=${eventType.name} type=${prompt.typeName}")
        context.engagementDataStore.edit { prefs ->
            prefs[Keys.LAST_ANY_PROMPT_MS] = nowMillis
            when (prompt) {
                is AutoSuggestionPrompt.RateApp -> {
                    prefs[Keys.LAST_RATE_MS] = nowMillis
                    when (outcome) {
                        PromptUserOutcome.ACCEPTED -> prefs[Keys.RATE_COMPLETED] = true
                        PromptUserOutcome.NEVER_ASK_AGAIN -> prefs[Keys.RATE_OPTED_OUT] = true
                        PromptUserOutcome.DISMISSED_LATER -> Unit
                    }
                }
                is AutoSuggestionPrompt.ShareApp -> {
                    prefs[Keys.LAST_SHARE_MS] = nowMillis
                    when (outcome) {
                        PromptUserOutcome.ACCEPTED -> prefs[Keys.SHARE_COMPLETED] = true
                        PromptUserOutcome.NEVER_ASK_AGAIN -> prefs[Keys.SHARE_OPTED_OUT] = true
                        PromptUserOutcome.DISMISSED_LATER -> Unit
                    }
                }
                is AutoSuggestionPrompt.UpdateApp -> {
                    prefs[Keys.LAST_UPDATE_MS] = nowMillis
                    if (outcome == PromptUserOutcome.NEVER_ASK_AGAIN) {
                        prefs[Keys.UPDATE_OPTED_OUT_VER] = prompt.targetVersionCode
                    }
                }
            }
            prefs[Keys.RECENT_EVENTS_JSON] = appendBoundedEvent(
                existingJson = prefs[Keys.RECENT_EVENTS_JSON].orEmpty(),
                event = LoggedAppEvent(nowMillis, eventType, prompt.typeName),
            )
        }
    }

    private fun appendBoundedEvent(existingJson: String, event: LoggedAppEvent): String {
        val arr = runCatching {
            if (existingJson.isBlank()) JSONArray() else JSONArray(existingJson)
        }.getOrElse { JSONArray() }

        arr.put(
            JSONObject().apply {
                put("t", event.timestampMillis)
                put("e", event.type.name)
                if (event.detail.isNotBlank()) put("d", event.detail.take(64))
            }
        )

        if (arr.length() <= MAX_RECENT_EVENTS) return arr.toString()
        val trimmed = JSONArray()
        val start = arr.length() - MAX_RECENT_EVENTS
        for (i in start until arr.length()) {
            trimmed.put(arr.get(i))
        }
        return trimmed.toString()
    }
}
