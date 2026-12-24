package tech.hawkon.pinshift.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.hawkon.pinshift.core.model.CoordinateSystem
import tech.hawkon.pinshift.core.model.GeoPoint

class CoordinateConverterTest {
    private val beijing = GeoPoint(39.908692, 116.397477)
    private val shanghai = GeoPoint(31.2304, 121.4737)
    private val shenzhen = GeoPoint(22.5431, 114.0579)

    @Test
    fun `wgs84 to gcj02 matches reference values`() {
        assertPoint(GeoPoint(39.91009549393981, 116.40372056710368), CoordinateConverter.wgs84ToGcj02(beijing))
        assertPoint(GeoPoint(31.22845773757727, 121.47822305927693), CoordinateConverter.wgs84ToGcj02(shanghai))
        assertPoint(GeoPoint(22.54038281422246, 114.06301399856547), CoordinateConverter.wgs84ToGcj02(shenzhen))
    }

    @Test
    fun `wgs84 to bd09 matches reference values`() {
        assertPoint(GeoPoint(39.91643482818266, 116.41009355979178), CoordinateConverter.wgs84ToBd09(beijing))
        assertPoint(GeoPoint(31.23431059368997, 121.48478146850300), CoordinateConverter.wgs84ToBd09(shanghai))
        assertPoint(GeoPoint(22.54604155907354, 114.06956398703267), CoordinateConverter.wgs84ToBd09(shenzhen))
    }

    @Test
    fun `bd09 converts back to wgs84 closely`() {
        val restored = CoordinateConverter.bd09ToWgs84(CoordinateConverter.wgs84ToBd09(beijing))
        // The standard BD-09 <-> GCJ-02 pair uses approximate inverse polar
        // transforms, so a few centimetres of round-trip error are expected.
        assertPoint(beijing, restored, 1e-6)
        assertEquals(0.0, GeoMath.distanceMeters(beijing, restored), 0.1)
    }

    @Test
    fun `gcj02 converts back to wgs84 accurately`() {
        val gcj = CoordinateConverter.wgs84ToGcj02(shanghai)
        val restored = CoordinateConverter.gcj02ToWgs84(gcj)
        assertEquals(0.0, GeoMath.distanceMeters(shanghai, restored), 0.01)
    }

    @Test
    fun `points outside China are unchanged by wgs and gcj conversion`() {
        val tokyo = GeoPoint(35.6895, 139.6917)
        assertPoint(tokyo, CoordinateConverter.wgs84ToGcj02(tokyo))
        assertPoint(tokyo, CoordinateConverter.gcj02ToWgs84(tokyo))
    }

    @Test
    fun `coordinate system helpers round trip`() {
        val bd = CoordinateConverter.convertFromWgs84(beijing, CoordinateSystem.BD09)
        assertPoint(beijing, CoordinateConverter.convertToWgs84(bd, CoordinateSystem.BD09), 1e-6)
        assertPoint(beijing, CoordinateConverter.convertFromWgs84(beijing, CoordinateSystem.WGS84))
        assertPoint(beijing, CoordinateConverter.convertToWgs84(beijing, CoordinateSystem.WGS84))
    }

    @Test
    fun `invalid points pass through untouched`() {
        val invalid = GeoPoint(200.0, 500.0)
        assertPoint(invalid, CoordinateConverter.wgs84ToGcj02(invalid))
        assertPoint(invalid, CoordinateConverter.gcj02ToBd09(invalid))
        assertTrue(!invalid.isValid)
    }

    private fun assertPoint(expected: GeoPoint, actual: GeoPoint, delta: Double = 1e-8) {
        assertEquals(expected.latitude, actual.latitude, delta)
        assertEquals(expected.longitude, actual.longitude, delta)
    }
}
