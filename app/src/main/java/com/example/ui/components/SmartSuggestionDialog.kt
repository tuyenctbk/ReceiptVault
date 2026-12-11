package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engagement.AutoSuggestionPrompt
import com.example.util.findActivity
import com.example.util.sharePlainText

fun Context.openPlayStoreListing(): Boolean {
    val pkg = packageName
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/details?id=$pkg"),
    ).apply { addCategory(Intent.CATEGORY_BROWSABLE) }

    val activity = findActivity()
    return try {
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            activity.startActivity(marketIntent)
        } else {
            marketIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(marketIntent)
        }
        true
    } catch (_: ActivityNotFoundException) {
        runCatching {
            if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                activity.startActivity(webIntent)
            } else {
                webIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(webIntent)
            }
            true
        }.getOrDefault(false)
    } catch (_: Exception) {
        false
    }
}

fun Context.shareAppListing() {
    val storeUrl = "https://play.google.com/store/apps/details?id=$packageName"
    sharePlainText(
        subject = getString(R.string.share_app_subject),
        text = getString(R.string.share_app_message, storeUrl),
        chooserTitle = getString(R.string.action_share_app),
    )
}

@Composable
fun SmartSuggestionDialog(
    prompt: AutoSuggestionPrompt,
    onAccept: () -> Unit,
    onDismissLater: () -> Unit,
    onNeverAskAgain: () -> Unit,
) {
    val icon = when (prompt) {
        is AutoSuggestionPrompt.UpdateApp -> Icons.Filled.SystemUpdate
        is AutoSuggestionPrompt.RateApp -> Icons.Filled.Star
        is AutoSuggestionPrompt.ShareApp -> Icons.Filled.Share
    }

    val title = when (prompt) {
        is AutoSuggestionPrompt.UpdateApp -> stringResource(R.string.prompt_update_title)
        is AutoSuggestionPrompt.RateApp -> stringResource(R.string.prompt_rate_title)
        is AutoSuggestionPrompt.ShareApp -> stringResource(R.string.prompt_share_title)
    }

    val message = when (prompt) {
        is AutoSuggestionPrompt.UpdateApp -> stringResource(R.string.prompt_update_body, prompt.targetVersionName)
        is AutoSuggestionPrompt.RateApp -> stringResource(R.string.prompt_rate_body)
        is AutoSuggestionPrompt.ShareApp -> stringResource(R.string.prompt_share_body)
    }

    val acceptLabel = when (prompt) {
        is AutoSuggestionPrompt.UpdateApp -> stringResource(R.string.action_update)
        is AutoSuggestionPrompt.RateApp -> stringResource(R.string.action_rate)
        is AutoSuggestionPrompt.ShareApp -> stringResource(R.string.action_share)
    }

    AlertDialog(
        onDismissRequest = onDismissLater,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    TextButton(
                        onClick = onNeverAskAgain,
                        modifier = Modifier.testTag("prompt_never_ask_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_dont_ask_again),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.testTag("prompt_accept_button"),
            ) {
                Text(acceptLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissLater,
                modifier = Modifier.testTag("prompt_later_button"),
            ) {
                Text(stringResource(R.string.action_later))
            }
        },
    )
}
