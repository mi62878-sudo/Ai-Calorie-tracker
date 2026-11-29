package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private const val ISO_PATTERN = "yyyy-MM-dd"

    fun todayIso(): String = formatIso(Date())

    fun formatIso(date: Date): String {
        val sdf = SimpleDateFormat(ISO_PATTERN, Locale.US)
        return sdf.format(date)
    }

    fun shiftIsoDate(isoDate: String, deltaDays: Int): String {
        val sdf = SimpleDateFormat(ISO_PATTERN, Locale.US)
        val parsed = runCatching { sdf.parse(isoDate) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply {
            time = parsed
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return sdf.format(cal.time)
    }

    fun formatDisplayDate(isoDate: String): String {
        val today = todayIso()
        val yesterday = shiftIsoDate(today, -1)
        return when (isoDate) {
            today -> "Today"
            yesterday -> "Yesterday"
            else -> {
                val parser = SimpleDateFormat(ISO_PATTERN, Locale.US)
                val formatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                val parsed = runCatching { parser.parse(isoDate) }.getOrNull()
                if (parsed != null) formatter.format(parsed) else isoDate
            }
        }
    }

    fun formatShortWeekday(isoDate: String): String {
        val parser = SimpleDateFormat(ISO_PATTERN, Locale.US)
        val formatter = SimpleDateFormat("EEE", Locale.getDefault())
        val parsed = runCatching { parser.parse(isoDate) }.getOrNull()
        return if (parsed != null) formatter.format(parsed) else isoDate.takeLast(2)
    }

    fun lastNDaysIso(days: Int, anchorIso: String = todayIso()): List<String> {
        return (-(days - 1)..0).map { offset -> shiftIsoDate(anchorIso, offset) }
    }
}
