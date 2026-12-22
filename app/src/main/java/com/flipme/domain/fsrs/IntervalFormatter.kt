package com.flipme.domain.fsrs

import kotlin.math.roundToInt

object IntervalFormatter {
    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS

    fun formatDurationMillis(durationMs: Long): String {
        if (durationMs < MINUTE_MS) return "<1m"
        if (durationMs < HOUR_MS) {
            val minutes = (durationMs / MINUTE_MS.toDouble()).roundToInt().coerceAtLeast(1)
            return "${minutes}m"
        }
        if (durationMs < DAY_MS) {
            val hours = (durationMs / HOUR_MS.toDouble()).roundToInt().coerceAtLeast(1)
            return "${hours}h"
        }
        val days = (durationMs / DAY_MS.toDouble()).roundToInt().coerceAtLeast(1)
        return formatDays(days)
    }

    fun formatDays(days: Int): String = when {
        days < 30 -> "${days}d"
        days < 365 -> {
            val months = days / 30.0
            if (months >= 10.0) "${months.roundToInt()}mo"
            else String.format("%.1fmo", months).replace(".0mo", "mo")
        }
        else -> {
            val years = days / 365.0
            String.format("%.1fy", years).replace(".0y", "y")
        }
    }
}
