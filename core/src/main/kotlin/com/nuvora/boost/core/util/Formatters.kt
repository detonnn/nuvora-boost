package com.nuvora.boost.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private const val KB = 1024.0
    private const val MB = KB * 1024.0
    private const val GB = MB * 1024.0

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= GB -> String.format(Locale.US, "%.2f GB", safe / GB)
            safe >= MB -> String.format(Locale.US, "%.1f MB", safe / MB)
            safe >= KB -> String.format(Locale.US, "%.1f KB", safe / KB)
            else -> "$safe B"
        }
    }

    fun formatSignedBytes(deltaBytes: Long): String {
        if (deltaBytes == 0L) return "0 B"
        val sign = if (deltaBytes > 0L) "+" else "-"
        return "$sign${formatBytes(kotlin.math.abs(deltaBytes))}"
    }

    fun formatPercent(percent: Float): String {
        return String.format(Locale.US, "%.0f%%", percent.coerceIn(0f, 100f))
    }

    fun formatTemperature(celsius: Float): String {
        return String.format(Locale.US, "%.1f°C", celsius)
    }

    fun formatTimestamp(timestampMillis: Long?): String {
        if (timestampMillis == null || timestampMillis <= 0L) return "Never scanned"
        val formatter = SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US)
        return formatter.format(Date(timestampMillis))
    }

    fun formatDurationShort(durationMillis: Long): String {
        val totalMinutes = (durationMillis / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m"
            mins > 0L -> "${mins}m"
            else -> "<1m"
        }
    }
}
