package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.OcrTokenChip
import com.example.ai.OnDeviceOcrEngine
import com.example.ai.TokenKind
import com.example.data.PostOpDonationTrigger
import com.example.data.ReceiptCategory
import com.example.data.ReceiptEntity
import com.example.data.StorePolicyKnowledgeBase
import com.example.ui.CaptureUiState
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.MonoChipStyle
import com.example.util.VaultDate
import com.example.util.findActivity
import com.example.worker.VaultNotificationHelper
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.util.Locale

@Composable
fun CaptureAndReviewScreen(
    captureState: CaptureUiState,
    alertLeadDays: Int,
    onImageSelected: (Uri) -> Unit,
    onPasteTextSubmit: (String) -> Unit,
    onStartManual: () -> Unit,
    onSaveReviewed: (ReceiptEntity) -> Unit,
    onDiscardDraft: (ReceiptEntity?) -> Unit,
    onResetCapture: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenSupportHub: () -> Unit,
    onCalendarExported: () -> Unit,
    onToastMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    BackHandler(enabled = captureState !is CaptureUiState.Idle) {
        when (captureState) {
            is CaptureUiState.ReviewReady -> onDiscardDraft(captureState.receipt)
            else -> onResetCapture()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onImageSelected(uri)
        }
    }

    val documentScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val firstPageUri = scanResult?.pages?.firstOrNull()?.imageUri
            if (firstPageUri != null) {
                onImageSelected(firstPageUri)
            } else {
                onToastMessage(context.getString(R.string.toast_no_page))
            }
        }
    }

    fun launchDocumentScanner() {
        val activity = context.findActivity()
        if (activity == null) {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            return
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(3)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                documentScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener {
                onToastMessage(context.getString(R.string.toast_scanner_fallback))
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
    }

    AnimatedContent(
        targetState = captureState,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
        label = "capture_state_transition",
        modifier = modifier.fillMaxSize(),
    ) { state ->
        when (state) {
            is CaptureUiState.Idle -> {
                CaptureHubContent(
                    onLaunchScanner = ::launchDocumentScanner,
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPasteTextSubmit = onPasteTextSubmit,
                    onStartManual = onStartManual,
                )
            }
            is CaptureUiState.Processing -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = state.stepMessage,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.processing_ocr_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            is CaptureUiState.ReviewReady -> {
                ReviewAndTapToFillForm(
                    initialReceipt = state.receipt,
                    alertLeadDays = alertLeadDays,
                    statusBanner = state.statusBanner,
                    queuedDueToQuota = state.queuedDueToQuota,
                    onSave = onSaveReviewed,
                    onCancel = { onDiscardDraft(state.receipt) },
                )
            }
            is CaptureUiState.SavedSuccess -> {
                SavedSuccessContent(
                    receipt = state.receipt,
                    alertLeadDays = alertLeadDays,
                    postOpTrigger = state.postOpTrigger,
                    onViewInVault = {
                        onResetCapture()
                        onOpenDetail(state.receipt.id)
                    },
                    onScanAnother = onResetCapture,
                    onOpenSupportHub = onOpenSupportHub,
                    onCalendarExported = onCalendarExported,
                    onToastMessage = onToastMessage,
                )
            }
            is CaptureUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(stringResource(R.string.error_process_title), style = MaterialTheme.typography.titleLarge)
                            Text(state.message, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onResetCapture) { Text(stringResource(R.string.cd_back)) }
                                Button(onClick = onStartManual) { Text(stringResource(R.string.action_enter_manually)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptureHubContent(
    onLaunchScanner: () -> Unit,
    onPickPhoto: () -> Unit,
    onPasteTextSubmit: (String) -> Unit,
    onStartManual: () -> Unit,
) {
    val vaultColors = LocalVaultColors.current
    var showPasteBox by remember { mutableStateOf(false) }
    var pastedReceiptText by remember { mutableStateOf("") }
    val pasteChevronRotation by animateFloatAsState(
        targetValue = if (showPasteBox) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "paste_chevron_rotation",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.capture_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.capture_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onLaunchScanner)
                .testTag("capture_document_scanner_card"),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, vaultColors.gold.copy(alpha = 0.32f)),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                vaultColors.deepHero,
                                MaterialTheme.colorScheme.primary,
                            )
                        )
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = null,
                            tint = vaultColors.deepHeroAccent,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.capture_scanner_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                        Text(
                            text = stringResource(R.string.capture_scanner_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.84f),
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onPickPhoto)
                    .testTag("capture_photo_picker_card"),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(stringResource(R.string.capture_photo_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.capture_photo_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onStartManual)
                    .testTag("capture_manual_entry_card"),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(stringResource(R.string.capture_manual_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.capture_manual_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { showPasteBox = !showPasteBox }
                .testTag("capture_paste_text_toggle"),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.capture_paste_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.capture_paste_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(pasteChevronRotation),
                    )
                }
                AnimatedVisibility(visible = showPasteBox) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = pastedReceiptText,
                            onValueChange = { pastedReceiptText = it },
                            label = { Text(stringResource(R.string.capture_paste_label)) },
                            placeholder = { Text(stringResource(R.string.capture_paste_placeholder)) },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_receipt_text_input"),
                        )
                        Button(
                            onClick = { onPasteTextSubmit(pastedReceiptText) },
                            enabled = pastedReceiptText.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_receipt_parse_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_extract))
                        }
                    }
                }
            }
        }

        // Offline-First Extraction & Privacy Assurance Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = vaultColors.goldContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.onboard_3_eyebrow),
                            style = MonoChipStyle,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.onboard_3_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        Icons.Filled.DocumentScanner to R.string.onboard_1_feat_1,
                        Icons.Filled.TouchApp to R.string.onboard_1_feat_3,
                        Icons.Filled.NotificationsActive to R.string.onboard_2_feat_1,
                        Icons.Filled.Lock to R.string.onboard_3_feat_1,
                    ).forEach { (icon, labelRes) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ReviewAndTapToFillForm(
    initialReceipt: ReceiptEntity,
    alertLeadDays: Int,
    statusBanner: String,
    queuedDueToQuota: Boolean,
    onSave: (ReceiptEntity) -> Unit,
    onCancel: () -> Unit,
) {
    val vaultColors = LocalVaultColors.current
    val defaultStoreName = stringResource(R.string.default_store_name)

    var storeName by remember(initialReceipt.id) { mutableStateOf(initialReceipt.storeName) }
    var itemTitle by remember(initialReceipt.id) { mutableStateOf(initialReceipt.itemTitle) }
    var category by remember(initialReceipt.id) { mutableStateOf(initialReceipt.parsedCategory) }
    var currency by remember(initialReceipt.id) { mutableStateOf(initialReceipt.currency.ifBlank { "USD" }) }
    var amountText by remember(initialReceipt.id) {
        mutableStateOf(
            if (initialReceipt.totalAmount > 0.0) {
                if (initialReceipt.currency.equals("VND", ignoreCase = true)) {
                    initialReceipt.totalAmount.toLong().toString()
                } else {
                    String.format(Locale.US, "%.2f", initialReceipt.totalAmount)
                }
            } else ""
        )
    }
    var purchaseDay by remember(initialReceipt.id) {
        mutableStateOf(initialReceipt.purchaseDateEpochDay)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var returnDays by remember(initialReceipt.id) {
        mutableStateOf(
            initialReceipt.returnDeadlineEpochDay?.let {
                (it - initialReceipt.purchaseDateEpochDay).toInt().coerceAtLeast(0)
            }
        )
    }
    var returnVerified by remember(initialReceipt.id) { mutableStateOf(initialReceipt.returnDateVerified) }
    var warrantyMonths by remember(initialReceipt.id) {
        mutableStateOf(
            initialReceipt.warrantyEndEpochDay?.let {
                VaultDate.monthsBetween(initialReceipt.purchaseDateEpochDay, it)
            }
        )
    }
    var warrantyVerified by remember(initialReceipt.id) { mutableStateOf(initialReceipt.warrantyDateVerified) }
    var serialNumber by remember(initialReceipt.id) { mutableStateOf(initialReceipt.serialNumber) }
    var notes by remember(initialReceipt.id) { mutableStateOf(initialReceipt.notes) }
    var lastTappedToken by remember(initialReceipt.id) { mutableStateOf<String?>(null) }

    val tokens: List<OcrTokenChip> = remember(initialReceipt.ocrTokensJson) {
        OnDeviceOcrEngine.deserializeTokens(initialReceipt.ocrTokensJson)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (queuedDueToQuota) vaultColors.queued.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (queuedDueToQuota) Icons.Filled.HourglassTop else Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = if (queuedDueToQuota) vaultColors.queued else MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (initialReceipt.imageUri.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsyncImage(
                        model = Uri.parse(initialReceipt.imageUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(12.dp),
                            ),
                    )
                    if (tokens.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.tap_to_fill_label),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(tokens.take(14)) { chip ->
                                val isRecentlyTapped = lastTappedToken == chip.text
                                AssistChip(
                                    onClick = {
                                        lastTappedToken = chip.text
                                        when (chip.kind) {
                                            TokenKind.AMOUNT -> {
                                                val numericMatch = Regex("""\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?|\d+(?:[.,]\d{2})?""")
                                                    .find(chip.text)?.value
                                                val parsed = numericMatch?.let { StorePolicyKnowledgeBase.parseLocalizedAmount(it) }
                                                if (parsed != null) {
                                                    amountText = if (currency.equals("VND", ignoreCase = true)) {
                                                        parsed.toLong().toString()
                                                    } else {
                                                        String.format(Locale.US, "%.2f", parsed)
                                                    }
                                                }
                                            }
                                            TokenKind.SERIAL -> {
                                                serialNumber = StorePolicyKnowledgeBase.extractSerialToken(chip.text)
                                            }
                                            TokenKind.DATE -> {
                                                StorePolicyKnowledgeBase.extractDateEpochDay(chip.text)?.let {
                                                    purchaseDay = it
                                                }
                                            }
                                            TokenKind.TEXT -> {
                                                if (storeName.isBlank() || storeName == defaultStoreName) {
                                                    storeName = chip.text
                                                } else {
                                                    itemTitle = chip.text
                                                }
                                            }
                                        }
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (isRecentlyTapped) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        labelColor = if (isRecentlyTapped) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    ),
                                    label = {
                                        Text(
                                            text = chip.text,
                                            style = MonoChipStyle,
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = storeName,
            onValueChange = { storeName = it },
            label = { Text(stringResource(R.string.field_store)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("review_store_input"),
        )

        OutlinedTextField(
            value = itemTitle,
            onValueChange = { itemTitle = it },
            label = { Text(stringResource(R.string.field_item)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("review_item_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(stringResource(R.string.field_total, currency)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("review_amount_input"),
            )
            OutlinedTextField(
                value = serialNumber,
                onValueChange = { serialNumber = it },
                label = { Text(stringResource(R.string.field_serial_opt)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("review_serial_input"),
            )
        }

        val currencyChoices = remember(initialReceipt.currency) {
            (listOf("USD", "EUR", "GBP", "VND") + initialReceipt.currency.uppercase(Locale.US))
                .filter { it.isNotBlank() }
                .distinct()
        }
        val emeraldChipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(currencyChoices) { curr ->
                FilterChip(
                    selected = currency.equals(curr, ignoreCase = true),
                    onClick = { currency = curr },
                    label = { Text(curr, style = MonoChipStyle) },
                    colors = emeraldChipColors,
                    modifier = Modifier.testTag("review_currency_$curr"),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .clickable { showDatePicker = true }
                .testTag("review_purchase_date_button"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(stringResource(R.string.field_purchase_date), style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = VaultDate.formatShort(purchaseDay),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.action_change),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ReceiptCategory.entries) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = {
                        category = cat
                        val policy = StorePolicyKnowledgeBase.lookupPolicy(storeName, cat)
                        if (!returnVerified) returnDays = policy.returnDays
                        if (!warrantyVerified) warrantyMonths = policy.warrantyMonths
                    },
                    label = { Text(stringResource(cat.labelRes)) },
                    colors = emeraldChipColors,
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.field_return_window), style = MaterialTheme.typography.titleMedium)
                    PolicyTruthPill(verified = returnVerified) {
                        returnVerified = !returnVerified
                    }
                }

                val returnPresets = remember(returnDays) {
                    val base = listOf(7, 14, 15, 30, 60, 90, 180)
                    val cur = returnDays
                    if (cur != null && cur > 0 && cur !in base) (base + cur).sorted() else base
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    returnPresets.forEach { days ->
                        FilterChip(
                            selected = returnDays == days,
                            onClick = { returnDays = days },
                            label = { Text(stringResource(R.string.chip_days, days), style = MonoChipStyle) },
                            colors = emeraldChipColors,
                        )
                    }
                    FilterChip(
                        selected = returnDays == null,
                        onClick = { returnDays = null },
                        label = { Text(stringResource(R.string.chip_no_return)) },
                        colors = emeraldChipColors,
                    )
                }

                returnDays?.let { d ->
                    Text(
                        text = stringResource(
                            R.string.return_deadline_preview,
                            VaultDate.formatShort(VaultDate.plusDays(purchaseDay, d)),
                            alertLeadDays,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.field_warranty), style = MaterialTheme.typography.titleMedium)
                    PolicyTruthPill(verified = warrantyVerified) {
                        warrantyVerified = !warrantyVerified
                    }
                }

                val warrantyPresets = remember(warrantyMonths) {
                    val base = listOf(0, 6, 12, 24, 36)
                    val cur = warrantyMonths ?: 0
                    if (cur > 0 && cur !in base) (base + cur).sorted() else base
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    warrantyPresets.forEach { months ->
                        val chipLabel = when {
                            months == 0 -> stringResource(R.string.chip_no_return)
                            months % 12 == 0 -> stringResource(R.string.chip_years, months / 12)
                            else -> stringResource(R.string.chip_months, months)
                        }
                        FilterChip(
                            selected = (warrantyMonths ?: 0) == months,
                            onClick = { warrantyMonths = if (months == 0) null else months },
                            label = { Text(chipLabel, style = MonoChipStyle) },
                            colors = emeraldChipColors,
                        )
                    }
                }

                warrantyMonths?.takeIf { it > 0 }?.let { months ->
                    Text(
                        text = stringResource(
                            R.string.warranty_covers_preview,
                            VaultDate.formatShort(VaultDate.plusMonths(purchaseDay, months)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.field_notes)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .testTag("review_cancel_button"),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = {
                    val amount = StorePolicyKnowledgeBase.parseLocalizedAmount(amountText) ?: 0.0
                    val rDay = returnDays?.let { VaultDate.plusDays(purchaseDay, it) }
                    val wDay = warrantyMonths?.takeIf { it > 0 }?.let { VaultDate.plusMonths(purchaseDay, it) }
                    onSave(
                        initialReceipt.copy(
                            storeName = storeName,
                            itemTitle = itemTitle,
                            category = category.name,
                            totalAmount = amount,
                            currency = currency,
                            purchaseDateEpochDay = purchaseDay,
                            returnDeadlineEpochDay = rDay,
                            returnDateVerified = returnVerified,
                            warrantyEndEpochDay = wDay,
                            warrantyDateVerified = warrantyVerified,
                            serialNumber = serialNumber.trim(),
                            notes = notes.trim(),
                        )
                    )
                },
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("review_save_button"),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_save_vault))
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = VaultDate.epochDayToUtcMillis(purchaseDay)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            purchaseDay = VaultDate.utcMillisToEpochDay(millis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_set_date))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun PolicyTruthPill(
    verified: Boolean,
    onToggle: () -> Unit,
) {
    val vaultColors = LocalVaultColors.current
    val tint = if (verified) vaultColors.verified else vaultColors.warning
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(99.dp))
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (verified) Icons.Filled.VerifiedUser else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = stringResource(if (verified) R.string.status_verified else R.string.status_estimated_tap),
                style = MaterialTheme.typography.labelSmall,
                color = tint,
            )
        }
    }
}

@Composable
private fun SavedSuccessContent(
    receipt: ReceiptEntity,
    alertLeadDays: Int,
    postOpTrigger: PostOpDonationTrigger,
    onViewInVault: () -> Unit,
    onScanAnother: () -> Unit,
    onOpenSupportHub: () -> Unit,
    onCalendarExported: () -> Unit,
    onToastMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val vaultColors = LocalVaultColors.current
    val badgeScale = remember { Animatable(0.55f) }
    LaunchedEffect(Unit) {
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .size(76.dp)
                .scale(badgeScale.value)
                .clip(CircleShape)
                .background(vaultColors.verified.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = vaultColors.verified,
                modifier = Modifier.size(44.dp),
            )
        }

        Text(
            text = stringResource(R.string.saved_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.receipt_store_item_sep, receipt.storeName, receipt.itemTitle),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        receipt.returnDeadlineEpochDay?.let { epoch ->
            Text(
                text = stringResource(R.string.saved_alert_armed, alertLeadDays, VaultDate.formatShort(epoch)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    val intent = VaultNotificationHelper.buildGoogleCalendarIntent(context, receipt, alertLeadDays)
                    if (intent != null) {
                        val activity = context.findActivity()
                        runCatching {
                            if (activity != null) {
                                activity.startActivity(intent)
                            } else {
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                            onCalendarExported()
                        }.onFailure { onToastMessage(context.getString(R.string.toast_no_calendar_app)) }
                    } else {
                        onToastMessage(context.getString(R.string.toast_no_deadline))
                    }
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("success_add_calendar_button"),
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_calendar))
            }

            Button(
                onClick = onViewInVault,
                modifier = Modifier
                    .weight(1f)
                    .testTag("success_view_vault_button"),
            ) {
                Text(stringResource(R.string.action_open_receipt))
            }
        }

        TextButton(
            onClick = onScanAnother,
            modifier = Modifier.testTag("success_scan_another_button"),
        ) {
            Text(stringResource(R.string.action_scan_another))
        }

        // Subtle, strictly milestone-gated Value Realization Support Card (never shown to new users or supporters)
        if (postOpTrigger !is PostOpDonationTrigger.None) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = vaultColors.goldContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("postop_support_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.Coffee, contentDescription = null, tint = vaultColors.gold)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (postOpTrigger) {
                                is PostOpDonationTrigger.MilestoneSheet ->
                                    stringResource(R.string.support_milestone_title, postOpTrigger.milestoneCount)
                                else -> stringResource(R.string.support_home_banner_title)
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.support_postop_sub),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenSupportHub,
                        modifier = Modifier.testTag("postop_support_button"),
                    ) {
                        Text(stringResource(R.string.action_support_short))
                    }
                }
            }
        }
    }
}
