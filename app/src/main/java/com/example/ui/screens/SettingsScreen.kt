package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.DonationEngagementState
import com.example.data.VaultSettingsState
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalVaultColors
import com.example.util.findActivity

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: VaultSettingsState,
    donationState: DonationEngagementState,
    queuedAiCount: Int,
    onEcoModeChange: (Boolean) -> Unit,
    onSimulateQuotaChange: (Boolean) -> Unit,
    onRetryQueuedAi: () -> Unit,
    onLeadDaysChange: (Int) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onExportCsv: ((android.net.Uri) -> Unit) -> Unit,
    onToastMessage: (String) -> Unit = {},
    onOpenSupportScreen: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onShareApp: () -> Unit,
    onRateApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vaultColors = LocalVaultColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        // Permanent Non-Intrusive Support Development Card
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (donationState.supporterUnlocked) Icons.Filled.Verified else Icons.Filled.Coffee,
                        contentDescription = null,
                        tint = vaultColors.gold,
                    )
                    Column {
                        Text(
                            text = stringResource(
                                if (donationState.supporterUnlocked) R.string.supporter_badge_label
                                else R.string.action_support_dev
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_support_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
                Button(
                    onClick = onOpenSupportScreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_support_button"),
                ) {
                    Text(stringResource(R.string.settings_support_cta))
                }
            }
        }

        // Smart Extraction Controls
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Eco, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.settings_ai_title), style = MaterialTheme.typography.titleMedium)
                }

                SettingToggleRow(
                    title = stringResource(R.string.settings_eco_title),
                    subtitle = stringResource(R.string.settings_eco_sub),
                    checked = settings.ecoModeOnDeviceFirst,
                    onCheckedChange = onEcoModeChange,
                    tag = "settings_eco_toggle",
                )

                if (BuildConfig.DEBUG) {
                    SettingToggleRow(
                        title = stringResource(R.string.settings_sim_quota_title),
                        subtitle = stringResource(R.string.settings_sim_quota_sub),
                        checked = settings.simulateQuotaExceeded,
                        onCheckedChange = onSimulateQuotaChange,
                        tag = "settings_simulate_quota_toggle",
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.settings_queued_count, queuedAiCount),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    OutlinedButton(
                        onClick = onRetryQueuedAi,
                        modifier = Modifier.testTag("settings_retry_queue_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_process))
                    }
                }
            }
        }

        // Alerts, Currency & Theme
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val segmentedColors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    inactiveContainerColor = MaterialTheme.colorScheme.surface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    inactiveBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.pref_alert_lead), style = MaterialTheme.typography.titleMedium)
                }
                val leadOptions = listOf(1, 3, 5, 7)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    leadOptions.forEachIndexed { index, days ->
                        SegmentedButton(
                            selected = settings.alertLeadDays == days,
                            onClick = { onLeadDaysChange(days) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = leadOptions.size),
                            colors = segmentedColors,
                            icon = {},
                        ) {
                            Text(
                                text = stringResource(R.string.chip_days, days),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Text(stringResource(R.string.pref_currency), style = MaterialTheme.typography.titleMedium)
                val currencyOptions = listOf("USD", "EUR", "GBP", "VND")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    currencyOptions.forEachIndexed { index, curr ->
                        SegmentedButton(
                            selected = settings.defaultCurrency == curr,
                            onClick = { onCurrencyChange(curr) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = currencyOptions.size),
                            colors = segmentedColors,
                            icon = {},
                        ) {
                            Text(
                                text = curr,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.titleMedium)
                val themeOptions = AppThemeMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeOptions.forEachIndexed { index, mode ->
                        val labelRes = when (mode) {
                            AppThemeMode.SYSTEM -> R.string.theme_system
                            AppThemeMode.LIGHT -> R.string.theme_light
                            AppThemeMode.DARK -> R.string.theme_dark
                        }
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size),
                            colors = segmentedColors,
                            icon = {},
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions: Share & Rate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onShareApp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_share_app_button"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_share_app))
            }
            OutlinedButton(
                onClick = onRateApp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_rate_app_button"),
            ) {
                Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_rate_app))
            }
        }

        // Export CSV & Welcome Tour
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    onExportCsv { uri ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.csv_export_title))
                        val activity = context.findActivity()
                        try {
                            if (activity != null) {
                                activity.startActivity(chooser)
                            } else {
                                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(chooser)
                            }
                        } catch (_: Exception) {
                            onToastMessage(context.getString(R.string.toast_export_failed))
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_csv_button"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_export_csv))
            }

            OutlinedButton(
                onClick = onReplayOnboarding,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_replay_onboarding_button"),
            ) {
                Icon(Icons.Filled.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_replay_tour))
            }
        }

        // Subtle version footer
        Text(
            text = stringResource(
                R.string.settings_version_footer,
                stringResource(R.string.app_name),
                BuildConfig.VERSION_NAME,
                stringResource(R.string.tagline),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
