package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.DonationEngagementManager
import com.example.data.DonationEngagementState
import com.example.data.ExtractionStatus
import com.example.data.PostOpDonationTrigger
import com.example.data.ReceiptCategory
import com.example.data.ReceiptEntity
import com.example.data.ReceiptRepository
import com.example.data.ScanIngestionSummary
import com.example.data.StorePolicyKnowledgeBase
import com.example.data.VaultSettingsState
import com.example.engagement.AppEventTracker
import com.example.engagement.AppEventType
import com.example.engagement.AutoSuggestionPrompt
import com.example.engagement.PromptTriggerContext
import com.example.engagement.PromptUserOutcome
import com.example.engagement.SmartPromptEngine
import com.example.ui.theme.AppThemeMode
import com.example.util.VaultDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultFilter(@StringRes val labelRes: Int) {
    ACTIVE(R.string.filter_active),
    RETURN_SOON(R.string.filter_return_soon),
    WARRANTIES(R.string.filter_warranties),
    QUEUED(R.string.filter_queued),
    ARCHIVED(R.string.filter_archived),
}

data class VaultDashboardUiState(
    val receipts: List<ReceiptEntity> = emptyList(),
    val filteredReceipts: List<ReceiptEntity> = emptyList(),
    val selectedFilter: VaultFilter = VaultFilter.ACTIVE,
    val searchQuery: String = "",
    val activeCount: Int = 0,
    val urgentReturnCount: Int = 0,
    val queuedAiCount: Int = 0,
    val returnSoonCount: Int = 0,
    val warrantiesCount: Int = 0,
    val archivedCount: Int = 0,
    val totalProtectedAmount: Double = 0.0,
    val primaryCurrency: String = "USD",
    val otherCurrencyCount: Int = 0,
    val todayEpochDay: Long = VaultDate.todayEpochDay(),
    val showHomeDonationBanner: Boolean = false,
    val supporterUnlocked: Boolean = false,
)

sealed interface CaptureUiState {
    data object Idle : CaptureUiState
    data class Processing(val stepMessage: String) : CaptureUiState
    data class ReviewReady(
        val receipt: ReceiptEntity,
        val statusBanner: String,
        val queuedDueToQuota: Boolean,
    ) : CaptureUiState
    data class SavedSuccess(
        val receipt: ReceiptEntity,
        val postOpTrigger: PostOpDonationTrigger,
    ) : CaptureUiState
    data class Error(val message: String) : CaptureUiState
}

sealed interface ClaimDraftUiState {
    data object Idle : ClaimDraftUiState
    data object Loading : ClaimDraftUiState
    data class Ready(val draftText: String) : ClaimDraftUiState
    data class Error(val message: String) : ClaimDraftUiState
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = ReceiptRepository(appContext)
    private val eventTracker = AppEventTracker(appContext)

    private val _selectedFilter = MutableStateFlow(VaultFilter.ACTIVE)
    private val _searchQuery = MutableStateFlow("")
    private val _todayEpochDay = MutableStateFlow(VaultDate.todayEpochDay())
    private var activeIngestionJob: Job? = null

    private val _captureState = MutableStateFlow<CaptureUiState>(CaptureUiState.Idle)
    val captureState: StateFlow<CaptureUiState> = _captureState.asStateFlow()

    private val _claimState = MutableStateFlow<ClaimDraftUiState>(ClaimDraftUiState.Idle)
    val claimState: StateFlow<ClaimDraftUiState> = _claimState.asStateFlow()

    private val _activeSuggestion = MutableStateFlow<AutoSuggestionPrompt?>(null)
    val activeSuggestion: StateFlow<AutoSuggestionPrompt?> = _activeSuggestion.asStateFlow()

    private var sessionPromptShown = false

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val settingsState: StateFlow<VaultSettingsState> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultSettingsState())

    val onboardingCompleted: StateFlow<Boolean?> = repository.settingsFlow
        .map { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val donationState: StateFlow<DonationEngagementState> = repository.donationStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DonationEngagementState())

    val dashboardState: StateFlow<VaultDashboardUiState> = combine(
        combine(
            repository.allReceipts,
            _selectedFilter,
            _searchQuery,
        ) { receipts, filter, query -> Triple(receipts, filter, query) },
        combine(
            donationState,
            settingsState,
            _todayEpochDay,
        ) { donation, settings, today -> Triple(donation, settings, today) },
    ) { (receipts, filter, query), (donation, settings, today) ->
        val leadDays = settings.alertLeadDays.toLong()
        val active = receipts.filter { !it.archived }
        val urgentCount = active.count { r ->
            r.returnDeadlineEpochDay != null && (r.returnDeadlineEpochDay - today) in 0..leadDays
        }
        val queuedCount = active.count {
            it.parsedExtractionStatus == ExtractionStatus.QUEUED_FOR_AI
        }
        val returnSoonList = active.filter {
            it.returnDeadlineEpochDay != null && it.returnDeadlineEpochDay >= today
        }.sortedBy { it.returnDeadlineEpochDay }
        val warrantiesList = active.filter {
            it.warrantyEndEpochDay != null && it.warrantyEndEpochDay >= today
        }.sortedBy { it.warrantyEndEpochDay }
        val archivedList = receipts.filter { it.archived }

        val currencyGroups = active.groupBy { it.currency.uppercase() }
        val primaryCurrency = when {
            active.isEmpty() -> settings.defaultCurrency
            currencyGroups.containsKey(settings.defaultCurrency.uppercase()) -> settings.defaultCurrency.uppercase()
            else -> currencyGroups.maxByOrNull { it.value.size }?.key ?: settings.defaultCurrency
        }
        val totalProtected = currencyGroups[primaryCurrency]?.sumOf { it.totalAmount } ?: 0.0
        val otherCurrencies = (currencyGroups.keys - primaryCurrency).size

        val byFilter = when (filter) {
            VaultFilter.ACTIVE -> active
            VaultFilter.RETURN_SOON -> returnSoonList
            VaultFilter.WARRANTIES -> warrantiesList
            VaultFilter.QUEUED -> active.filter {
                it.parsedExtractionStatus == ExtractionStatus.QUEUED_FOR_AI
            }
            VaultFilter.ARCHIVED -> archivedList
        }

        val normalizedQuery = query.trim().lowercase()
        val filtered = if (normalizedQuery.isEmpty()) {
            byFilter
        } else {
            byFilter.filter { r ->
                val localizedCategory = appContext.getString(r.parsedCategory.labelRes).lowercase()
                r.storeName.lowercase().contains(normalizedQuery) ||
                    r.itemTitle.lowercase().contains(normalizedQuery) ||
                    localizedCategory.contains(normalizedQuery) ||
                    r.parsedCategory.displayName.lowercase().contains(normalizedQuery) ||
                    r.serialNumber.lowercase().contains(normalizedQuery) ||
                    r.notes.lowercase().contains(normalizedQuery)
            }
        }

        VaultDashboardUiState(
            receipts = receipts,
            filteredReceipts = filtered,
            selectedFilter = filter,
            searchQuery = query,
            activeCount = active.size,
            urgentReturnCount = urgentCount,
            queuedAiCount = queuedCount,
            returnSoonCount = returnSoonList.size,
            warrantiesCount = warrantiesList.size,
            archivedCount = archivedList.size,
            totalProtectedAmount = totalProtected,
            primaryCurrency = primaryCurrency,
            otherCurrencyCount = otherCurrencies,
            todayEpochDay = today,
            showHomeDonationBanner = DonationEngagementManager.shouldShowHomeBanner(donation),
            supporterUnlocked = donation.supporterUnlocked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultDashboardUiState())

    init {
        viewModelScope.launch {
            repository.recordAppLaunch()
            val tracking = eventTracker.logEvent(AppEventType.APP_LAUNCH)
            val isOnboarded = repository.getSettingsSnapshot().onboardingCompleted
            // On cold launch, SmartPromptEngine strictly forbids Rate/Share and only surfaces
            // Update if a genuine newer version was previously detected and cooldowns have passed.
            val candidate = SmartPromptEngine.evaluateSuggestion(
                state = tracking,
                trigger = PromptTriggerContext.APP_START,
                currentVersionCode = BuildConfig.VERSION_CODE,
                onboardingCompleted = isOnboarded,
                isUserBusy = false,
                sessionPromptAlreadyShown = sessionPromptShown,
            )
            if (candidate != null) {
                presentSuggestion(candidate)
            }
        }
    }

    private suspend fun presentSuggestion(prompt: AutoSuggestionPrompt) {
        if (sessionPromptShown || _activeSuggestion.value != null) return
        sessionPromptShown = true
        eventTracker.recordPromptShown(prompt)
        _activeSuggestion.value = prompt
    }

    private suspend fun maybeTriggerPostValueSuggestion() {
        val isBusy = _captureState.value is CaptureUiState.ReviewReady ||
            _captureState.value is CaptureUiState.Processing
        val tracking = eventTracker.getSnapshot()
        val candidate = SmartPromptEngine.evaluateSuggestion(
            state = tracking,
            trigger = PromptTriggerContext.POST_POSITIVE_ACTION,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onboardingCompleted = onboardingCompleted.value == true,
            isUserBusy = isBusy,
            sessionPromptAlreadyShown = sessionPromptShown,
        )
        if (candidate != null) {
            presentSuggestion(candidate)
        }
    }

    fun onSuggestionOutcome(outcome: PromptUserOutcome) {
        val current = _activeSuggestion.value ?: return
        _activeSuggestion.value = null
        viewModelScope.launch {
            eventTracker.recordPromptOutcome(current, outcome)
        }
    }

    fun recordAvailableUpdate(versionCode: Int, versionName: String) {
        if (versionCode <= BuildConfig.VERSION_CODE) return
        viewModelScope.launch {
            eventTracker.recordAvailableUpdate(versionCode, versionName)
        }
    }

    fun logCalendarExported() {
        viewModelScope.launch {
            eventTracker.logEvent(AppEventType.CALENDAR_EXPORTED)
            maybeTriggerPostValueSuggestion()
        }
    }

    fun refreshClock() {
        val current = VaultDate.todayEpochDay()
        if (_todayEpochDay.value != current) {
            _todayEpochDay.value = current
        }
    }

    fun observeReceipt(id: String) = repository.observeReceipt(id)

    fun setFilter(filter: VaultFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun ingestImageUri(uri: Uri, forceCloudAi: Boolean = false) {
        activeIngestionJob?.cancel()
        activeIngestionJob = viewModelScope.launch {
            _captureState.value = CaptureUiState.Processing(appContext.getString(R.string.processing_ocr))
            try {
                val summary: ScanIngestionSummary = repository.ingestCapturedImage(uri, forceCloudAi)
                _captureState.value = CaptureUiState.ReviewReady(
                    receipt = summary.receipt,
                    statusBanner = summary.statusBanner,
                    queuedDueToQuota = summary.queuedDueToQuota,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _captureState.value = CaptureUiState.Error(
                    e.localizedMessage ?: appContext.getString(R.string.error_read_image)
                )
            }
        }
    }

    fun ingestSharedText(text: String) {
        activeIngestionJob?.cancel()
        activeIngestionJob = viewModelScope.launch {
            _captureState.value = CaptureUiState.Processing(appContext.getString(R.string.processing_text))
            try {
                val summary = repository.ingestSharedPlainText(text)
                _captureState.value = CaptureUiState.ReviewReady(
                    receipt = summary.receipt,
                    statusBanner = summary.statusBanner,
                    queuedDueToQuota = summary.queuedDueToQuota,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _captureState.value = CaptureUiState.Error(
                    e.localizedMessage ?: appContext.getString(R.string.error_parse_text)
                )
            }
        }
    }

    fun startBlankManualDraft() {
        val today = VaultDate.todayEpochDay()
        val settings = settingsState.value
        val draft = ReceiptEntity(
            storeName = "",
            itemTitle = "",
            category = ReceiptCategory.ELECTRONICS.name,
            totalAmount = 0.0,
            currency = settings.defaultCurrency,
            purchaseDateEpochDay = today,
            returnDeadlineEpochDay = VaultDate.plusDays(today, 15),
            returnDateVerified = false,
            warrantyEndEpochDay = VaultDate.plusMonths(today, 12),
            warrantyDateVerified = false,
            extractionStatus = ExtractionStatus.MANUAL.name,
            extractionEngineUsed = appContext.getString(R.string.capture_manual_title),
        )
        _captureState.value = CaptureUiState.ReviewReady(
            receipt = draft,
            statusBanner = appContext.getString(R.string.banner_manual),
            queuedDueToQuota = false,
        )
    }

    fun saveReviewedReceipt(receipt: ReceiptEntity) {
        viewModelScope.launch {
            val cleaned = receipt.copy(
                storeName = receipt.storeName.trim().ifBlank { appContext.getString(R.string.default_store_name) },
                itemTitle = receipt.itemTitle.trim().ifBlank { appContext.getString(R.string.default_item_title) },
            )
            val updatedDonation = repository.saveReceipt(cleaned, countAsSuccessOp = true)
            eventTracker.logEvent(AppEventType.RECEIPT_SAVED, cleaned.category)
            val trigger = DonationEngagementManager.evaluatePostOperationTrigger(updatedDonation)
            if (trigger is PostOpDonationTrigger.MilestoneSheet) {
                repository.markAutoPromptShown(trigger.milestoneCount)
            }
            _captureState.value = CaptureUiState.SavedSuccess(
                receipt = cleaned,
                postOpTrigger = trigger,
            )
            maybeTriggerPostValueSuggestion()
        }
    }

    fun resetCaptureState() {
        activeIngestionJob?.cancel()
        activeIngestionJob = null
        val current = _captureState.value
        _captureState.value = CaptureUiState.Idle
        if (current is CaptureUiState.ReviewReady) {
            viewModelScope.launch {
                repository.discardDraft(current.receipt)
            }
        }
    }

    fun discardDraftAndReset(draft: ReceiptEntity?) {
        activeIngestionJob?.cancel()
        activeIngestionJob = null
        _captureState.value = CaptureUiState.Idle
        if (draft != null) {
            viewModelScope.launch {
                repository.discardDraft(draft)
            }
        }
    }

    fun updateExistingReceipt(receipt: ReceiptEntity) {
        viewModelScope.launch {
            repository.saveReceipt(receipt, countAsSuccessOp = false)
            _snackbarEvents.tryEmit(appContext.getString(R.string.toast_updated))
        }
    }

    fun toggleArchived(receipt: ReceiptEntity) {
        viewModelScope.launch {
            val next = !receipt.archived
            repository.saveReceipt(receipt.copy(archived = next), countAsSuccessOp = false)
            _snackbarEvents.tryEmit(
                appContext.getString(if (next) R.string.toast_archived else R.string.toast_restored)
            )
        }
    }

    fun toggleAlertEnabled(receipt: ReceiptEntity) {
        viewModelScope.launch {
            val next = !receipt.alertThreeDaysEnabled
            repository.saveReceipt(receipt.copy(alertThreeDaysEnabled = next), countAsSuccessOp = false)
            _snackbarEvents.tryEmit(
                appContext.getString(if (next) R.string.toast_alerts_on else R.string.toast_alerts_off)
            )
        }
    }

    fun addExtraPhotoAttachment(receiptId: String, uri: Uri) {
        viewModelScope.launch {
            val updated = repository.addAttachmentPhoto(receiptId, uri)
            if (updated != null) {
                _snackbarEvents.tryEmit(appContext.getString(R.string.toast_photo_added))
            }
        }
    }

    fun deleteReceipt(id: String) {
        viewModelScope.launch {
            repository.deleteReceipt(id)
            _snackbarEvents.tryEmit(appContext.getString(R.string.toast_deleted))
        }
    }

    fun draftWarrantyClaim(receipt: ReceiptEntity, issue: String) {
        viewModelScope.launch {
            _claimState.value = ClaimDraftUiState.Loading
            val res = repository.draftWarrantyClaim(receipt, issue)
            _claimState.value = res.fold(
                onSuccess = {
                    eventTracker.logEvent(AppEventType.CLAIM_DRAFTED, receipt.category)
                    ClaimDraftUiState.Ready(it)
                },
                onFailure = {
                    ClaimDraftUiState.Error(it.localizedMessage ?: appContext.getString(R.string.toast_claim_failed))
                },
            )
        }
    }

    fun resetClaimState() {
        _claimState.value = ClaimDraftUiState.Idle
    }

    fun retryQueuedAiNow() {
        viewModelScope.launch {
            val count = repository.retryQueuedAiNow()
            if (count > 0) {
                _snackbarEvents.tryEmit(appContext.getString(R.string.toast_ai_scheduled, count))
            } else {
                _snackbarEvents.tryEmit(appContext.getString(R.string.toast_ai_empty))
            }
        }
    }

    fun exportCsv(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            try {
                val uri = repository.exportVaultCsvUri()
                repository.recordSuccessfulOperation()
                eventTracker.logEvent(AppEventType.CSV_EXPORTED)
                onReady(uri)
                maybeTriggerPostValueSuggestion()
            } catch (_: Exception) {
                _snackbarEvents.tryEmit(appContext.getString(R.string.toast_export_failed))
            }
        }
    }

    fun dismissHomeBanner() {
        viewModelScope.launch { repository.dismissHomeBanner() }
    }

    fun unlockSupporter(method: String) {
        viewModelScope.launch {
            repository.unlockSupporter(method)
            _snackbarEvents.tryEmit(appContext.getString(R.string.toast_supporter_unlocked))
        }
    }

    fun setEcoMode(enabled: Boolean) {
        viewModelScope.launch { repository.setEcoMode(enabled) }
    }

    fun setSimulateQuotaExceeded(enabled: Boolean) {
        viewModelScope.launch { repository.setSimulateQuotaExceeded(enabled) }
    }

    fun setAlertLeadDays(days: Int) {
        viewModelScope.launch { repository.setAlertLeadDays(days) }
    }

    fun setDefaultCurrency(currency: String) {
        viewModelScope.launch { repository.setDefaultCurrency(currency) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setOnboardingCompleted(true)
            eventTracker.logEvent(AppEventType.ONBOARDING_COMPLETED)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch { repository.setOnboardingCompleted(false) }
    }

    fun suggestPolicyFor(storeName: String, category: ReceiptCategory) =
        StorePolicyKnowledgeBase.lookupPolicy(storeName, category)
}
