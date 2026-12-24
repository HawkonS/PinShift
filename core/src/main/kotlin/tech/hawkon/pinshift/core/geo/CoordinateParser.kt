package tech.hawkon.pinshift.core.geo

import tech.hawkon.pinshift.core.model.GeoPoint

/**
 * Strict parsing helpers for coordinate fields. Users may paste Chinese
 * punctuation or surround the pair with whitespace; anything else must be a
 * finite, in-range number.
 */
object CoordinateParser {
    private val pairSeparator = Regex("[,，;；\\s]+")

    fun parsePair(text: String): GeoPoint? {
        val parts = text.trim().split(pairSeparator).filter { it.isNotEmpty() }
        if (parts.size != 2) return null
        val latitude = parseLatitude(parts[0]) ?: return null
        val longitude = parseLongitude(parts[1]) ?: return null
        return GeoPoint(latitude, longitude)
    }

    fun parseLatitude(text: String): Double? {
        val value = parseFinite(text) ?: return null
        return value.takeIf { it in -90.0..90.0 }
    }

    fun parseLongitude(text: String): Double? {
        val value = parseFinite(text) ?: return null
        return value.takeIf { it in -180.0..180.0 }
    }

    fun validateLatitude(value: Double): Boolean = value.isFinite() && value in -90.0..90.0

    fun validateLongitude(value: Double): Boolean = value.isFinite() && value in -180.0..180.0

    private fun parseFinite(text: String): Double? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        // Reject locale-specific separators or trailing units; only a plain
        // decimal number (optionally signed, optionally exponent) is accepted.
        if (!Regex("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?$").matches(trimmed)) return null
        return trimmed.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
