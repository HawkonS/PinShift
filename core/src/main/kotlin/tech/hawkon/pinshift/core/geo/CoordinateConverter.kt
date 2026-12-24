package tech.hawkon.pinshift.core.geo

import tech.hawkon.pinshift.core.model.CoordinateSystem
import tech.hawkon.pinshift.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline conversions between the three coordinate systems commonly involved
 * in Chinese maps. The formulas are the public, widely documented GCJ-02 and
 * BD-09 transforms; they are implemented independently here so that the
 * location engine does not depend on a map SDK.
 */
object CoordinateConverter {
    private const val X_PI = Math.PI * 3000.0 / 180.0
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323

    fun wgs84ToGcj02(point: GeoPoint): GeoPoint {
        if (!point.isValid || outOfChina(point)) return point
        val dLat = transformLat(point.longitude - 105.0, point.latitude - 35.0)
        val dLon = transformLon(point.longitude - 105.0, point.latitude - 35.0)
        val radLat = point.latitude / 180.0 * Math.PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        val latDelta = (dLat * 180.0) /
            ((A * (1 - EE)) / (magic * sqrtMagic) * Math.PI)
        val lonDelta = (dLon * 180.0) /
            (A / sqrtMagic * cos(radLat) * Math.PI)
        return GeoPoint(point.latitude + latDelta, point.longitude + lonDelta)
    }

    /**
     * Inverse of [wgs84ToGcj02]. The forward transform has no closed-form
     * inverse, so the offset is refined iteratively until it is below a
     * centimetre.
     */
    fun gcj02ToWgs84(point: GeoPoint): GeoPoint {
        if (!point.isValid || outOfChina(point)) return point
        var wgsLat = point.latitude
        var wgsLon = point.longitude
        repeat(12) {
            val projected = wgs84ToGcj02(GeoPoint(wgsLat, wgsLon))
            val dLat = projected.latitude - point.latitude
            val dLon = projected.longitude - point.longitude
            wgsLat -= dLat
            wgsLon -= dLon
        }
        return GeoPoint(wgsLat, wgsLon)
    }

    fun gcj02ToBd09(point: GeoPoint): GeoPoint {
        if (!point.isValid) return point
        val x = point.longitude
        val y = point.latitude
        val z = sqrt(x * x + y * y) + 0.00002 * sin(y * X_PI)
        val theta = atan2(y, x) + 0.000003 * cos(x * X_PI)
        return GeoPoint(z * sin(theta) + 0.006, z * cos(theta) + 0.0065)
    }

    fun bd09ToGcj02(point: GeoPoint): GeoPoint {
        if (!point.isValid) return point
        val x = point.longitude - 0.0065
        val y = point.latitude - 0.006
        val z = sqrt(x * x + y * y) - 0.00002 * sin(y * X_PI)
        val theta = atan2(y, x) - 0.000003 * cos(x * X_PI)
        return GeoPoint(z * sin(theta), z * cos(theta))
    }

    fun wgs84ToBd09(point: GeoPoint): GeoPoint = gcj02ToBd09(wgs84ToGcj02(point))

    fun bd09ToWgs84(point: GeoPoint): GeoPoint = gcj02ToWgs84(bd09ToGcj02(point))

    fun convertToWgs84(point: GeoPoint, system: CoordinateSystem): GeoPoint =
        when (system) {
            CoordinateSystem.WGS84 -> point
            CoordinateSystem.BD09 -> bd09ToWgs84(point)
        }

    fun convertFromWgs84(point: GeoPoint, system: CoordinateSystem): GeoPoint =
        when (system) {
            CoordinateSystem.WGS84 -> point
            CoordinateSystem.BD09 -> wgs84ToBd09(point)
        }

    private fun outOfChina(point: GeoPoint): Boolean =
        point.longitude < 72.004 || point.longitude > 137.8347 ||
            point.latitude < 0.8293 || point.latitude > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var result = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y +
            0.2 * abs(x).let(::sqrt)
        result += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) *
            2.0 / 3.0
        result += (20.0 * sin(y * Math.PI) + 40.0 * sin(y / 3.0 * Math.PI)) *
            2.0 / 3.0
        result += (160.0 * sin(y / 12.0 * Math.PI) + 320.0 * sin(y * Math.PI / 30.0)) *
            2.0 / 3.0
        return result
    }

    private fun transformLon(x: Double, y: Double): Double {
        var result = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y +
            0.1 * abs(x).let(::sqrt)
        result += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) *
            2.0 / 3.0
        result += (20.0 * sin(x * Math.PI) + 40.0 * sin(x / 3.0 * Math.PI)) *
            2.0 / 3.0
        result += (150.0 * sin(x / 12.0 * Math.PI) + 300.0 * sin(x / 30.0 * Math.PI)) *
            2.0 / 3.0
        return result
    }
}
