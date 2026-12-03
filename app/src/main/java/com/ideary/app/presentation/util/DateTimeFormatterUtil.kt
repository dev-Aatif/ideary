package com.ideary.app.presentation.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Utility functions for formatting note creation timestamps.
 */
object DateTimeFormatterUtil {

    private val baseRelativeDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d")

    private val baseFullDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm")

    /**
     * Formats an epoch millisecond timestamp into a compact, human-readable relative string.
     * E.g. "Just now", "5m ago", "2h ago", "3d ago", or "Nov 12".
     */
    fun formatRelativeTimestamp(
        epochMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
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
                baseRelativeDateFormatter.withLocale(locale).withZone(zoneId).format(instant)
            }
        }
    }

    /**
     * Formats an epoch millisecond timestamp into a full date and time string.
     * E.g. "Nov 12, 2026 14:30".
     */
    fun formatFullTimestamp(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val instant = Instant.ofEpochMilli(epochMillis)
        return baseFullDateFormatter.withLocale(locale).withZone(zoneId).format(instant)
    }
}

/**
 * Top-level convenience alias for [DateTimeFormatterUtil.formatRelativeTimestamp].
 */
fun formatRelativeTimestamp(
    epochMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): String = DateTimeFormatterUtil.formatRelativeTimestamp(epochMillis, nowMillis, zoneId)

/**
 * Top-level convenience alias for [DateTimeFormatterUtil.formatFullTimestamp].
 */
fun formatFullTimestamp(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): String = DateTimeFormatterUtil.formatFullTimestamp(epochMillis, zoneId)
