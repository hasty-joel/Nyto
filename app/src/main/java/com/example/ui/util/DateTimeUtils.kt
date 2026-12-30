package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {
    private val dayHeaderFormat = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
    private val shortDateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("MMM d • h:mm a", Locale.getDefault())
    private val backupFileFormat = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US)

    fun greetingForNow(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun formatCurrentDate(): String = dayHeaderFormat.format(Date())

    fun formatBackupTimestamp(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatBackupFileName(millis: Long = System.currentTimeMillis()): String =
        "nyto-backup-${backupFileFormat.format(Date(millis))}.json"

    fun formatRelativeTimestamp(millis: Long): String {
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < 45_000L -> "Just now"
            diff < 3_600_000L -> "${diff / 60_000L}m ago"
            isSameDay(millis, System.currentTimeMillis()) -> "Today ${timeFormat.format(Date(millis))}"
            isYesterday(millis) -> "Yesterday ${timeFormat.format(Date(millis))}"
            else -> shortDateFormat.format(Date(millis))
        }
    }

    fun formatDueLabel(dueAt: Long): String {
        val now = System.currentTimeMillis()
        val startToday = startOfDay(now)
        val endToday = endOfDay(now)
        val tomorrowStart = startToday + DAY_MS
        val tomorrowEnd = endToday + DAY_MS

        return when {
            dueAt < startToday -> "Overdue • ${shortDateFormat.format(Date(dueAt))}"
            dueAt in startToday..endToday -> "Today"
            dueAt in tomorrowStart..tomorrowEnd -> "Tomorrow"
            else -> shortDateFormat.format(Date(dueAt))
        }
    }

    fun formatReminderLabel(reminderAt: Long): String = dateTimeFormat.format(Date(reminderAt))

    fun startOfDay(millis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDay(millis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun endOfToday(): Long = endOfDay(System.currentTimeMillis())

    fun endOfTomorrow(): Long = endOfDay(System.currentTimeMillis() + DAY_MS)

    fun endOfDaysFromNow(days: Int): Long = endOfDay(System.currentTimeMillis() + days * DAY_MS)

    fun isDueToday(dueAt: Long?): Boolean {
        if (dueAt == null) return false
        val now = System.currentTimeMillis()
        return dueAt in startOfDay(now)..endOfDay(now)
    }

    fun isOverdue(dueAt: Long?, isCompleted: Boolean): Boolean {
        if (isCompleted || dueAt == null) return false
        return dueAt < startOfDay(System.currentTimeMillis())
    }

    fun isUpcoming(dueAt: Long?, isCompleted: Boolean): Boolean {
        if (isCompleted || dueAt == null) return false
        return dueAt > endOfDay(System.currentTimeMillis())
    }

    private fun isSameDay(a: Long, b: Long): Boolean {
        return startOfDay(a) == startOfDay(b)
    }

    private fun isYesterday(millis: Long): Boolean {
        return startOfDay(millis) == startOfDay(System.currentTimeMillis() - DAY_MS)
    }

    private const val DAY_MS = 86_400_000L
}
