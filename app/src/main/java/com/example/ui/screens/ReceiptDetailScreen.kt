package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ReceiptCategory
import com.example.data.ReceiptEntity
import com.example.data.StorePolicyKnowledgeBase
import com.example.ui.ClaimDraftUiState
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.MonoAmountStyle
import com.example.ui.theme.MonoChipStyle
import com.example.util.VaultDate
import com.example.util.copyToClipboard
import com.example.util.findActivity
import com.example.util.sharePlainText
import com.example.worker.VaultNotificationHelper
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReceiptDetailScreen(
    receipt: ReceiptEntity?,
    alertLeadDays: Int,
    claimState: ClaimDraftUiState,
    onBack: () -> Unit,
    onUpdateReceipt: (ReceiptEntity) -> Unit,
    onToggleArchive: (ReceiptEntity) -> Unit,
    onToggleAlert: (ReceiptEntity) -> Unit,
    onAddExtraPhoto: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onDraftClaim: (ReceiptEntity, String) -> Unit,
    onResetClaim: () -> Unit,
    onCalendarExported: () -> Unit,
    onToastMessage: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val vaultColors = LocalVaultColors.current
    val defaultIssue = stringResource(R.string.claim_default_issue)

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var lastLoadedReceipt by remember { mutableStateOf<ReceiptEntity?>(null) }
    if (receipt != null) {
        lastLoadedReceipt = receipt
    }
    val activeReceipt = receipt ?: if (isDeleting) lastLoadedReceipt else null

    var showClaimSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var fullscreenPhotoUri by remember { mutableStateOf<String?>(null) }
    var issueText by remember(defaultIssue) { mutableStateOf(defaultIssue) }

    val extraPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && activeReceipt != null) {
            onAddExtraPhoto(activeReceipt.id, uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (activeReceipt != null) {
            if (granted) {
                onToggleAlert(activeReceipt)
            } else {
                onToastMessage(context.getString(R.string.toast_notif_denied))
            }
        }
    }

    if (activeReceipt == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.detail_not_found), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onBack) { Text(stringResource(R.string.detail_back_vault)) }
        }
        return
    }

    val receipt = activeReceipt
    val today = remember(receipt.id, receipt.updatedAtMillis) { VaultDate.todayEpochDay() }
    val allPhotos = remember(receipt.imageUri, receipt.extraAttachmentUris) {
        buildList {
            if (receipt.imageUri.isNotBlank()) add(receipt.imageUri)
            addAll(receipt.attachmentUriList)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
            title = { Text(receipt.storeName, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
            actions = {
                IconButton(
                    onClick = { showEditSheet = true },
                    modifier = Modifier.testTag("detail_edit_button"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit_receipt))
                }
                IconButton(
                    onClick = { onToggleArchive(receipt) },
                    modifier = Modifier.testTag("detail_archive_button"),
                ) {
                    Icon(
                        imageVector = if (receipt.archived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                        contentDescription = stringResource(if (receipt.archived) R.string.cd_restore else R.string.cd_archive),
                    )
                }
                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.testTag("detail_delete_button"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete))
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (allPhotos.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(allPhotos) { uriStr ->
                        AsyncImage(
                            model = Uri.parse(uriStr),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 240.dp, height = 180.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { fullscreenPhotoUri = uriStr },
                        )
                    }
                    item {
                        Card(
                            onClick = {
                                extraPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier
                                .size(width = 128.dp, height = 180.dp)
                                .testTag("detail_add_photo_card"),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.AddPhotoAlternate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.detail_add_photo),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = {
                        extraPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("detail_attach_first_photo"),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_attach_photo))
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = receipt.itemTitle,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Text(
                                text = stringResource(
                                    R.string.detail_purchased_meta,
                                    stringResource(receipt.parsedCategory.labelRes),
                                    VaultDate.formatShort(receipt.purchaseDateEpochDay),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = formatCurrencyAmount(receipt.totalAmount, receipt.currency),
                            style = MonoAmountStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (receipt.serialNumber.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.detail_serial_line, receipt.serialNumber),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val engineLabel = receipt.extractionEngineUsed.ifBlank {
                        stringResource(receipt.parsedExtractionStatus.labelRes)
                    }
                    Text(
                        text = stringResource(R.string.detail_engine_line, engineLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.detail_deadlines_title), style = MaterialTheme.typography.titleMedium)

                    receipt.returnDeadlineEpochDay?.let { epoch ->
                        val daysLeft = epoch - today
                        val totalSpan = (epoch - receipt.purchaseDateEpochDay).coerceAtLeast(1L)
                        val remainingFraction = (daysLeft.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                        val color = when {
                            daysLeft < 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            daysLeft <= 3 -> vaultColors.urgent
                            daysLeft <= 7 -> vaultColors.warning
                            else -> vaultColors.verified
                        }
                        DeadlineRow(
                            label = stringResource(R.string.field_return_window),
                            dateText = VaultDate.formatShort(epoch),
                            countdown = when {
                                daysLeft < 0 -> stringResource(R.string.return_closed)
                                daysLeft == 0L -> stringResource(R.string.detail_closes_today)
                                else -> stringResource(R.string.detail_days_left, daysLeft)
                            },
                            verified = receipt.returnDateVerified,
                            accent = color,
                            remainingFraction = remainingFraction,
                        )
                    } ?: Text(stringResource(R.string.detail_no_return), style = MaterialTheme.typography.bodyMedium)

                    receipt.warrantyEndEpochDay?.let { epoch ->
                        val daysLeft = epoch - today
                        val totalSpan = (epoch - receipt.purchaseDateEpochDay).coerceAtLeast(1L)
                        val remainingFraction = (daysLeft.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                        DeadlineRow(
                            label = stringResource(R.string.field_warranty),
                            dateText = VaultDate.formatShort(epoch),
                            countdown = when {
                                daysLeft < 0 -> stringResource(R.string.detail_expired)
                                daysLeft == 0L -> stringResource(R.string.detail_closes_today)
                                else -> stringResource(R.string.detail_days_left, daysLeft)
                            },
                            verified = receipt.warrantyDateVerified,
                            accent = MaterialTheme.colorScheme.primary,
                            remainingFraction = remainingFraction,
                        )
                    }

                    if (receipt.notes.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = receipt.notes,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            modifier = Modifier.testTag("detail_calendar_button"),
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_add_calendar))
                        }

                        OutlinedButton(
                            onClick = {
                                if (!receipt.alertThreeDaysEnabled &&
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !VaultNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleAlert(receipt)
                                }
                            },
                            modifier = Modifier.testTag("detail_alert_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (receipt.alertThreeDaysEnabled) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (receipt.alertThreeDaysEnabled) stringResource(R.string.detail_alert_on, alertLeadDays)
                                else stringResource(R.string.detail_alert_off)
                            )
                        }

                        if (receipt.storeName.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val query = Uri.encode(receipt.storeName)
                                    val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query"))
                                    val activity = context.findActivity()
                                    runCatching {
                                        if (activity != null) {
                                            activity.startActivity(mapsIntent)
                                        } else {
                                            mapsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(mapsIntent)
                                        }
                                    }.onFailure {
                                        onToastMessage(context.getString(R.string.toast_no_maps_app))
                                    }
                                },
                                modifier = Modifier.testTag("detail_find_store_button"),
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_find_store))
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    showClaimSheet = true
                    onResetClaim()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_draft_claim_button"),
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_draft_claim))
            }

            if (receipt.qrPayload.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.QrCode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(stringResource(R.string.detail_qr_title), style = MaterialTheme.typography.labelMedium)
                            Text(receipt.qrPayload, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = { Text(stringResource(R.string.dialog_delete_body, receipt.itemTitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        isDeleting = true
                        onDelete(receipt.id)
                        onBack()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showClaimSheet) {
        ModalBottomSheet(onDismissRequest = { showClaimSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.claim_sheet_title), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = issueText,
                    onValueChange = { issueText = it },
                    label = { Text(stringResource(R.string.claim_issue_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onDraftClaim(receipt, issueText) },
                    enabled = issueText.isNotBlank() && claimState !is ClaimDraftUiState.Loading,
                    modifier = Modifier.fillMaxWidth().testTag("claim_generate_button"),
                ) {
                    if (claimState is ClaimDraftUiState.Loading) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.claim_drafting))
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.claim_generate))
                    }
                }

                if (claimState is ClaimDraftUiState.Ready) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ) {
                        Text(
                            text = claimState.draftText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                context.copyToClipboard(context.getString(R.string.claim_sheet_title), claimState.draftText)
                                onToastMessage(context.getString(R.string.toast_claim_copied))
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_copy))
                        }
                        Button(
                            onClick = {
                                context.sharePlainText(
                                    subject = context.getString(R.string.claim_share_subject, receipt.itemTitle),
                                    text = claimState.draftText,
                                    chooserTitle = context.getString(R.string.action_share),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_share))
                        }
                    }
                } else if (claimState is ClaimDraftUiState.Error) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = claimState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        var editStore by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.storeName) }
        var editItem by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.itemTitle) }
        var editCategory by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.parsedCategory) }
        var editCurrency by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.currency.ifBlank { "USD" }) }
        var editAmount by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(
                if (receipt.currency.equals("VND", ignoreCase = true)) {
                    receipt.totalAmount.toLong().toString()
                } else {
                    String.format(Locale.US, "%.2f", receipt.totalAmount)
                }
            )
        }
        var editPurchaseDay by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(receipt.purchaseDateEpochDay)
        }
        var showEditDatePicker by remember { mutableStateOf(false) }
        var editReturnDays by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(
                receipt.returnDeadlineEpochDay?.let {
                    (it - receipt.purchaseDateEpochDay).toInt().coerceAtLeast(0)
                }
            )
        }
        var editReturnVerified by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(receipt.returnDateVerified)
        }
        var editWarrantyMonths by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(
                receipt.warrantyEndEpochDay?.let {
                    VaultDate.monthsBetween(receipt.purchaseDateEpochDay, it)
                }
            )
        }
        var editWarrantyVerified by remember(receipt.id, receipt.updatedAtMillis) {
            mutableStateOf(receipt.warrantyDateVerified)
        }
        var editSerial by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.serialNumber) }
        var editNotes by remember(receipt.id, receipt.updatedAtMillis) { mutableStateOf(receipt.notes) }

        ModalBottomSheet(onDismissRequest = { showEditSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.edit_sheet_title), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = editStore,
                    onValueChange = { editStore = it },
                    label = { Text(stringResource(R.string.field_store)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_store_input"),
                )
                OutlinedTextField(
                    value = editItem,
                    onValueChange = { editItem = it },
                    label = { Text(stringResource(R.string.field_item)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_item_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { editAmount = it },
                        label = { Text(stringResource(R.string.field_total, editCurrency)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("edit_amount_input"),
                    )
                    OutlinedTextField(
                        value = editSerial,
                        onValueChange = { editSerial = it },
                        label = { Text(stringResource(R.string.field_serial_opt)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("edit_serial_input"),
                    )
                }

                val editChipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                val currencyChoices = remember(receipt.currency) {
                    (listOf("USD", "EUR", "GBP", "VND") + receipt.currency.uppercase(Locale.US))
                        .filter { it.isNotBlank() }
                        .distinct()
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(currencyChoices) { curr ->
                        FilterChip(
                            selected = editCurrency.equals(curr, ignoreCase = true),
                            onClick = { editCurrency = curr },
                            label = { Text(curr, style = MonoChipStyle) },
                            colors = editChipColors,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showEditDatePicker = true },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(stringResource(R.string.field_purchase_date), style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = VaultDate.formatShort(editPurchaseDay),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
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
                            selected = editCategory == cat,
                            onClick = { editCategory = cat },
                            label = { Text(stringResource(cat.labelRes)) },
                            colors = editChipColors,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.field_return_window), style = MaterialTheme.typography.labelLarge)
                    DetailTruthChip(verified = editReturnVerified) { editReturnVerified = !editReturnVerified }
                }
                val editReturnPresets = remember(editReturnDays) {
                    val base = listOf(7, 14, 15, 30, 60, 90, 180)
                    val cur = editReturnDays
                    if (cur != null && cur > 0 && cur !in base) (base + cur).sorted() else base
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    editReturnPresets.forEach { days ->
                        FilterChip(
                            selected = editReturnDays == days,
                            onClick = { editReturnDays = days },
                            label = { Text(stringResource(R.string.chip_days, days), style = MonoChipStyle) },
                            colors = editChipColors,
                        )
                    }
                    FilterChip(
                        selected = editReturnDays == null,
                        onClick = { editReturnDays = null },
                        label = { Text(stringResource(R.string.chip_no_return)) },
                        colors = editChipColors,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.field_warranty), style = MaterialTheme.typography.labelLarge)
                    DetailTruthChip(verified = editWarrantyVerified) { editWarrantyVerified = !editWarrantyVerified }
                }
                val editWarrantyPresets = remember(editWarrantyMonths) {
                    val base = listOf(0, 6, 12, 24, 36)
                    val cur = editWarrantyMonths ?: 0
                    if (cur > 0 && cur !in base) (base + cur).sorted() else base
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    editWarrantyPresets.forEach { months ->
                        val chipLabel = when {
                            months == 0 -> stringResource(R.string.chip_no_return)
                            months % 12 == 0 -> stringResource(R.string.chip_years, months / 12)
                            else -> stringResource(R.string.chip_months, months)
                        }
                        FilterChip(
                            selected = (editWarrantyMonths ?: 0) == months,
                            onClick = { editWarrantyMonths = if (months == 0) null else months },
                            label = { Text(chipLabel, style = MonoChipStyle) },
                            colors = editChipColors,
                        )
                    }
                }

                OutlinedTextField(
                    value = editNotes,
                    onValueChange = { editNotes = it },
                    label = { Text(stringResource(R.string.field_notes)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val parsedAmount = StorePolicyKnowledgeBase.parseLocalizedAmount(editAmount)
                            ?: receipt.totalAmount
                        val nextReturnDay = editReturnDays?.let { VaultDate.plusDays(editPurchaseDay, it) }
                        val nextWarrantyDay = editWarrantyMonths?.takeIf { it > 0 }
                            ?.let { VaultDate.plusMonths(editPurchaseDay, it) }
                        onUpdateReceipt(
                            receipt.copy(
                                storeName = editStore.trim().ifBlank { receipt.storeName },
                                itemTitle = editItem.trim().ifBlank { receipt.itemTitle },
                                category = editCategory.name,
                                currency = editCurrency,
                                totalAmount = parsedAmount,
                                purchaseDateEpochDay = editPurchaseDay,
                                returnDeadlineEpochDay = nextReturnDay,
                                returnDateVerified = editReturnVerified,
                                warrantyEndEpochDay = nextWarrantyDay,
                                warrantyDateVerified = editWarrantyVerified,
                                serialNumber = editSerial.trim(),
                                notes = editNotes.trim(),
                            )
                        )
                        showEditSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().testTag("edit_save_button"),
                ) {
                    Text(stringResource(R.string.action_save_changes))
                }
            }
        }

        if (showEditDatePicker) {
            val editDateState = rememberDatePickerState(
                initialSelectedDateMillis = VaultDate.epochDayToUtcMillis(editPurchaseDay)
            )
            DatePickerDialog(
                onDismissRequest = { showEditDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            editDateState.selectedDateMillis?.let { millis ->
                                editPurchaseDay = VaultDate.utcMillisToEpochDay(millis)
                            }
                            showEditDatePicker = false
                        }
                    ) {
                        Text(stringResource(R.string.action_set_date))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditDatePicker = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            ) {
                DatePicker(state = editDateState)
            }
        }
    }

    fullscreenPhotoUri?.let { photoUri ->
        var scale by remember(photoUri) { mutableFloatStateOf(1f) }
        var offset by remember(photoUri) { mutableStateOf(Offset.Zero) }
        Dialog(
            onDismissRequest = { fullscreenPhotoUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f))
                    .pointerInput(photoUri) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1f) {
                                offset + pan
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .pointerInput(photoUri) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            },
                        )
                    },
            ) {
                AsyncImage(
                    model = Uri.parse(photoUri),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
                IconButton(
                    onClick = { fullscreenPhotoUri = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .testTag("fullscreen_photo_close"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTruthChip(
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
private fun DeadlineRow(
    label: String,
    dateText: String,
    countdown: String,
    verified: Boolean,
    accent: Color,
    remainingFraction: Float,
) {
    val truthLabel = stringResource(if (verified) R.string.status_verified else R.string.status_estimated)
    val animatedProgress by animateFloatAsState(
        targetValue = remainingFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "deadline_progress_$label",
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Icon(
                        imageVector = if (verified) Icons.Filled.VerifiedUser else Icons.Filled.WarningAmber,
                        contentDescription = truthLabel,
                        tint = accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.detail_date_truth, dateText, truthLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
            ) {
                Text(
                    text = countdown,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(accent.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = animatedProgress.coerceAtLeast(if (remainingFraction > 0f) 0.04f else 0f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accent),
            )
        }
    }
}
