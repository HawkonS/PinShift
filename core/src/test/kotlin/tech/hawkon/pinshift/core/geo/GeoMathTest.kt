package tech.hawkon.pinshift.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.hawkon.pinshift.core.model.GeoPoint
import kotlin.random.Random

class GeoMathTest {
    private val origin = GeoPoint(39.9042, 116.4074)

    @Test
    fun `offset north and east by known distances`() {
        val north = GeoMath.offsetMeters(origin, 100.0, 0.0)
        assertEquals(100.0, GeoMath.distanceMeters(origin, north), 0.05)
        val metersPerDegree = Math.PI * 6_371_008.8 / 180.0
        assertEquals(origin.latitude + 100.0 / metersPerDegree, north.latitude, 1e-12)
        assertEquals(origin.longitude, north.longitude, 0.0)

        val east = GeoMath.offsetMeters(origin, 0.0, 100.0)
        assertEquals(100.0, GeoMath.distanceMeters(origin, east), 0.1)
        assertEquals(origin.latitude, east.latitude, 0.0)
    }

    @Test
    fun `advance moves at configured speed`() {
        val moved = GeoMath.advance(origin, 0.0, 1.0, 1.2, 10.0)
        assertEquals(12.0, GeoMath.distanceMeters(origin, moved), 0.05)
        assertEquals(0.0, GeoMath.bearingDegrees(origin, moved), 0.01)
    }

    @Test
    fun `diagonal advance is clamped to unit magnitude`() {
        val moved = GeoMath.advance(origin, 1.0, 1.0, 2.0, 5.0)
        assertEquals(10.0, GeoMath.distanceMeters(origin, moved), 0.05)
        assertEquals(45.0, GeoMath.bearingDegrees(origin, moved), 0.1)
    }

    @Test
    fun `advance with zero input or invalid data keeps the point`() {
        assertEquals(origin, GeoMath.advance(origin, 0.0, 0.0, 1.2, 1.0))
        assertEquals(origin, GeoMath.advance(origin, 1.0, 0.0, 1.2, 0.0))
        assertEquals(origin, GeoMath.advance(origin, 1.0, 0.0, 0.0, 1.0))
        assertEquals(origin, GeoMath.advance(origin, Double.NaN, 0.0, 1.0, 1.0))
    }

    @Test
    fun `distance is symmetric and zero for the same point`() {
        val target = GeoPoint(39.91, 116.42)
        assertEquals(0.0, GeoMath.distanceMeters(origin, origin), 0.0)
        assertEquals(GeoMath.distanceMeters(origin, target), GeoMath.distanceMeters(target, origin), 1e-9)
        assertTrue(GeoMath.distanceMeters(origin, target) > 1000.0)
    }

    @Test
    fun `random offset stays inside the configured rectangle`() {
        val random = Random(7)
        val metersPerDegree = Math.PI * 6_371_008.8 / 180.0
        repeat(200) {
            val offset = GeoMath.randomOffset(origin, 10.0, 20.0, random)
            val north = (offset.latitude - origin.latitude) * metersPerDegree
            val east = (offset.longitude - origin.longitude) * metersPerDegree * Math.cos(Math.toRadians(origin.latitude))
            assertTrue(offset.isValid)
            assertTrue(north in -10.001..10.001)
            assertTrue(east in -20.001..20.001)
        }
    }

    @Test
    fun `zero random offset keeps the point`() {
        assertEquals(origin, GeoMath.randomOffset(origin, 0.0, 0.0, Random(1)))
    }
}
