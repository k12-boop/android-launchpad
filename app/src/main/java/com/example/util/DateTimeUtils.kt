package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import com.example.data.model.EventOccurrence
import com.example.data.model.EventRepeatFrequency
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class CountdownStatus(
    val state: String, // "live", "soon", "upcoming"
    val label: String,
)

object DateTimeUtils {
    private val shortDateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val dateTimeFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
    private val timeOnlyFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val cardDateFmt = DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault())
    private val weekdayFullFmt = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())
    private val monthFullFmt = DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())
    private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    private val dayFullHeaderFmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault())
    private val shortDateWithYearFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

    fun parseIsoToZoned(iso: String?): ZonedDateTime? {
        if (iso.isNullOrBlank()) return null
        return try {
            Instant.parse(iso.trim()).atZone(ZoneId.systemDefault())
        } catch (_: Exception) {
            try {
                ZonedDateTime.parse(iso.trim()).withZoneSameInstant(ZoneId.systemDefault())
            } catch (_: Exception) {
                try {
                    LocalDateTime.parse(iso.trim()).atZone(ZoneId.systemDefault())
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    fun parseIsoToMillis(iso: String?): Long? = parseIsoToZoned(iso)?.toInstant()?.toEpochMilli()

    fun isSameLocalDay(iso: String?, refDate: LocalDate = LocalDate.now()): Boolean {
        val zdt = parseIsoToZoned(iso) ?: return false
        return zdt.toLocalDate() == refDate
    }

    fun toLocalDateKey(iso: String?): String? {
        val zdt = parseIsoToZoned(iso) ?: return null
        return zdt.toLocalDate().toString()
    }

    fun formatShortDueDate(iso: String?): String {
        val zdt = parseIsoToZoned(iso) ?: return "No due date"
        return zdt.format(shortDateFmt)
    }

    fun formatDueDateTime(iso: String?): String {
        val zdt = parseIsoToZoned(iso) ?: return "No due date"
        return zdt.format(dateTimeFmt)
    }

    fun formatTimeOnly(iso: String?): String? {
        val zdt = parseIsoToZoned(iso) ?: return null
        return zdt.format(timeOnlyFmt)
    }

    fun formatCardTimestamp(iso: String?): String {
        val zdt = parseIsoToZoned(iso) ?: return "DATE TBA"
        return "${zdt.format(cardDateFmt).uppercase()}, ${zdt.format(timeOnlyFmt).uppercase()}"
    }

    fun formatMonthYear(date: LocalDate): String = date.format(monthYearFmt)

    fun formatFullDayHeader(date: LocalDate): String = date.format(dayFullHeaderFmt)

    fun formatWeekRangeHeader(start: LocalDate, end: LocalDate): String =
        "${start.format(shortDateFmt)} – ${end.format(shortDateWithYearFmt)}"

    fun formatOrdinalDateLabel(date: LocalDate): String {
        val day = date.dayOfMonth
        val suffix = when {
            day % 10 == 1 && day != 11 -> "st"
            day % 10 == 2 && day != 12 -> "nd"
            day % 10 == 3 && day != 13 -> "rd"
            else -> "th"
        }
        return "${date.format(weekdayFullFmt)}, ${date.format(monthFullFmt)} $day$suffix, ${date.year}"
    }

    fun formatHourLabel(hour24: Int): String = when {
        hour24 == 0 -> "12 AM"
        hour24 < 12 -> "$hour24 AM"
        hour24 == 12 -> "12 PM"
        else -> "${hour24 - 12} PM"
    }

    fun formatLastAccessed(iso: String?): String {
        val ms = parseIsoToMillis(iso) ?: return "N/A"
        val diffMs = System.currentTimeMillis() - ms
        val diffMins = diffMs / 60_000
        val diffHours = diffMs / 3_600_000
        val diffDays = diffMs / 86_400_000
        return when {
            diffMins < 5 -> "Just now"
            diffMins < 60 -> "${diffMins}m ago"
            diffHours < 24 -> "${diffHours}h ago"
            diffDays == 1L -> "Yesterday"
            diffDays < 7 -> "${diffDays}d ago"
            else -> formatShortDueDate(iso)
        }
    }

    fun formatCountdownLabel(startIso: String?, endIso: String?, nowMs: Long): CountdownStatus {
        val startMs = parseIsoToMillis(startIso) ?: return CountdownStatus("upcoming", "Scheduled")
        val endMs = parseIsoToMillis(endIso) ?: (startMs + 60 * 60 * 1000L)
        if (nowMs in startMs..endMs) {
            return CountdownStatus("live", "Live now")
        }
        val diffMin = max(0L, ((startMs - nowMs) / 60_000.0).roundToLong())
        if (diffMin <= 15) {
            return CountdownStatus("soon", if (diffMin <= 1) "Starting now" else "Starts in $diffMin min")
        }
        val hours = diffMin / 60
        val mins = diffMin % 60
        return if (hours > 0) {
            CountdownStatus("soon", if (mins > 0) "Starts in ${hours}h ${mins}m" else "Starts in ${hours}h")
        } else {
            CountdownStatus("soon", "Starts in $mins min")
        }
    }

    fun generateOccurrences(
        baseDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        repeatEnabled: Boolean,
        frequency: EventRepeatFrequency,
        daysOfWeek: Set<Int>, // 0=Sun .. 6=Sat
        count: Int,
    ): List<EventOccurrence> {
        if (!endTime.isAfter(startTime)) return emptyList()
        val zone = ZoneId.systemDefault()
        if (!repeatEnabled || frequency == EventRepeatFrequency.NONE) {
            val s = ZonedDateTime.of(baseDate, startTime, zone).toInstant().toString()
            val e = ZonedDateTime.of(baseDate, endTime, zone).toInstant().toString()
            return listOf(EventOccurrence(s, e))
        }

        val maxCount = min(30, max(2, count))
        val result = mutableListOf<EventOccurrence>()
        val activeDays = if (daysOfWeek.isNotEmpty()) daysOfWeek else setOf(baseDate.dayOfWeek.value % 7)

        if (frequency == EventRepeatFrequency.MONTHLY) {
            for (m in 0 until maxCount) {
                val occDate = baseDate.plusMonths(m.toLong())
                val s = ZonedDateTime.of(occDate, startTime, zone).toInstant().toString()
                val e = ZonedDateTime.of(occDate, endTime, zone).toInstant().toString()
                result.add(EventOccurrence(s, e))
            }
            return result
        }

        val baseWeekStart = baseDate.minusDays((baseDate.dayOfWeek.value % 7).toLong())
        for (offset in 0..366) {
            if (result.size >= maxCount) break
            val occDate = baseDate.plusDays(offset.toLong())
            val dow = occDate.dayOfWeek.value % 7 // 0=Sun .. 6=Sat
            val matches = when (frequency) {
                EventRepeatFrequency.DAILY -> true
                EventRepeatFrequency.WEEKDAYS -> dow in 1..5
                EventRepeatFrequency.WEEKLY -> dow in activeDays
                EventRepeatFrequency.BIWEEKLY -> {
                    val weekIndex = java.time.temporal.ChronoUnit.DAYS.between(baseWeekStart, occDate) / 7
                    weekIndex % 2L == 0L && dow in activeDays
                }
                else -> false
            }
            if (matches) {
                val s = ZonedDateTime.of(occDate, startTime, zone).toInstant().toString()
                val e = ZonedDateTime.of(occDate, endTime, zone).toInstant().toString()
                result.add(EventOccurrence(s, e))
            }
        }
        return result
    }
}

object SafeUrlHelper {
    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(url.trim())
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun openExternalUrl(context: Context, url: String?) {
        if (!isSafeHttpUrl(url)) return
        val uri = Uri.parse(url!!.trim())
        try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                // No browser handler available
            }
        }
    }
}
