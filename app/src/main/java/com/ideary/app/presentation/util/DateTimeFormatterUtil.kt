package com.ideary.app.presentation.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Utility functions for formatting note creation timestamps.
 */
object DateTimeFormatterUtil {

    private val relativeDateFormatter: DateTimeFormatter by lazy {
        DateTimeFormatter.ofPattern("MMM d")
            .withZone(ZoneId.systemDefault())
    }

    private val fullDateFormatter: DateTimeFormatter by lazy {
        DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm")
            .withZone(ZoneId.systemDefault())
    }

    /**
     * Formats an epoch millisecond timestamp into a compact, human-readable relative string.
     * E.g. "Just now", "5m ago", "2h ago", "3d ago", or "Nov 12".
     */
    fun formatRelativeTimestamp(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMillis = (nowMillis - epochMillis).coerceAtLeast(0)
        val diffSeconds = diffMillis / 1000
        val diffMinutes = diffSeconds / 60
        val diffHours = diffMinutes / 60
        val diffDays = diffHours / 24

        return when {
            diffSeconds < 60 -> "Just now"
            diffMinutes < 60 -> "${diffMinutes}m ago"
            diffHours < 24 -> "${diffHours}h ago"
            diffDays < 7 -> "${diffDays}d ago"
            else -> {
                val instant = Instant.ofEpochMilli(epochMillis)
                relativeDateFormatter.format(instant)
            }
        }
    }

    /**
     * Formats an epoch millisecond timestamp into a full date and time string.
     * E.g. "Nov 12, 2026 14:30".
     */
    fun formatFullTimestamp(epochMillis: Long): String {
        val instant = Instant.ofEpochMilli(epochMillis)
        return fullDateFormatter.format(instant)
    }
}

/**
 * Top-level convenience alias for [DateTimeFormatterUtil.formatRelativeTimestamp].
 */
fun formatRelativeTimestamp(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String =
    DateTimeFormatterUtil.formatRelativeTimestamp(epochMillis, nowMillis)

/**
 * Top-level convenience alias for [DateTimeFormatterUtil.formatFullTimestamp].
 */
fun formatFullTimestamp(epochMillis: Long): String =
    DateTimeFormatterUtil.formatFullTimestamp(epochMillis)
