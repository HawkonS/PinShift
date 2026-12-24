package tech.hawkon.pinshift.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {
    @Test
    fun `parses plain and full width separators`() {
        assertEquals(39.9042, CoordinateParser.parsePair("39.9042, 116.4074")!!.latitude, 0.0)
        assertEquals(116.4074, CoordinateParser.parsePair("39.9042, 116.4074")!!.longitude, 0.0)
        assertEquals(116.4074, CoordinateParser.parsePair("39.9042，116.4074")!!.longitude, 0.0)
        assertEquals(39.9042, CoordinateParser.parsePair("39.9042  116.4074")!!.latitude, 0.0)
    }

    @Test
    fun `accepts negative coordinates and exponents`() {
        val point = CoordinateParser.parsePair("-33.8688e0; 151.2093")!!
        assertEquals(-33.8688, point.latitude, 0.0)
        assertEquals(151.2093, point.longitude, 0.0)
    }

    @Test
    fun `rejects wrong shapes and ranges`() {
        assertNull(CoordinateParser.parsePair(""))
        assertNull(CoordinateParser.parsePair("39.9"))
        assertNull(CoordinateParser.parsePair("39.9,116.4,1"))
        assertNull(CoordinateParser.parsePair("39.9,abc"))
        assertNull(CoordinateParser.parsePair("91,116"))
        assertNull(CoordinateParser.parsePair("39.9,181"))
        assertNull(CoordinateParser.parsePair("NaN,116"))
        assertNull(CoordinateParser.parsePair("Infinity,116"))
        assertNull(CoordinateParser.parseLatitude("39.9°"))
        assertNull(CoordinateParser.parseLatitude(""))
    }

    @Test
    fun `validate helpers enforce world bounds`() {
        assertEquals(true, CoordinateParser.validateLatitude(90.0))
        assertEquals(true, CoordinateParser.validateLatitude(-90.0))
        assertEquals(true, CoordinateParser.validateLongitude(180.0))
        assertEquals(false, CoordinateParser.validateLongitude(-180.1))
        assertEquals(false, CoordinateParser.validateLatitude(Double.NaN))
    }
}
