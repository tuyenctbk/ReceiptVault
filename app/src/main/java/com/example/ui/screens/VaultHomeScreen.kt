package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ExtractionStatus
import com.example.data.ReceiptCategory
import com.example.data.ReceiptEntity
import com.example.ui.VaultDashboardUiState
import com.example.ui.VaultFilter
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.MonoAmountStyle
import com.example.ui.theme.MonoChipStyle
import com.example.util.VaultDate
import java.util.Locale

@Composable
fun VaultHomeScreen(
    uiState: VaultDashboardUiState,
    onSelectFilter: (VaultFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onReceiptClick: (String) -> Unit,
    onScanClick: () -> Unit,
    onOpenSupportHub: () -> Unit,
    onDismissHomeBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vaultColors = LocalVaultColors.current
    val today = uiState.todayEpochDay

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Editorial Vault Hero Card
        item(key = "hero_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(vaultColors.deepHero),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_vault_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.35f),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    vaultColors.deepHero.copy(alpha = 0.65f),
                                    vaultColors.deepHero.copy(alpha = 0.92f),
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                            Text(
                                text = stringResource(R.string.tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                        }

                        if (uiState.supporterUnlocked) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = vaultColors.gold.copy(alpha = 0.22f),
                                modifier = Modifier.testTag("header_supporter_badge"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Verified,
                                        contentDescription = stringResource(R.string.supporter_badge_label),
                                        tint = vaultColors.gold,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.supporter_short),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = vaultColors.gold,
                                    )
                                }
                            }
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.ic_receiptvault_emblem_1796569773399),
                                contentDescription = stringResource(R.string.cd_app_icon),
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .border(
                                        width = 1.dp,
                                        color = vaultColors.gold.copy(alpha = 0.42f),
                                        shape = RoundedCornerShape(13.dp),
                                    ),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val protectedFormatted = formatCompactHeroAmount(
                            amount = uiState.totalProtectedAmount,
                            currency = uiState.primaryCurrency,
                            otherCurrencyCount = uiState.otherCurrencyCount,
                        )
                        HeroMetricTile(
                            label = stringResource(R.string.metric_protected),
                            value = protectedFormatted,
                            accent = vaultColors.deepHeroAccent,
                            highlighted = uiState.selectedFilter == VaultFilter.ACTIVE,
                            onClick = { onSelectFilter(VaultFilter.ACTIVE) },
                            modifier = Modifier.weight(1.25f),
                        )
                        HeroMetricTile(
                            label = stringResource(R.string.metric_active),
                            value = "${uiState.activeCount}",
                            accent = Color.White,
                            highlighted = false,
                            onClick = { onSelectFilter(VaultFilter.ACTIVE) },
                            modifier = Modifier.weight(0.62f),
                        )
                        HeroMetricTile(
                            label = stringResource(R.string.metric_alerts),
                            value = "${uiState.urgentReturnCount}",
                            accent = if (uiState.urgentReturnCount > 0) vaultColors.gold else vaultColors.deepHeroAccent,
                            highlighted = uiState.urgentReturnCount > 0 || uiState.selectedFilter == VaultFilter.RETURN_SOON,
                            onClick = { onSelectFilter(VaultFilter.RETURN_SOON) },
                            modifier = Modifier.weight(0.68f),
                        )
                    }

                    AnimatedVisibility(visible = uiState.queuedAiCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.12f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HourglassTop,
                                    contentDescription = null,
                                    tint = vaultColors.deepHeroAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.status_queued_banner, uiState.queuedAiCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Satisfaction-Gated Compact Support Banner (only after 3+ ops, 3+ launches, 2+ days, 14d dismiss cooldown)
        if (uiState.showHomeDonationBanner && !uiState.supporterUnlocked) {
            item(key = "home_support_banner") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = vaultColors.goldContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("home_support_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Coffee,
                            contentDescription = null,
                            tint = vaultColors.gold,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.support_home_banner_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.support_home_banner_sub),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenSupportHub,
                            modifier = Modifier.testTag("home_support_open_button"),
                        ) {
                            Text(stringResource(R.string.action_support_short))
                        }
                        IconButton(
                            onClick = onDismissHomeBanner,
                            modifier = Modifier.testTag("home_support_dismiss_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                            )
                        }
                    }
                }
            }
        }

        // Search Bar
        item(key = "search_bar") {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("vault_search_input"),
            )
        }

        // Filter Chips
        item(key = "filter_chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(VaultFilter.entries) { filter ->
                    val selected = filter == uiState.selectedFilter
                    val count = when (filter) {
                        VaultFilter.ACTIVE -> uiState.activeCount
                        VaultFilter.RETURN_SOON -> uiState.returnSoonCount
                        VaultFilter.WARRANTIES -> uiState.warrantiesCount
                        VaultFilter.QUEUED -> uiState.queuedAiCount
                        VaultFilter.ARCHIVED -> uiState.archivedCount
                    }
                    val baseLabel = stringResource(filter.labelRes)
                    val chipLabel = if (count > 0) {
                        stringResource(R.string.filter_with_count, baseLabel, count)
                    } else {
                        baseLabel
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(chipLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        // Empty State or Receipt Cards
        if (uiState.filteredReceipts.isEmpty()) {
            item(key = "empty_state") {
                VaultEmptyStateCard(
                    hasAnyReceipts = uiState.receipts.isNotEmpty(),
                    onScanClick = onScanClick,
                )
            }
        } else {
            items(
                items = uiState.filteredReceipts,
                key = { it.id },
            ) { receipt ->
                ReceiptVaultCard(
                    receipt = receipt,
                    todayEpochDay = today,
                    onClick = { onReceiptClick(receipt.id) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(
                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        ),
                )
            }
        }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    accent: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = if (highlighted) 0.14f else 0.10f),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
                },
                label = "hero_metric_$label",
            ) { animatedValue ->
                val adaptiveStyle = if (animatedValue.length > 10) {
                    MonoAmountStyle.copy(fontSize = 14.sp, lineHeight = 18.sp)
                } else if (animatedValue.length > 8) {
                    MonoAmountStyle.copy(fontSize = 16.sp, lineHeight = 20.sp)
                } else {
                    MonoAmountStyle
                }
                Text(
                    text = animatedValue,
                    style = adaptiveStyle,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptVaultCard(
    receipt: ReceiptEntity,
    todayEpochDay: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vaultColors = LocalVaultColors.current
    val returnDaysLeft = receipt.returnDeadlineEpochDay?.let { it - todayEpochDay }
    val warrantyDaysLeft = receipt.warrantyEndEpochDay?.let { it - todayEpochDay }

    val urgencyColor = when {
        returnDaysLeft != null && returnDaysLeft in 0..3 -> vaultColors.urgent
        returnDaysLeft != null && returnDaysLeft in 4..7 -> vaultColors.warning
        receipt.parsedExtractionStatus == ExtractionStatus.QUEUED_FOR_AI -> vaultColors.queued
        returnDaysLeft != null && returnDaysLeft > 7 -> vaultColors.verified
        warrantyDaysLeft != null && warrantyDaysLeft >= 0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val returnBadgeColor = when {
        returnDaysLeft == null -> MaterialTheme.colorScheme.onSurfaceVariant
        returnDaysLeft < 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        returnDaysLeft <= 3 -> vaultColors.urgent
        returnDaysLeft <= 7 -> vaultColors.warning
        else -> vaultColors.verified
    }

    val scaleAlpha by animateFloatAsState(
        targetValue = if (receipt.archived) 0.72f else 1f,
        label = "archive_alpha",
    )

    val isUrgentReturn = returnDaysLeft != null && returnDaysLeft in 0..3
    val pulseAlpha = if (isUrgentReturn) {
        val pulse = rememberInfiniteTransition(label = "urgent_pulse")
        pulse.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "urgent_alpha",
        ).value
    } else {
        1f
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "receipt_card_press_scale",
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(pressScale)
            .alpha(scaleAlpha)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .testTag("receipt_card_${receipt.id}"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isUrgentReturn) 1.2.dp else 1.dp,
            color = if (isUrgentReturn) {
                vaultColors.urgent.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
            },
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left Vertical Urgency Indicator Pill
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(urgencyColor.copy(alpha = pulseAlpha))
            )

            // Receipt Photo Thumbnail or Category Icon Badge
            if (receipt.imageUri.isNotBlank()) {
                AsyncImage(
                    model = Uri.parse(receipt.imageUri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(12.dp),
                        ),
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = categoryIcon(receipt.parsedCategory),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = receipt.storeName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatCurrencyAmount(receipt.totalAmount, receipt.currency),
                        style = MonoAmountStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Text(
                    text = receipt.itemTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (returnDaysLeft != null) {
                        val returnLabel = when {
                            returnDaysLeft < 0 -> stringResource(R.string.return_closed)
                            returnDaysLeft == 0L -> stringResource(R.string.return_today)
                            else -> stringResource(R.string.return_days_short, returnDaysLeft)
                        }
                        StatusMiniBadge(
                            icon = Icons.Filled.Schedule,
                            text = returnLabel,
                            color = returnBadgeColor,
                            verified = receipt.returnDateVerified,
                        )
                    }

                    if (warrantyDaysLeft != null && warrantyDaysLeft >= 0) {
                        val wText = if (warrantyDaysLeft > 60) {
                            stringResource(R.string.warranty_months_short, warrantyDaysLeft / 30)
                        } else {
                            stringResource(R.string.warranty_days_short, warrantyDaysLeft)
                        }
                        StatusMiniBadge(
                            icon = Icons.Filled.Shield,
                            text = wText,
                            color = MaterialTheme.colorScheme.primary,
                            verified = receipt.warrantyDateVerified,
                        )
                    }
                }

                if (receipt.parsedExtractionStatus == ExtractionStatus.QUEUED_FOR_AI) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HourglassTop,
                            contentDescription = null,
                            tint = vaultColors.queued,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.status_saved_locally_queued),
                            style = MaterialTheme.typography.bodySmall,
                            color = vaultColors.queued,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        val engineLabel = receipt.extractionEngineUsed.ifBlank {
                            stringResource(receipt.parsedExtractionStatus.labelRes)
                        }
                        Text(
                            text = stringResource(
                                R.string.receipt_engine_date_sep,
                                engineLabel,
                                VaultDate.formatShort(receipt.purchaseDateEpochDay),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMiniBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color,
    verified: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MonoChipStyle,
                color = color,
            )
            if (verified) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = stringResource(R.string.status_verified),
                    tint = color,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun VaultEmptyStateCard(
    hasAnyReceipts: Boolean,
    onScanClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF6F3EC),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_vault_empty),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = stringResource(
                    if (hasAnyReceipts) R.string.empty_no_match_title else R.string.empty_vault_title
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(
                    if (hasAnyReceipts) R.string.empty_no_match_body else R.string.empty_vault_body
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!hasAnyReceipts) {
                Button(
                    onClick = onScanClick,
                    modifier = Modifier.testTag("empty_state_scan_button"),
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_scan_receipt))
                }
            }
        }
    }
}

fun formatCurrencyAmount(amount: Double, currency: String): String {
    val symbol = when (currency.uppercase(Locale.US)) {
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "VND" -> "₫"
        else -> "$currency "
    }
    return if (currency.equals("VND", ignoreCase = true)) {
        "$symbol${String.format(Locale.US, "%,d", amount.toLong())}"
    } else {
        "$symbol${String.format(Locale.US, "%,.2f", amount)}"
    }
}

private fun formatCompactHeroAmount(
    amount: Double,
    currency: String,
    otherCurrencyCount: Int,
): String {
    val base = if (currency.equals("VND", ignoreCase = true) && amount >= 1_000_000.0) {
        "₫${String.format(Locale.US, "%.1fM", amount / 1_000_000.0)}"
    } else if (amount >= 100_000.0) {
        val sym = when (currency.uppercase(Locale.US)) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "VND" -> "₫"
            else -> "$currency "
        }
        "$sym${String.format(Locale.US, "%.1fk", amount / 1_000.0)}"
    } else {
        formatCurrencyAmount(amount, currency)
    }
    return if (otherCurrencyCount > 0) "$base +$otherCurrencyCount" else base
}

private fun categoryIcon(category: ReceiptCategory): androidx.compose.ui.graphics.vector.ImageVector =
    when (category) {
        ReceiptCategory.ELECTRONICS -> Icons.Filled.Devices
        ReceiptCategory.APPLIANCES -> Icons.Filled.Kitchen
        ReceiptCategory.COMPUTING -> Icons.Filled.LaptopMac
        ReceiptCategory.AUDIO -> Icons.Filled.Headphones
        ReceiptCategory.HOME -> Icons.Filled.Chair
        ReceiptCategory.APPAREL -> Icons.Filled.Checkroom
        ReceiptCategory.TOOLS -> Icons.Filled.Build
        ReceiptCategory.HEALTH_FSA -> Icons.Filled.MedicalServices
        ReceiptCategory.GENERAL -> Icons.AutoMirrored.Filled.ReceiptLong
    }
