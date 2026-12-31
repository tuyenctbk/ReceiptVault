package com.example

import com.example.review.InAppReviewAndShareManager

import androidx.activity.result.contract.ActivityResultContracts
import com.example.update.InAppUpdateController
import com.example.update.InAppUpdateHost

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.billing.PlayBillingEvent
import com.example.billing.SupportBillingViewModel
import com.example.engagement.AutoSuggestionPrompt
import com.example.engagement.PromptUserOutcome
import com.example.ui.VaultViewModel
import com.example.ui.components.SmartSuggestionDialog
import com.example.ui.components.openPlayStoreListing
import com.example.ui.components.shareAppListing
import com.example.ui.screens.CaptureAndReviewScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ReceiptDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SupportDevelopmentScreen
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.ReceiptVaultTheme
import com.example.ui.theme.VaultGold
import com.example.ui.theme.VaultMintGlow
import com.example.worker.ReceiptWorkScheduler
import com.example.worker.VaultNotificationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashEmblemBg = Color(0xFF08231C)

private object Routes {
    const val VAULT = "vault"
    const val CAPTURE = "capture"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{receiptId}"
    const val SUPPORT_DEVELOPMENT = "support_development"

    fun detail(id: String) = "detail/$id"
}

private data class NavDestinationItem(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

class MainActivity : ComponentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }

    private var incomingShareIntent by mutableStateOf<Intent?>(null)
    private val vaultViewModel: VaultViewModel by viewModels()
    private val supportBillingViewModel: SupportBillingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }
        inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
        // Hold native SplashScreen briefly until DataStore emits onboardingCompleted state
        splashScreen.setKeepOnScreenCondition {
            vaultViewModel.onboardingCompleted.value == null
        }

        // STEP 1: Configure Firebase App Check with launch intent before UI/AI calls
        configureAppCheck(this, intent)

        // STEP 2: Bind Activity-scoped BillingManager using the live ComponentActivity lifecycle
        supportBillingViewModel.bindActivity(this)

        VaultNotificationHelper.ensureChannels(this)
        ReceiptWorkScheduler.scheduleDailyDeadlineCheck(this)
        incomingShareIntent = intent

        enableEdgeToEdge()
        setContent {
            InAppUpdateHost(controller = inAppUpdateController) {

            val settings by vaultViewModel.settingsState.collectAsStateWithLifecycle()
            var showBrandSplash by rememberSaveable { mutableStateOf(true) }

            LaunchedEffect(showBrandSplash) {
                if (showBrandSplash) {
                    delay(900)
                    showBrandSplash = false
                }
            }

            ReceiptVaultTheme(
                themeMode = settings.themeMode,
                forceDarkSystemBars = showBrandSplash,
            ) {
                ReceiptVaultAppRoot(
                    viewModel = vaultViewModel,
                    supportBillingViewModel = supportBillingViewModel,
                    launchIntent = incomingShareIntent,
                    onConsumeIntent = { incomingShareIntent = null },
                    showBrandSplash = showBrandSplash,
                )
            }
        
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.resumeStalledUpdateIfNeeded()
        vaultViewModel.refreshClock()
    }

    override fun onDestroy() {
        supportBillingViewModel.unbindActivity(this)
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onDestroy()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingShareIntent = intent
    }

    override fun onStart() {
        super.onStart()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStart()
    }

    override fun onStop() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStop()
        super.onStop()
    }
}

@Composable
private fun ReceiptVaultAppRoot(
    viewModel: VaultViewModel,
    supportBillingViewModel: SupportBillingViewModel,
    launchIntent: Intent?,
    onConsumeIntent: () -> Unit,
    showBrandSplash: Boolean,
) {
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()

    // If launched via an incoming Share Sheet or notification deep link, skip onboarding smoothly
    val hasActionableIntent = remember(launchIntent) {
        launchIntent?.action == Intent.ACTION_SEND ||
            !launchIntent?.getStringExtra("open_receipt_id").isNullOrBlank()
    }
    LaunchedEffect(hasActionableIntent, onboardingCompleted) {
        if (hasActionableIntent && onboardingCompleted == false) {
            viewModel.completeOnboarding()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = onboardingCompleted ?: true,
            transitionSpec = {
                fadeIn(tween(340)) togetherWith fadeOut(tween(220))
            },
            label = "root_onboarding_transition",
            modifier = Modifier.fillMaxSize(),
        ) { completed ->
            if (!completed) {
                OnboardingScreen(
                    selectedCurrency = settingsState.defaultCurrency,
                    selectedLeadDays = settingsState.alertLeadDays,
                    onCurrencySelected = viewModel::setDefaultCurrency,
                    onLeadDaysSelected = viewModel::setAlertLeadDays,
                    onComplete = viewModel::completeOnboarding,
                )
            } else {
                ReceiptVaultMainScaffold(
                    viewModel = viewModel,
                    supportBillingViewModel = supportBillingViewModel,
                    launchIntent = launchIntent,
                    onConsumeIntent = onConsumeIntent,
                )
            }
        }

        AnimatedVisibility(
            visible = showBrandSplash,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(360)) + scaleOut(targetScale = 1.06f, animationSpec = tween(360)),
        ) {
            BrandedSplashOverlay()
        }
    }
}

@Composable
private fun ReceiptVaultMainScaffold(
    viewModel: VaultViewModel,
    supportBillingViewModel: SupportBillingViewModel,
    launchIntent: Intent?,
    onConsumeIntent: () -> Unit,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val donationState by viewModel.donationState.collectAsStateWithLifecycle()
    val captureState by viewModel.captureState.collectAsStateWithLifecycle()
    val claimState by viewModel.claimState.collectAsStateWithLifecycle()
    val activeSuggestion by viewModel.activeSuggestion.collectAsStateWithLifecycle()
    val billingState by supportBillingViewModel.billingState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        supportBillingViewModel.events.collect { event ->
            when (event) {
                is PlayBillingEvent.PurchaseVerified -> viewModel.unlockSupporter(event.method)
                is PlayBillingEvent.StatusMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    // Handle Android Share Sheet ingestion & Notification deep links
    LaunchedEffect(launchIntent) {
        val intent = launchIntent ?: return@LaunchedEffect
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val extraStreamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val streamUri = extraStreamUri
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (streamUri != null) {
                    navController.navigate(Routes.CAPTURE) {
                        popUpTo(Routes.VAULT) { saveState = true }
                        launchSingleTop = true
                    }
                    viewModel.ingestImageUri(streamUri)
                } else if (!sharedText.isNullOrBlank()) {
                    navController.navigate(Routes.CAPTURE) {
                        popUpTo(Routes.VAULT) { saveState = true }
                        launchSingleTop = true
                    }
                    viewModel.ingestSharedText(sharedText)
                }
                onConsumeIntent()
            }
            else -> {
                val receiptId = intent.getStringExtra("open_receipt_id")
                if (!receiptId.isNullOrBlank()) {
                    navController.navigate(Routes.detail(receiptId)) { launchSingleTop = true }
                    onConsumeIntent()
                }
            }
        }
    }

    val navItems = remember {
        listOf(
            NavDestinationItem(Routes.VAULT, R.string.nav_vault, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_vault"),
            NavDestinationItem(Routes.CAPTURE, R.string.nav_capture, Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner, "nav_capture"),
            NavDestinationItem(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isSubScreenRoute = currentRoute?.startsWith("detail/") == true ||
        currentRoute == Routes.SUPPORT_DEVELOPMENT

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = currentRoute == Routes.VAULT,
                    enter = scaleIn(
                        initialScale = 0.8f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ) + fadeIn(tween(200)),
                    exit = scaleOut(targetScale = 0.8f, animationSpec = tween(150)) + fadeOut(tween(150)),
                ) {
                    FloatingActionButton(
                        onClick = {
                            viewModel.resetCaptureState()
                            navController.navigate(Routes.CAPTURE) {
                                popUpTo(Routes.VAULT) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_scan_receipt"),
                    ) {
                        Icon(
                            Icons.Filled.DocumentScanner,
                            contentDescription = stringResource(R.string.action_scan_receipt),
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail && !isSubScreenRoute) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            navItems.forEach { item ->
                                val selected = currentRoute == item.route
                                val label = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(Routes.VAULT) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        val iconScale by animateFloatAsState(
                                            targetValue = if (selected) 1.08f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                            label = "nav_icon_scale_${item.route}",
                                        )
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label,
                                            modifier = Modifier.scale(iconScale),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(item.testTag),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && !isSubScreenRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(Routes.VAULT) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.VAULT,
                        enterTransition = { fadeIn(tween(220)) },
                        exitTransition = { fadeOut(tween(180)) },
                        popEnterTransition = { fadeIn(tween(220)) },
                        popExitTransition = { fadeOut(tween(180)) },
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                    ) {
                        composable(Routes.VAULT) {
                            VaultHomeScreen(
                                uiState = dashboardState,
                                onSelectFilter = viewModel::setFilter,
                                onSearchChange = viewModel::setSearchQuery,
                                onReceiptClick = { id ->
                                    navController.navigate(Routes.detail(id)) {
                                        launchSingleTop = true
                                    }
                                },
                                onScanClick = {
                                    viewModel.resetCaptureState()
                                    navController.navigate(Routes.CAPTURE) {
                                        popUpTo(Routes.VAULT) { saveState = true }
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSupportHub = {
                                    navController.navigate(Routes.SUPPORT_DEVELOPMENT) {
                                        launchSingleTop = true
                                    }
                                },
                                onDismissHomeBanner = viewModel::dismissHomeBanner,
                            )
                        }

                        composable(Routes.CAPTURE) {
                            CaptureAndReviewScreen(
                                captureState = captureState,
                                alertLeadDays = settingsState.alertLeadDays,
                                onImageSelected = { uri -> viewModel.ingestImageUri(uri) },
                                onPasteTextSubmit = { text -> viewModel.ingestSharedText(text) },
                                onStartManual = viewModel::startBlankManualDraft,
                                onSaveReviewed = viewModel::saveReviewedReceipt,
                                onDiscardDraft = viewModel::discardDraftAndReset,
                                onResetCapture = viewModel::resetCaptureState,
                                onOpenDetail = { id ->
                                    navController.navigate(Routes.detail(id)) {
                                        popUpTo(Routes.VAULT)
                                    }
                                },
                                onOpenSupportHub = {
                                    navController.navigate(Routes.SUPPORT_DEVELOPMENT) {
                                        launchSingleTop = true
                                    }
                                },
                                onCalendarExported = viewModel::logCalendarExported,
                                onToastMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                settings = settingsState,
                                donationState = donationState,
                                queuedAiCount = dashboardState.queuedAiCount,
                                onEcoModeChange = viewModel::setEcoMode,
                                onSimulateQuotaChange = viewModel::setSimulateQuotaExceeded,
                                onRetryQueuedAi = viewModel::retryQueuedAiNow,
                                onLeadDaysChange = viewModel::setAlertLeadDays,
                                onCurrencyChange = viewModel::setDefaultCurrency,
                                onThemeModeChange = viewModel::setThemeMode,
                                onExportCsv = viewModel::exportCsv,
                                onToastMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onOpenSupportScreen = {
                                    navController.navigate(Routes.SUPPORT_DEVELOPMENT) {
                                        launchSingleTop = true
                                    }
                                },
                                onReplayOnboarding = viewModel::replayOnboarding,
                                onShareApp = { context.shareAppListing() },
                                onRateApp = { context.openPlayStoreListing() },
                            )
                        }

                        composable(
                            route = Routes.SUPPORT_DEVELOPMENT,
                            enterTransition = { slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(240)) },
                            popExitTransition = { slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(200)) },
                        ) {
                            SupportDevelopmentScreen(
                                donationState = donationState,
                                activeReceiptCount = dashboardState.activeCount,
                                billingState = billingState,
                                onBack = { navController.popBackStack() },
                                onEnsureBillingSession = supportBillingViewModel::ensureActiveSession,
                                onLaunchPlayTip = supportBillingViewModel::launchTipPurchase,
                                onRetryBilling = supportBillingViewModel::reconnect,
                                onConfirmSupporter = viewModel::unlockSupporter,
                                onFeedbackMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                            )
                        }

                        composable(
                            route = Routes.DETAIL,
                            arguments = listOf(navArgument("receiptId") { type = NavType.StringType }),
                            enterTransition = { slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(240)) },
                            popExitTransition = { slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(200)) },
                        ) { entry ->
                            val id = entry.arguments?.getString("receiptId").orEmpty()
                            val receipt by viewModel.observeReceipt(id)
                                .collectAsStateWithLifecycle(initialValue = null)
                            ReceiptDetailScreen(
                                receipt = receipt,
                                alertLeadDays = settingsState.alertLeadDays,
                                claimState = claimState,
                                onBack = { navController.popBackStack() },
                                onUpdateReceipt = viewModel::updateExistingReceipt,
                                onToggleArchive = viewModel::toggleArchived,
                                onToggleAlert = viewModel::toggleAlertEnabled,
                                onAddExtraPhoto = viewModel::addExtraPhotoAttachment,
                                onDelete = viewModel::deleteReceipt,
                                onDraftClaim = viewModel::draftWarrantyClaim,
                                onResetClaim = viewModel::resetClaimState,
                                onCalendarExported = viewModel::logCalendarExported,
                                onToastMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Ultra-low-frequency Smart Auto-Suggestion Dialog (Update / Rate / Share)
        activeSuggestion?.let { prompt ->
            SmartSuggestionDialog(
                prompt = prompt,
                onAccept = {
                    viewModel.onSuggestionOutcome(PromptUserOutcome.ACCEPTED)
                    when (prompt) {
                        is AutoSuggestionPrompt.UpdateApp,
                        is AutoSuggestionPrompt.RateApp -> context.openPlayStoreListing()
                        is AutoSuggestionPrompt.ShareApp -> context.shareAppListing()
                    }
                },
                onDismissLater = {
                    viewModel.onSuggestionOutcome(PromptUserOutcome.DISMISSED_LATER)
                },
                onNeverAskAgain = {
                    viewModel.onSuggestionOutcome(PromptUserOutcome.NEVER_ASK_AGAIN)
                },
            )
        }
    }
}

@Composable
private fun BrandedSplashOverlay() {
    val emblemScale = remember { Animatable(0.76f) }
    val emblemAlpha = remember { Animatable(0f) }
    val ringsProgress = remember { Animatable(0.4f) }
    val arcSweepProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }

    LaunchedEffect(Unit) {
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        launch {
            emblemAlpha.animateTo(1f, animationSpec = tween(320))
        }
        launch {
            ringsProgress.animateTo(1f, animationSpec = tween(720, easing = FastOutSlowInEasing))
        }
        launch {
            arcSweepProgress.animateTo(1f, animationSpec = tween(820, easing = FastOutSlowInEasing))
        }
        delay(160)
        launch {
            textAlpha.animateTo(1f, animationSpec = tween(380))
        }
        launch {
            textOffsetY.animateTo(0f, animationSpec = tween(380, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashEmblemBg),
        contentAlignment = Alignment.Center,
    ) {
        // Animated concentric emerald-and-gold vault rings + brushed-gold sweep arc
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = ringsProgress.value
            val sweepP = arcSweepProgress.value
            val minDim = size.minDimension
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        VaultMintGlow.copy(alpha = 0.16f * p),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = minDim * 0.56f * p,
                ),
                radius = minDim * 0.56f * p,
                center = center,
            )
            val goldRadius = minDim * 0.28f * p
            drawCircle(
                color = VaultGold.copy(alpha = 0.20f * p),
                radius = goldRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            val arcTopLeft = Offset(center.x - goldRadius, center.y - goldRadius)
            val arcSize = Size(goldRadius * 2f, goldRadius * 2f)
            drawArc(
                color = VaultGold.copy(alpha = 0.72f * sweepP),
                startAngle = -90f + (sweepP * 90f),
                sweepAngle = 110f * sweepP,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(
                color = VaultMintGlow.copy(alpha = 0.14f * p),
                radius = minDim * 0.42f * p,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_receiptvault_emblem_1796569773399),
                contentDescription = stringResource(R.string.cd_app_icon),
                modifier = Modifier
                    .size(124.dp)
                    .scale(emblemScale.value)
                    .alpha(emblemAlpha.value)
                    .clip(RoundedCornerShape(30.dp)),
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color.White.copy(alpha = 0.10f),
                ) {
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.labelMedium,
                        color = VaultMintGlow,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}
