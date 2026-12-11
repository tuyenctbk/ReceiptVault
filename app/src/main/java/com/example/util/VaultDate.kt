package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * API-24-compatible date & epoch-day helpers (avoids java.time API 26 requirement)
 * with strict calendar validation and ThreadLocal date formatters for smooth LazyColumn scrolling.
 */
object VaultDate {
    private val utcTz: TimeZone = TimeZone.getTimeZone("UTC")
    private val isoRegex = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")

    private val isoFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utcTz }
    }

    private val shortFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MMM d, yyyy", Locale.US).apply { timeZone = utcTz }
    }

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return toEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun toEpochDay(year: Int, month1To12: Int, dayOfMonth: Int): Long {
        val cal = Calendar.getInstance(utcTz).apply {
            clear()
            set(year, month1To12 - 1, dayOfMonth, 0, 0, 0)
        }
        return TimeUnit.MILLISECONDS.toDays(cal.timeInMillis)
    }

    fun parseIsoToEpochDay(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val match = isoRegex.find(iso.trim()) ?: return null
        val y = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        val d = match.groupValues[3].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return runCatching {
            val cal = Calendar.getInstance(utcTz).apply {
                isLenient = false
                clear()
                set(y, m - 1, d, 0, 0, 0)
            }
            TimeUnit.MILLISECONDS.toDays(cal.timeInMillis)
        }.getOrNull()
    }

    fun plusDays(epochDay: Long, days: Int): Long = epochDay + days.toLong()

    fun plusMonths(epochDay: Long, months: Int): Long {
        val cal = Calendar.getInstance(utcTz).apply {
            timeInMillis = TimeUnit.DAYS.toMillis(epochDay)
            add(Calendar.MONTH, months)
        }
        return TimeUnit.MILLISECONDS.toDays(cal.timeInMillis)
    }

    fun plusYears(epochDay: Long, years: Int): Long = plusMonths(epochDay, years * 12)

    fun formatIso(epochDay: Long): String {
        val millis = TimeUnit.DAYS.toMillis(epochDay)
        return isoFormatter.get()!!.format(Date(millis))
    }

    fun formatShort(epochDay: Long): String {
        val millis = TimeUnit.DAYS.toMillis(epochDay)
        return shortFormatter.get()!!.format(Date(millis))
    }

    fun epochDayToLocal9AmMillis(epochDay: Long): Long {
        val calUtc = Calendar.getInstance(utcTz).apply {
            timeInMillis = TimeUnit.DAYS.toMillis(epochDay)
        }
        val local = Calendar.getInstance().apply {
            clear()
            set(
                calUtc.get(Calendar.YEAR),
                calUtc.get(Calendar.MONTH),
                calUtc.get(Calendar.DAY_OF_MONTH),
                9,
                0,
                0,
            )
        }
        return local.timeInMillis
    }

    fun epochDayToUtcMillis(epochDay: Long): Long = TimeUnit.DAYS.toMillis(epochDay)

    fun utcMillisToEpochDay(utcMillis: Long): Long = TimeUnit.MILLISECONDS.toDays(utcMillis)
}
