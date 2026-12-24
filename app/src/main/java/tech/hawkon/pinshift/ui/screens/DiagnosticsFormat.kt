package tech.hawkon.pinshift.ui.screens

import java.util.Locale

/** Formats the small numeric summaries shown by the diagnostics screen. */

internal fun formatRelativeAge(ageMillis: Long): String {
    val seconds = ageMillis.coerceAtLeast(0L) / 1000L
    return when {
        seconds < 5L -> "刚刚"
        seconds < 60L -> "$seconds 秒前"
        seconds < 3_600L -> "${seconds / 60L} 分钟前"
        seconds < 86_400L -> "${seconds / 3_600L} 小时前"
        else -> "${seconds / 86_400L} 天前"
    }
}

internal fun formatCoordinateValue(value: Double): String =
    String.format(Locale.US, "%.6f", value)

internal fun formatDiagnosticCoordinate(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.6f, %.6f", latitude, longitude)

internal fun formatDecimal(value: Double, decimals: Int = 1): String =
    String.format(Locale.US, "%.${decimals}f", value)
