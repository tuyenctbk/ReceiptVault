package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.ai.AiExtractionOutcome
import com.example.ai.GeminiReceiptExtractor
import com.example.ai.OnDeviceOcrEngine
import com.example.data.ExtractionStatus
import com.example.data.ReceiptEntity
import com.example.data.VaultDatabase
import com.example.data.VaultPreferences
import com.example.util.VaultDate
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

object VaultNotificationHelper {
    const val CHANNEL_DEADLINES = "vault_deadlines"
    const val CHANNEL_AI_QUEUE = "vault_ai_queue"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val deadlineChannel = NotificationChannel(
                CHANNEL_DEADLINES,
                context.getString(R.string.notification_channel_deadlines_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_deadlines_desc)
            }
            val aiChannel = NotificationChannel(
                CHANNEL_AI_QUEUE,
                context.getString(R.string.notification_channel_ai_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notification_channel_ai_desc)
            }
            manager.createNotificationChannel(deadlineChannel)
            manager.createNotificationChannel(aiChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        receiptId: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (receiptId != null) putExtra("open_receipt_id", receiptId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_receipt_shield)
            .setColor(0xFF0F766E.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (channelId == CHANNEL_DEADLINES) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_LOW
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and notify
        }
    }

    fun buildGoogleCalendarIntent(context: Context, receipt: ReceiptEntity, leadDays: Int): Intent? {
        val targetEpochDay = receipt.returnDeadlineEpochDay ?: receipt.warrantyEndEpochDay ?: return null
        val isReturn = receipt.returnDeadlineEpochDay != null
        val deadlineDate = VaultDate.formatIso(targetEpochDay)
        val reminderEpochDay = VaultDate.plusDays(targetEpochDay, -leadDays).let {
            val today = VaultDate.todayEpochDay()
            if (it < today) targetEpochDay else it
        }
        val startMillis = VaultDate.epochDayToLocal9AmMillis(reminderEpochDay)
        val endMillis = startMillis + TimeUnit.MINUTES.toMillis(30)

        val title = if (isReturn) {
            context.getString(R.string.calendar_return_title, receipt.itemTitle, receipt.storeName)
        } else {
            context.getString(R.string.calendar_warranty_title, receipt.itemTitle, receipt.storeName)
        }
        val desc = buildString {
            appendLine("${receipt.currency} ${String.format(Locale.US, "%.2f", receipt.totalAmount)} • $deadlineDate")
            if (receipt.serialNumber.isNotBlank()) appendLine(context.getString(R.string.detail_serial_line, receipt.serialNumber))
            append(context.getString(R.string.app_name))
        }

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, desc)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
    }
}

class AiPolishWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = VaultPreferences(applicationContext)
        val settings = prefs.getSettingsSnapshot()
        if (BuildConfig.DEBUG && settings.simulateQuotaExceeded) {
            return Result.retry()
        }

        val dao = VaultDatabase.getInstance(applicationContext).receiptDao()
        val queued = dao.getQueuedReceiptsForAi()
        if (queued.isEmpty()) return Result.success()

        // Randomized jitter prevents thundering-herd API spikes when quota resets
        delay(Random.nextLong(250L, 1200L))

        val extractor = GeminiReceiptExtractor(applicationContext)
        val defaultStore = applicationContext.getString(R.string.default_store_name)
        val defaultItem = applicationContext.getString(R.string.default_item_title)
        val ocrEngine = OnDeviceOcrEngine(applicationContext)
        var anyNeedsRetry = false
        var polishedCount = 0

        for (receipt in queued) {
            val bitmap = ocrEngine.loadBitmapForAi(receipt.imageUri)
            val outcome = extractor.extractStructured(
                ocrText = receipt.rawOcrText,
                qrPayload = receipt.qrPayload,
                bitmap = bitmap,
                simulateQuotaExceeded = false,
            )
            bitmap?.recycle()

            when (outcome) {
                is AiExtractionOutcome.Success -> {
                    val latest = dao.getReceiptById(receipt.id) ?: continue
                    if (latest.archived) continue
                    val res = outcome.result
                    val purchaseDay = VaultDate.parseIsoToEpochDay(res.purchaseDateIso)
                        ?: latest.purchaseDateEpochDay

                    val returnDay = if (latest.returnDateVerified && latest.returnDeadlineEpochDay != null) {
                        latest.returnDeadlineEpochDay
                    } else {
                        res.returnDaysFromPurchase?.let { VaultDate.plusDays(purchaseDay, it) }
                            ?: latest.returnDeadlineEpochDay
                    }

                    val warrantyDay = if (latest.warrantyDateVerified && latest.warrantyEndEpochDay != null) {
                        latest.warrantyEndEpochDay
                    } else {
                        res.warrantyMonthsFromPurchase?.takeIf { it > 0 }?.let { VaultDate.plusMonths(purchaseDay, it) }
                            ?: latest.warrantyEndEpochDay
                    }

                    val mergedAmount = if (latest.totalAmount > 0.0) {
                        latest.totalAmount
                    } else if (res.totalAmount > 0.0) {
                        res.totalAmount
                    } else {
                        0.0
                    }

                    val fallbackCategoryItem = applicationContext.getString(
                        R.string.default_category_purchase,
                        applicationContext.getString(latest.parsedCategory.labelRes),
                    )
                    dao.upsertReceipt(
                        latest.copy(
                            storeName = if (latest.storeName.isNotBlank() && latest.storeName != defaultStore) latest.storeName else res.storeName,
                            itemTitle = if (latest.itemTitle.isNotBlank() && latest.itemTitle != defaultItem && latest.itemTitle != fallbackCategoryItem) latest.itemTitle else res.itemTitle,
                            category = res.category.name,
                            totalAmount = mergedAmount,
                            currency = res.currency.ifBlank { latest.currency },
                            purchaseDateEpochDay = purchaseDay,
                            returnDeadlineEpochDay = returnDay,
                            returnDateVerified = latest.returnDateVerified || res.returnDateExplicitlyPrinted,
                            warrantyEndEpochDay = warrantyDay,
                            warrantyDateVerified = latest.warrantyDateVerified || res.warrantyDateExplicitlyPrinted,
                            serialNumber = latest.serialNumber.ifBlank { res.serialNumber },
                            notes = if (latest.notes.isBlank()) res.policySummary else latest.notes,
                            extractionStatus = ExtractionStatus.AI_VERIFIED.name,
                            extractionEngineUsed = res.modelUsed,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    polishedCount++
                }
                is AiExtractionOutcome.QuotaOrTransientExhausted -> {
                    val latest = dao.getReceiptById(receipt.id) ?: continue
                    if (latest.archived) continue
                    val nextRetries = latest.aiRetryCount + 1
                    if (nextRetries >= 5) {
                        dao.upsertReceipt(
                            latest.copy(
                                aiRetryCount = nextRetries,
                                extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                                extractionEngineUsed = applicationContext.getString(R.string.engine_ocr_max_retries),
                                updatedAtMillis = System.currentTimeMillis(),
                            )
                        )
                    } else {
                        dao.upsertReceipt(latest.copy(aiRetryCount = nextRetries))
                        anyNeedsRetry = true
                    }
                }
                is AiExtractionOutcome.FatalError -> {
                    val latest = dao.getReceiptById(receipt.id) ?: continue
                    if (latest.archived) continue
                    dao.upsertReceipt(
                        latest.copy(
                            extractionStatus = ExtractionStatus.LOCAL_FAST_PATH.name,
                            extractionEngineUsed = applicationContext.getString(R.string.engine_ocr_fallback),
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                }
            }
        }

        if (polishedCount > 0) {
            VaultNotificationHelper.postNotification(
                context = applicationContext,
                channelId = VaultNotificationHelper.CHANNEL_AI_QUEUE,
                notificationId = 4101,
                title = applicationContext.getString(R.string.notif_ai_done_title),
                body = applicationContext.getString(R.string.notif_ai_done_body, polishedCount),
            )
        }

        return if (anyNeedsRetry) Result.retry() else Result.success()
    }
}

class DeadlineAlertWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = VaultPreferences(applicationContext)
        val settings = prefs.getSettingsSnapshot()
        val leadDays = settings.alertLeadDays.toLong()
        val today = VaultDate.todayEpochDay()
        val alertDedupPrefs = applicationContext.getSharedPreferences("vault_alert_dedup", Context.MODE_PRIVATE)
        // Prune dedup entries older than 7 days to keep SharedPreferences bounded
        val staleKeys = alertDedupPrefs.all.keys.filter { key ->
            val daySuffix = key.substringAfterLast('_').toLongOrNull()
            daySuffix != null && daySuffix < today - 7L
        }
        if (staleKeys.isNotEmpty()) {
            alertDedupPrefs.edit().apply {
                staleKeys.forEach { remove(it) }
            }.apply()
        }
        val receipts = VaultDatabase.getInstance(applicationContext).receiptDao().getActiveAlertReceipts()

        receipts.forEach { receipt ->
            val amountFormatted = "${receipt.currency} ${String.format(Locale.US, "%.2f", receipt.totalAmount)}"
            val returnDay = receipt.returnDeadlineEpochDay
            if (returnDay != null) {
                val daysLeft = returnDay - today
                val dedupKey = "ret_${receipt.id}_$today"
                if (daysLeft in 0..leadDays && !alertDedupPrefs.getBoolean(dedupKey, false)) {
                    val title = if (daysLeft == 0L) {
                        applicationContext.getString(R.string.notif_return_today, receipt.itemTitle)
                    } else {
                        applicationContext.getString(R.string.notif_return_days, daysLeft, receipt.itemTitle)
                    }
                    VaultNotificationHelper.postNotification(
                        context = applicationContext,
                        channelId = VaultNotificationHelper.CHANNEL_DEADLINES,
                        notificationId = receipt.id.hashCode(),
                        title = title,
                        body = applicationContext.getString(R.string.notif_return_body, receipt.storeName, amountFormatted),
                        receiptId = receipt.id,
                    )
                    alertDedupPrefs.edit().putBoolean(dedupKey, true).apply()
                }
            }

            val warrantyDay = receipt.warrantyEndEpochDay
            if (warrantyDay != null) {
                val wDaysLeft = warrantyDay - today
                val wDedupKey = "war_${receipt.id}_$today"
                if (wDaysLeft in 0..leadDays && !alertDedupPrefs.getBoolean(wDedupKey, false)) {
                    val title = applicationContext.getString(
                        R.string.calendar_warranty_title,
                        receipt.itemTitle,
                        receipt.storeName,
                    )
                    VaultNotificationHelper.postNotification(
                        context = applicationContext,
                        channelId = VaultNotificationHelper.CHANNEL_DEADLINES,
                        notificationId = (receipt.id + "_warranty").hashCode(),
                        title = title,
                        body = applicationContext.getString(R.string.notif_return_body, receipt.storeName, amountFormatted),
                        receiptId = receipt.id,
                    )
                    alertDedupPrefs.edit().putBoolean(wDedupKey, true).apply()
                }
            }
        }
        return Result.success()
    }
}

object ReceiptWorkScheduler {
    private const val WORK_AI_POLISH = "receipt_ai_polish_queue"
    private const val WORK_DEADLINE_PERIODIC = "receipt_deadline_daily"

    fun enqueueAiPolish(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<AiPolishWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_AI_POLISH,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun scheduleDailyDeadlineCheck(context: Context) {
        val request = PeriodicWorkRequestBuilder<DeadlineAlertWorker>(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_DEADLINE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun runImmediateDeadlineCheck(context: Context) {
        val request = OneTimeWorkRequestBuilder<DeadlineAlertWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
