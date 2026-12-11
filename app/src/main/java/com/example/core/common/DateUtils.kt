package com.example.core.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * API 24-safe ISO-8601 date utility ("yyyy-MM-dd") avoiding java.time NewApi issues on pre-API 26.
 */
object DateUtils {
    private fun utcFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun todayPlusDaysIso(days: Int): String = addDays(todayIso(), days)

    fun parseEpochDay(iso: String): Long? {
        val date = runCatching { utcFormat().parse(iso.trim()) }.getOrNull() ?: return null
        return date.time / 86_400_000L
    }

    fun addDays(iso: String, days: Int): String {
        val parsed = runCatching { utcFormat().parse(iso.trim()) }.getOrNull()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            if (parsed != null) time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, days)
        }
        return utcFormat().format(cal.time)
    }

    fun daysBetweenInclusive(startIso: String, endIso: String): Int {
        val s = parseEpochDay(startIso) ?: return 1
        val e = parseEpochDay(endIso) ?: return 1
        return ((e - s).toInt() + 1).coerceIn(1, 30)
    }

    fun isBefore(firstIso: String, secondIso: String): Boolean {
        val a = parseEpochDay(firstIso) ?: return false
        val b = parseEpochDay(secondIso) ?: return false
        return a < b
    }

    fun isAfter(firstIso: String, secondIso: String): Boolean {
        val a = parseEpochDay(firstIso) ?: return false
        val b = parseEpochDay(secondIso) ?: return false
        return a > b
    }
}
