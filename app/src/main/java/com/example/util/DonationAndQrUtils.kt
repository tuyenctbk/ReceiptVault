package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Locale

object DonationChannels {
    const val PAYPAL_USERNAME = "receiptvault"
    const val KOFI_USERNAME = "receiptvault"
    const val KOFI_URL = "https://ko-fi.com/$KOFI_USERNAME"
    val PAYPAL_PRESETS = listOf("3", "5", "10")

    fun sanitizeAmount(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace("$", "").replace(",", ".")
        val parsed = cleaned.toDoubleOrNull()?.takeIf { it > 0.0 && it <= 10_000.0 } ?: return null
        return if (parsed % 1.0 == 0.0) {
            parsed.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", parsed)
        }
    }

    fun buildPayPalUrl(
        amountRaw: String? = null,
        username: String = PAYPAL_USERNAME,
    ): String {
        val cleanUser = username.trim().ifBlank { PAYPAL_USERNAME }
        val amount = sanitizeAmount(amountRaw)
        return if (amount == null) {
            "https://paypal.me/$cleanUser"
        } else {
            "https://paypal.me/$cleanUser/${amount}USD"
        }
    }

    fun buildKoFiUrl(username: String = KOFI_USERNAME): String {
        val cleanUser = username.trim().ifBlank { KOFI_USERNAME }
        return "https://ko-fi.com/$cleanUser"
    }
}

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

object QrCodeGenerator {
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.parseColor("#0B342E"),
        backgroundColor: Int = Color.WHITE,
    ): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }
}
