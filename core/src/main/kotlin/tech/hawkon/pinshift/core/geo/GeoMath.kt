package tech.hawkon.pinshift.core.geo

import tech.hawkon.pinshift.core.model.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Spherical-earth helpers used for simulated movement and random offsets. */
object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_008.8
    private const val METERS_PER_DEGREE_LATITUDE = Math.PI * EARTH_RADIUS_METERS / 180.0

    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /**
     * Offsets a point by a local north/east vector. This flat-earth
     * approximation is accurate to well under a metre at pedestrian distances.
     */
    fun offsetMeters(point: GeoPoint, northMeters: Double, eastMeters: Double): GeoPoint {
        if (!northMeters.isFinite() || !eastMeters.isFinite()) return point
        val latDelta = northMeters / METERS_PER_DEGREE_LATITUDE
        val cosLat = max(cos(Math.toRadians(point.latitude)), 1e-6)
        val lonDelta = eastMeters / (METERS_PER_DEGREE_LATITUDE * cosLat)
        return GeoPoint(
            latitude = (point.latitude + latDelta).coerceIn(-90.0, 90.0),
            longitude = normalizeLongitude(point.longitude + lonDelta),
        )
    }

    /**
     * Advances a point for one tick of a simulated movement. [eastFraction]
     * and [northFraction] are joystick axes in -1..1; a vector longer than one
     * is scaled down so that diagonal input is not faster than straight input.
     */
    fun advance(
        point: GeoPoint,
        eastFraction: Double,
        northFraction: Double,
        speedMps: Double,
        dtSeconds: Double,
    ): GeoPoint {
        if (!point.isValid) return point
        if (speedMps <= 0.0 || dtSeconds <= 0.0) return point
        val magnitude = sqrt(eastFraction * eastFraction + northFraction * northFraction)
        if (magnitude == 0.0 || !magnitude.isFinite()) return point
        val distance = speedMps * dtSeconds * minOf(magnitude, 1.0)
        val factor = distance / magnitude
        return offsetMeters(
            point,
            northMeters = northFraction * factor,
            eastMeters = eastFraction * factor,
        )
    }

    fun randomOffset(
        point: GeoPoint,
        maxNorthMeters: Double,
        maxEastMeters: Double,
        random: Random,
    ): GeoPoint {
        if (!point.isValid) return point
        val northLimit = maxNorthMeters.coerceAtLeast(0.0)
        val eastLimit = maxEastMeters.coerceAtLeast(0.0)
        val north = if (northLimit == 0.0) 0.0 else random.nextDouble(-northLimit, northLimit)
        val east = if (eastLimit == 0.0) 0.0 else random.nextDouble(-eastLimit, eastLimit)
        return offsetMeters(point, north, east)
    }

    private fun normalizeLongitude(longitude: Double): Double {
        var value = longitude
        while (value > 180.0) value -= 360.0
        while (value < -180.0) value += 360.0
        return value
    }
}
