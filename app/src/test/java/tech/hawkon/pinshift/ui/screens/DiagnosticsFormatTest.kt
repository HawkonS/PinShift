package tech.hawkon.pinshift.ui.screens

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DiagnosticsFormatTest {
    @Test
    fun `relative age treats fresh and future fixes as just now`() {
        assertEquals("刚刚", formatRelativeAge(0L))
        assertEquals("刚刚", formatRelativeAge(4_999L))
        assertEquals("刚刚", formatRelativeAge(-1_000L))
    }

    @Test
    fun `relative age switches units at thresholds`() {
        assertEquals("5 秒前", formatRelativeAge(5_000L))
        assertEquals("59 秒前", formatRelativeAge(59_999L))
        assertEquals("1 分钟前", formatRelativeAge(60_000L))
        assertEquals("59 分钟前", formatRelativeAge(3_599_999L))
        assertEquals("1 小时前", formatRelativeAge(3_600_000L))
        assertEquals("23 小时前", formatRelativeAge(86_399_999L))
        assertEquals("1 天前", formatRelativeAge(86_400_000L))
        assertEquals("3 天前", formatRelativeAge(3 * 86_400_000L))
    }

    @Test
    fun `coordinates use six decimals with a dot`() {
        assertEquals("40.103967", formatCoordinateValue(40.1039674))
        assertEquals("-116.405583", formatCoordinateValue(-116.405583))
        assertEquals(
            "40.103967, 116.405583",
            formatDiagnosticCoordinate(40.1039674, 116.405583),
        )
    }

    @Test
    fun `decimal formatting ignores the system locale`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("9.7", formatDecimal(9.66))
            assertEquals("0.00", formatDecimal(0.0, 2))
            assertEquals("40.103967", formatCoordinateValue(40.1039674))
        } finally {
            Locale.setDefault(original)
        }
    }
}
