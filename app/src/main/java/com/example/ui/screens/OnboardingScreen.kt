package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.MonoChipStyle
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class OnboardingFeaturePill(
    val icon: ImageVector,
    @StringRes val labelRes: Int,
)

private data class OnboardingPageSpec(
    @StringRes val eyebrowRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    @DrawableRes val illustrationRes: Int,
    val features: List<OnboardingFeaturePill>,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    selectedCurrency: String,
    selectedLeadDays: Int,
    onCurrencySelected: (String) -> Unit,
    onLeadDaysSelected: (Int) -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vaultColors = LocalVaultColors.current
    val scope = rememberCoroutineScope()

    val pages = remember {
        listOf(
            OnboardingPageSpec(
                eyebrowRes = R.string.onboard_1_eyebrow,
                titleRes = R.string.onboard_1_title,
                subtitleRes = R.string.onboard_1_sub,
                illustrationRes = R.drawable.img_onboard_scan_1796569775043,
                features = listOf(
                    OnboardingFeaturePill(Icons.Filled.DocumentScanner, R.string.onboard_1_feat_1),
                    OnboardingFeaturePill(Icons.Filled.AutoAwesome, R.string.onboard_1_feat_2),
                    OnboardingFeaturePill(Icons.Filled.VerifiedUser, R.string.onboard_1_feat_3),
                ),
            ),
            OnboardingPageSpec(
                eyebrowRes = R.string.onboard_2_eyebrow,
                titleRes = R.string.onboard_2_title,
                subtitleRes = R.string.onboard_2_sub,
                illustrationRes = R.drawable.img_onboard_deadlines_1796569775935,
                features = listOf(
                    OnboardingFeaturePill(Icons.Filled.NotificationsActive, R.string.onboard_2_feat_1),
                    OnboardingFeaturePill(Icons.Filled.CalendarMonth, R.string.onboard_2_feat_2),
                    OnboardingFeaturePill(Icons.Filled.Shield, R.string.onboard_2_feat_3),
                ),
            ),
            OnboardingPageSpec(
                eyebrowRes = R.string.onboard_3_eyebrow,
                titleRes = R.string.onboard_3_title,
                subtitleRes = R.string.onboard_3_sub,
                illustrationRes = R.drawable.img_onboard_offline_1796569776201,
                features = listOf(
                    OnboardingFeaturePill(Icons.Filled.Lock, R.string.onboard_3_feat_1),
                    OnboardingFeaturePill(Icons.Filled.Email, R.string.onboard_3_feat_2),
                    OnboardingFeaturePill(Icons.Filled.Download, R.string.onboard_3_feat_3),
                ),
            ),
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val isLastPage = pagerState.currentPage == pages.lastIndex

    // Ambient breathing halo for editorial depth
    val ambientTransition = rememberInfiniteTransition(label = "onboarding_ambient")
    val haloScale by ambientTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "halo_scale",
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val goldColor = vaultColors.gold
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Subtle atmospheric background rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val shiftX = (pagerState.currentPage + pagerState.currentPageOffsetFraction) * size.width * 0.14f
            val center = Offset(size.width * 0.5f - shiftX * 0.35f, size.height * 0.27f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = size.minDimension * 0.72f * haloScale,
                ),
                radius = size.minDimension * 0.72f * haloScale,
                center = center,
            )
            drawCircle(
                color = goldColor.copy(alpha = 0.10f),
                radius = size.minDimension * 0.44f * haloScale,
                center = center,
                style = Stroke(width = 1.25.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar with brand pill + Skip button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_receiptvault_emblem_1796569773399),
                        contentDescription = stringResource(R.string.cd_app_icon),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (!isLastPage) {
                    TextButton(
                        onClick = onComplete,
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(stringResource(R.string.onboard_skip))
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.onboard_step_counter, pages.size, pages.size),
                            style = MonoChipStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Swipeable Editorial Pager
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                pageSpacing = 16.dp,
                modifier = Modifier.weight(1f),
            ) { pageIndex ->
                val spec = pages[pageIndex]
                val pageOffset = ((pagerState.currentPage - pageIndex) +
                    pagerState.currentPageOffsetFraction).absoluteValue
                val isPrefsPage = pageIndex == pages.lastIndex

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (isPrefsPage) {
                        Arrangement.spacedBy(12.dp)
                    } else {
                        Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
                    },
                ) {
                    // Parallax Framed Illustration Card
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isPrefsPage) 168.dp else 284.dp)
                            .graphicsLayer {
                                val scale = lerp(0.92f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                                scaleX = scale
                                scaleY = scale
                                alpha = lerp(0.55f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                            }
                            .border(
                                width = 1.dp,
                                color = vaultColors.gold.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(28.dp),
                            ),
                    ) {
                        Image(
                            painter = painterResource(id = spec.illustrationRes),
                            contentDescription = stringResource(spec.titleRes),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Editorial Eyebrow + Headline + Subtitle
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 6.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = vaultColors.goldContainer,
                        ) {
                            Text(
                                text = stringResource(spec.eyebrowRes),
                                style = MonoChipStyle,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }

                        Text(
                            text = stringResource(spec.titleRes),
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                        )

                        Text(
                            text = stringResource(spec.subtitleRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // Feature Highlight Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        spec.features.forEach { feat ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    RoundedCornerShape(14.dp),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = feat.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(feat.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    // Page 3 Quick Personalization Card
                    if (pageIndex == pages.lastIndex) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    RoundedCornerShape(20.dp),
                                ),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.onboard_prefs_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.pref_currency),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val segmentedColors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                    inactiveContainerColor = MaterialTheme.colorScheme.surface,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    inactiveBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                )
                                val currencies = listOf("USD", "EUR", "GBP", "VND")
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    currencies.forEachIndexed { index, curr ->
                                        SegmentedButton(
                                            selected = selectedCurrency == curr,
                                            onClick = { onCurrencySelected(curr) },
                                            shape = SegmentedButtonDefaults.itemShape(index = index, count = currencies.size),
                                            colors = segmentedColors,
                                            icon = {},
                                            modifier = Modifier.testTag("onboarding_currency_$curr"),
                                        ) {
                                            Text(curr, style = MonoChipStyle)
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.pref_alert_lead),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val leadOptions = listOf(1, 3, 5, 7)
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    leadOptions.forEachIndexed { index, days ->
                                        SegmentedButton(
                                            selected = selectedLeadDays == days,
                                            onClick = { onLeadDaysSelected(days) },
                                            shape = SegmentedButtonDefaults.itemShape(index = index, count = leadOptions.size),
                                            colors = segmentedColors,
                                            icon = {},
                                            modifier = Modifier.testTag("onboarding_lead_${days}d"),
                                        ) {
                                            Text(stringResource(R.string.chip_days, days), style = MonoChipStyle)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Controls & Animated Expanding Pill Indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pages.size) { index ->
                        val active = pagerState.currentPage == index
                        val pillWidth by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "indicator_width_$index",
                        )
                        val pillColor by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            },
                            label = "indicator_color_$index",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(pillColor),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.currentPage > 0) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .testTag("onboarding_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_prev_slide),
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastPage) {
                                onComplete()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag(if (isLastPage) "onboarding_finish_button" else "onboarding_next_button"),
                    ) {
                        AnimatedContent(
                            targetState = isLastPage,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically { it / 3 })
                                    .togetherWith(fadeOut(tween(140)))
                            },
                            label = "onboarding_cta_label",
                        ) { finalStep ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (finalStep) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text(stringResource(R.string.onboard_enter_vault), style = MaterialTheme.typography.titleMedium)
                                } else {
                                    Text(stringResource(R.string.onboard_continue), style = MaterialTheme.typography.titleMedium)
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
