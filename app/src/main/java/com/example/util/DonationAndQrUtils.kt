package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Context.copyToClipboard(label: String, text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Opens an external web/deep link safely using an active Activity context when available,
 * and falls back cleanly to copying the URL to clipboard if no browser/handler exists.
 * Returns true if launched directly, false if copied to clipboard as fallback.
 */
fun Context.openExternalUrlWithFallback(url: String, clipboardLabel: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val activity = findActivity()
    return try {
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            activity.startActivity(intent)
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }
        true
    } catch (_: ActivityNotFoundException) {
        copyToClipboard(clipboardLabel, url)
        false
    } catch (_: Exception) {
        copyToClipboard(clipboardLabel, url)
        false
    }
}

fun Context.sharePlainText(subject: String, text: String, chooserTitle: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, chooserTitle)
    val activity = findActivity()
    runCatching {
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            activity.startActivity(chooser)
        } else {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(chooser)
        }
    }.onFailure {
        copyToClipboard(subject, text)
    }
}
