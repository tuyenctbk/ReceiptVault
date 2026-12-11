package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import com.example.R
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

private const val TAG = "BillingManager"

data class SupportTipProduct(
    val productId: String,
    val title: String,
    val formattedPrice: String,
    val productDetails: ProductDetails,
)

sealed interface PlayBillingUiState {
    data object Idle : PlayBillingUiState
    data object Connecting : PlayBillingUiState
    data class Ready(val products: List<SupportTipProduct>) : PlayBillingUiState
    data class Unavailable(val reason: String) : PlayBillingUiState
    data class PurchaseSuccess(val productId: String) : PlayBillingUiState
    data class Error(val message: String) : PlayBillingUiState
}

enum class BillingConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    CLOSED,
}

sealed interface PlayBillingEvent {
    data class PurchaseVerified(val method: String) : PlayBillingEvent
    data class StatusMessage(val message: String) : PlayBillingEvent
}

/**
 * Activity lifecycle-aware BillingManager.
 *
 * Ensures BillingClient is initialized directly with the active ComponentActivity context,
 * follows the host Activity's Lifecycle via DefaultLifecycleObserver (connecting on onStart,
 * refreshing purchases on onResume, and cleanly closing on onDestroy), and verifies an active
 * foreground Activity session on the UI thread before calling launchBillingFlow() to prevent
 * "Billing Activity requires an Activity session".
 */
class BillingManager(
    private val onPurchaseVerified: (method: String) -> Unit,
    private val onStatusFeedback: (String) -> Unit,
) : DefaultLifecycleObserver, PurchasesUpdatedListener {

    companion object {
        val SUPPORTER_PRODUCT_IDS = listOf(
            "receiptvault_tip_coffee_3",
            "receiptvault_tip_builder_5",
            "receiptvault_tip_champion_10",
        )

        fun isValidActivitySession(activity: Activity?): Boolean {
            if (activity == null || activity.isFinishing || activity.isDestroyed) return false
            if (activity is ComponentActivity) {
                return activity.lifecycle.currentState.isAtLeast(Lifecycle.State.INITIALIZED)
            }
            return true
        }

        fun isForegroundActivitySession(activity: Activity?): Boolean {
            if (activity == null || activity.isFinishing || activity.isDestroyed) return false
            if (activity is ComponentActivity) {
                return activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }
            return true
        }

        fun isResumedActivitySession(activity: Activity?): Boolean {
            if (activity == null || activity.isFinishing || activity.isDestroyed) return false
            if (activity is ComponentActivity) {
                return activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
            return true
        }
    }

    private var activityRef: WeakReference<ComponentActivity> = WeakReference(null)
    private var appContext: Context? = null
    private var billingClient: BillingClient? = null
    private var isConnected = false
    private var isConnecting = false

    private val _connectionState = MutableStateFlow(BillingConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BillingConnectionState> = _connectionState.asStateFlow()

    private val _uiState = MutableStateFlow<PlayBillingUiState>(PlayBillingUiState.Idle)
    val uiState: StateFlow<PlayBillingUiState> = _uiState.asStateFlow()

    private fun localized(@StringRes resId: Int, vararg args: Any): String {
        val ctx = activityRef.get() ?: appContext ?: return ""
        return try {
            if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Initializes Google Play BillingClient using the provided active ComponentActivity context
     * and registers lifecycle observers so connections strictly follow the host Activity session.
     */
    fun initialize(activity: ComponentActivity) {
        appContext = activity.applicationContext
        if (!isValidActivitySession(activity)) {
            _connectionState.value = BillingConnectionState.DISCONNECTED
            _uiState.value = PlayBillingUiState.Unavailable(
                localized(R.string.billing_session_required)
            )
            return
        }

        if (activityRef.get() === activity && billingClient != null) {
            if (!isConnected && !isConnecting && isForegroundActivitySession(activity)) {
                startConnection(activity)
            }
            return
        }

        detachCurrentActivity()
        activityRef = WeakReference(activity)
        activity.lifecycle.addObserver(this)
        _connectionState.value = BillingConnectionState.DISCONNECTED

        val pendingPurchasesParams = PendingPurchasesParams.newBuilder()
            .enableOneTimeProducts()
            .build()

        // Initialize BillingClient directly with the active ComponentActivity context
        billingClient = BillingClient.newBuilder(activity)
            .setListener(this)
            .enablePendingPurchases(pendingPurchasesParams)
            .build()

        // If already in foreground, start immediately; otherwise onStart() will trigger automatically
        if (isForegroundActivitySession(activity)) {
            startConnection(activity)
        }
    }

    fun attachToActivity(activity: ComponentActivity) {
        initialize(activity)
    }

    fun ensureActiveSession(activity: ComponentActivity?) {
        if (activity == null || !isValidActivitySession(activity)) {
            _connectionState.value = BillingConnectionState.DISCONNECTED
            _uiState.value = PlayBillingUiState.Unavailable(
                localized(R.string.billing_session_required)
            )
            return
        }
        initialize(activity)
    }

    fun reconnect(activity: ComponentActivity?) {
        ensureActiveSession(activity)
    }

    override fun onStart(owner: LifecycleOwner) {
        val active = activityRef.get() ?: return
        if (!isConnected && !isConnecting && isForegroundActivitySession(active) && billingClient != null) {
            startConnection(active)
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        val active = activityRef.get() ?: return
        if (isConnected) {
            syncExistingPurchases()
        } else if (!isConnecting && isForegroundActivitySession(active) && billingClient != null) {
            startConnection(active)
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        // Activity moved to background; keep client state clean and prevent stale connecting loops
        isConnecting = false
    }

    override fun onDestroy(owner: LifecycleOwner) {
        detachCurrentActivity()
    }

    fun detachActivity(activity: ComponentActivity) {
        if (activityRef.get() === activity) {
            detachCurrentActivity()
        }
    }

    private fun startConnection(activity: ComponentActivity) {
        val client = billingClient ?: return
        if (isConnecting || isConnected) return
        if (!isForegroundActivitySession(activity)) {
            _uiState.value = PlayBillingUiState.Unavailable(
                localized(R.string.billing_session_required)
            )
            return
        }

        isConnecting = true
        _connectionState.value = BillingConnectionState.CONNECTING
        _uiState.value = PlayBillingUiState.Connecting
        runCatching {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    isConnecting = false
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        isConnected = true
                        _connectionState.value = BillingConnectionState.CONNECTED
                        querySupporterProducts()
                        syncExistingPurchases()
                    } else {
                        isConnected = false
                        _connectionState.value = BillingConnectionState.DISCONNECTED
                        val detail = billingResult.debugMessage.ifBlank { billingResult.responseCode.toString() }
                        val fallbackReason = when (billingResult.responseCode) {
                            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE ->
                                localized(R.string.billing_unavailable_device)
                            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                            BillingClient.BillingResponseCode.NETWORK_ERROR ->
                                localized(R.string.billing_store_offline)
                            else ->
                                localized(R.string.billing_not_configured, detail)
                        }
                        _uiState.value = PlayBillingUiState.Unavailable(fallbackReason)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isConnecting = false
                    isConnected = false
                    _connectionState.value = BillingConnectionState.DISCONNECTED
                }
            })
        }.onFailure { err ->
            Log.w(TAG, "BillingClient connection failed safely", err)
            isConnecting = false
            isConnected = false
            _connectionState.value = BillingConnectionState.DISCONNECTED
            _uiState.value = PlayBillingUiState.Unavailable(
                localized(R.string.billing_unavailable_device)
            )
        }
    }

    private fun querySupporterProducts() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val productList = SUPPORTER_PRODUCT_IDS.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val mapped = queryProductDetailsResult.productDetailsList.mapNotNull { details ->
                    val price = details.oneTimePurchaseOfferDetails?.formattedPrice
                        ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    SupportTipProduct(
                        productId = details.productId,
                        title = details.name.ifBlank { details.title },
                        formattedPrice = price,
                        productDetails = details,
                    )
                }
                if (mapped.isEmpty()) {
                    _uiState.value = PlayBillingUiState.Unavailable(
                        localized(R.string.billing_products_unpublished)
                    )
                } else {
                    _uiState.value = PlayBillingUiState.Ready(mapped)
                }
            } else {
                val detail = billingResult.debugMessage.ifBlank {
                    localized(R.string.billing_offline_short)
                }
                _uiState.value = PlayBillingUiState.Unavailable(
                    localized(R.string.billing_load_tiers_failed, detail)
                )
            }
        }
    }

    fun syncExistingPurchases() {
        val client = billingClient ?: return
        if (!client.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.forEach(::handlePurchase)
            }
        }
    }

    fun launchTipPurchase(hostActivity: ComponentActivity?, product: SupportTipProduct) {
        val activeActivity = hostActivity ?: activityRef.get()
        if (activeActivity == null || !isForegroundActivitySession(activeActivity)) {
            onStatusFeedback(localized(R.string.billing_session_required))
            return
        }

        // Re-bind if BillingClient was attached to an older Activity instance
        if (activityRef.get() !== activeActivity || billingClient == null) {
            attachToActivity(activeActivity)
        }

        val client = billingClient
        if (client == null || !client.isReady) {
            onStatusFeedback(localized(R.string.billing_reconnecting))
            startConnection(activeActivity)
            return
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product.productDetails)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        // Launch strictly on the live Activity's UI thread while verifying a RESUMED Activity session
        activeActivity.runOnUiThread {
            if (!isResumedActivitySession(activeActivity)) {
                onStatusFeedback(localized(R.string.billing_keep_foreground))
                return@runOnUiThread
            }
            val result = runCatching {
                client.launchBillingFlow(activeActivity, flowParams)
            }.getOrElse { err ->
                Log.w(TAG, "launchBillingFlow failed safely", err)
                onStatusFeedback(localized(R.string.billing_session_required))
                return@runOnUiThread
            }
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                val detail = result.debugMessage.ifBlank { result.responseCode.toString() }
                onStatusFeedback(localized(R.string.billing_launch_failed, detail))
            }
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?,
    ) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach(::handlePurchase)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                onStatusFeedback(localized(R.string.billing_checkout_cancelled))
            }
            else -> {
                val msg = billingResult.debugMessage.ifBlank {
                    localized(R.string.billing_generic_error, billingResult.responseCode.toString())
                }
                _uiState.value = PlayBillingUiState.Error(msg)
                onStatusFeedback(msg)
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                onStatusFeedback(localized(R.string.billing_purchase_pending))
            }
            return
        }

        val client = billingClient ?: return
        @Suppress("DEPRECATION")
        val productId = purchase.products.firstOrNull().orEmpty()
        val playLabel = localized(R.string.brand_google_play)

        val consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        client.consumeAsync(consumeParams) { consumeResult, _ ->
            if (consumeResult.responseCode == BillingClient.BillingResponseCode.OK) {
                _uiState.value = PlayBillingUiState.PurchaseSuccess(productId)
                onPurchaseVerified(playLabel)
            } else if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                client.acknowledgePurchase(ackParams) { ackResult ->
                    if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        _uiState.value = PlayBillingUiState.PurchaseSuccess(productId)
                        onPurchaseVerified(playLabel)
                    }
                }
            }
        }
    }

    private fun detachCurrentActivity() {
        activityRef.get()?.lifecycle?.removeObserver(this)
        activityRef.clear()
        try {
            billingClient?.endConnection()
        } catch (_: Exception) {
            // Ignore disconnect exceptions during Activity teardown
        }
        billingClient = null
        isConnected = false
        isConnecting = false
        _connectionState.value = BillingConnectionState.CLOSED
    }

    fun release() {
        detachCurrentActivity()
    }
}

/**
 * Activity-scoped ViewModel hosting BillingManager across navigation transitions
 * and configuration changes while keeping BillingClient strictly tied to each live
 * ComponentActivity lifecycle.
 */
class SupportBillingViewModel : ViewModel() {
    private val _events = MutableSharedFlow<PlayBillingEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PlayBillingEvent> = _events.asSharedFlow()

    val billingManager = BillingManager(
        onPurchaseVerified = { method ->
            _events.tryEmit(PlayBillingEvent.PurchaseVerified(method))
        },
        onStatusFeedback = { message ->
            _events.tryEmit(PlayBillingEvent.StatusMessage(message))
        },
    )

    val billingState: StateFlow<PlayBillingUiState> = billingManager.uiState

    fun bindActivity(activity: ComponentActivity) {
        billingManager.attachToActivity(activity)
    }

    fun unbindActivity(activity: ComponentActivity) {
        billingManager.detachActivity(activity)
    }

    fun ensureActiveSession(activity: ComponentActivity?) {
        billingManager.ensureActiveSession(activity)
    }

    fun reconnect(activity: ComponentActivity?) {
        billingManager.reconnect(activity)
    }

    fun launchTipPurchase(activity: ComponentActivity?, product: SupportTipProduct) {
        billingManager.launchTipPurchase(activity, product)
    }

    override fun onCleared() {
        billingManager.release()
        super.onCleared()
    }
}
