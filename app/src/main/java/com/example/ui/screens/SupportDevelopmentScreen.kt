package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.billing.PlayBillingUiState
import com.example.billing.SupportTipProduct
import com.example.data.DonationEngagementState
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.MonoChipStyle
import com.example.util.DonationChannels
import com.example.util.QrCodeGenerator
import com.example.util.copyToClipboard
import com.example.util.findActivity
import com.example.util.sharePlainText

/**
 * Dedicated, static, non-intrusive Support Development hub accessible from Settings.
 * Hosts PayPal & Live QR Code, Ko-fi ACTION_VIEW buttons, and Activity-scoped Play Billing.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupportDevelopmentScreen(
    donationState: DonationEngagementState,
    activeReceiptCount: Int,
    billingState: PlayBillingUiState,
    onBack: () -> Unit,
    onEnsureBillingSession: (ComponentActivity?) -> Unit,
    onLaunchPlayTip: (ComponentActivity?, SupportTipProduct) -> Unit,
    onRetryBilling: (ComponentActivity?) -> Unit,
    onConfirmSupporter: (method: String) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() as? ComponentActivity }
    val vaultColors = LocalVaultColors.current

    LaunchedEffect(activity) {
        onEnsureBillingSession(activity)
    }

    var selectedPreset by remember { mutableStateOf("5") }
    var customAmount by remember { mutableStateOf("") }
    var showCustomInput by remember { mutableStateOf(false) }

    val paypalUrl = remember(showCustomInput, selectedPreset, customAmount) {
        if (showCustomInput) {
            DonationChannels.buildPayPalUrl(customAmount)
        } else {
            DonationChannels.buildPayPalUrl(selectedPreset)
        }
    }

    val qrBitmap: Bitmap? by produceState<Bitmap?>(initialValue = null, key1 = paypalUrl) {
        value = withContext(Dispatchers.Default) {
            QrCodeGenerator.generateQrBitmap(paypalUrl, sizePx = 512)
        }
    }

    val kofiUrl = DonationChannels.KOFI_URL
    val paypalBrand = stringResource(R.string.brand_paypal)
    val kofiBrand = stringResource(R.string.brand_kofi)
    val paypalKofiBrand = stringResource(R.string.brand_paypal_kofi)

    fun openDonationUrl(url: String, label: String) {
        val parsedUri = Uri.parse(url)
        val host = parsedUri.host?.lowercase().orEmpty()
        val isAllowedSecureLink = parsedUri.scheme.equals("https", ignoreCase = true) &&
            (host == "paypal.me" || host.endsWith(".paypal.me") || host == "ko-fi.com" || host.endsWith(".ko-fi.com"))
        if (!isAllowedSecureLink) {
            onFeedbackMessage(context.getString(R.string.toast_invalid_link))
            return
        }
        val viewIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val activeActivity = context.findActivity()
        try {
            if (activeActivity != null && !activeActivity.isFinishing && !activeActivity.isDestroyed) {
                activeActivity.startActivity(viewIntent)
            } else {
                viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(viewIntent)
            }
            onFeedbackMessage(context.getString(R.string.toast_opening_link, label))
        } catch (_: ActivityNotFoundException) {
            context.copyToClipboard(label, url)
            onFeedbackMessage(context.getString(R.string.toast_link_copied, label))
        } catch (_: Exception) {
            context.copyToClipboard(label, url)
            onFeedbackMessage(context.getString(R.string.toast_link_copied, label))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
            title = { Text(stringResource(R.string.action_support_dev)) },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("support_screen_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = vaultColors.deepHero,
                    contentColor = Color.White,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(vaultColors.gold.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (donationState.supporterUnlocked) Icons.Filled.Verified else Icons.Filled.Coffee,
                                contentDescription = null,
                                tint = vaultColors.gold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (donationState.supporterUnlocked) R.string.support_hero_supporter
                                    else R.string.support_hero_title
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                            Text(
                                text = stringResource(R.string.support_hero_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.82f),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.support_vault_stats,
                                activeReceiptCount,
                                donationState.successfulOperationsCount,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = vaultColors.deepHeroAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Static Direct Donation Buttons (PayPal & Ko-fi via Intent.ACTION_VIEW)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { openDonationUrl(paypalUrl, paypalBrand) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("support_quick_paypal_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.support_btn_paypal), style = MaterialTheme.typography.titleSmall)
                }

                FilledTonalButton(
                    onClick = { openDonationUrl(kofiUrl, kofiBrand) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = vaultColors.goldContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("support_quick_kofi_button"),
                ) {
                    Icon(Icons.Filled.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.support_btn_kofi), style = MaterialTheme.typography.titleSmall)
                }
            }

            // CHANNEL 1: PayPal & Live QR Code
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
                    val supportChipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(stringResource(R.string.support_paypal_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.support_paypal_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DonationChannels.PAYPAL_PRESETS.forEach { tier ->
                            FilterChip(
                                selected = !showCustomInput && selectedPreset == tier,
                                onClick = {
                                    showCustomInput = false
                                    selectedPreset = tier
                                },
                                label = { Text(stringResource(R.string.support_tier_usd, tier), style = MonoChipStyle) },
                                colors = supportChipColors,
                                modifier = Modifier.testTag("support_paypal_tier_$tier"),
                            )
                        }
                        FilterChip(
                            selected = showCustomInput,
                            onClick = { showCustomInput = true },
                            label = { Text(stringResource(R.string.support_any_amount)) },
                            colors = supportChipColors,
                            modifier = Modifier.testTag("support_paypal_tier_custom"),
                        )
                    }

                    AnimatedVisibility(
                        visible = showCustomInput,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        OutlinedTextField(
                            value = customAmount,
                            onValueChange = { customAmount = it },
                            label = { Text(stringResource(R.string.support_custom_amount_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_paypal_custom_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        qrBitmap?.let { bmp ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .size(124.dp)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        RoundedCornerShape(14.dp),
                                    ),
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.support_paypal_title),
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = paypalUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Button(
                                onClick = { openDonationUrl(paypalUrl, paypalBrand) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("support_open_paypal_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.support_open_paypal))
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        context.copyToClipboard(paypalBrand, paypalUrl)
                                        onFeedbackMessage(context.getString(R.string.toast_link_copied, paypalBrand))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("support_copy_paypal_button"),
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.action_copy),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        context.sharePlainText(
                                            subject = context.getString(R.string.action_support_dev),
                                            text = paypalUrl,
                                            chooserTitle = context.getString(R.string.action_share),
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("support_share_paypal_button"),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.action_share),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // CHANNEL 2: Ko-fi Tip Jar
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = vaultColors.gold,
                        )
                        Column {
                            Text(stringResource(R.string.support_kofi_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.support_kofi_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { openDonationUrl(kofiUrl, kofiBrand) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("support_open_kofi_button"),
                        ) {
                            Icon(Icons.Filled.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.support_open_kofi))
                        }
                        OutlinedButton(
                            onClick = {
                                context.copyToClipboard(kofiBrand, kofiUrl)
                                onFeedbackMessage(context.getString(R.string.toast_link_copied, kofiBrand))
                            },
                            modifier = Modifier.testTag("support_copy_kofi_button"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                context.sharePlainText(
                                    subject = context.getString(R.string.action_support_dev),
                                    text = kofiUrl,
                                    chooserTitle = context.getString(R.string.action_share),
                                )
                            },
                            modifier = Modifier.testTag("support_share_kofi_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // CHANNEL 3: Google Play In-App Support (Activity-Scoped BillingManager)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(stringResource(R.string.support_play_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = stringResource(R.string.support_play_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (billingState is PlayBillingUiState.Unavailable || billingState is PlayBillingUiState.Error) {
                            IconButton(
                                onClick = { onRetryBilling(activity) },
                                modifier = Modifier.testTag("play_billing_retry_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_process))
                            }
                        }
                    }

                    when (billingState) {
                        is PlayBillingUiState.Idle,
                        is PlayBillingUiState.Connecting -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = stringResource(R.string.support_play_checking),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is PlayBillingUiState.Ready -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                billingState.products.forEach { product ->
                                    FilledTonalButton(
                                        onClick = { onLaunchPlayTip(activity, product) },
                                        modifier = Modifier.testTag("play_billing_tip_${product.productId}"),
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.support_product_price,
                                                product.title,
                                                product.formattedPrice,
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        is PlayBillingUiState.PurchaseSuccess -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = vaultColors.verified.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = stringResource(R.string.support_play_verified),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = vaultColors.verified,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        is PlayBillingUiState.Unavailable -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            ) {
                                Text(
                                    text = billingState.reason.ifBlank { stringResource(R.string.billing_session_required) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        is PlayBillingUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    text = billingState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Supporter Badge Activation Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = vaultColors.goldContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (donationState.supporterUnlocked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = vaultColors.gold,
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.support_badge_enabled),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.support_badge_thanks),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.support_honor_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.support_honor_sub),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { onConfirmSupporter(paypalKofiBrand) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_activate_badge_button"),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.support_activate_badge))
                        }
                    }
                }
            }
        }
    }
}
