package tech.hawkon.pinshift.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsEventsTest {
    private fun fix(
        provider: String,
        timeMs: Long,
        latitude: Double = 39.9,
        longitude: Double = 116.4,
        isMock: Boolean = true,
    ) = DiagnosticEvent.Fix(
        timeMs = timeMs,
        provider = provider,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = 3f,
        isMock = isMock,
    )

    @Test
    fun `repeated fixes from one provider update the same row`() {
        var events = emptyList<DiagnosticEvent>()
        events = mergeDiagnosticEvent(events, fix("gps", 1_000), 60)
        events = mergeDiagnosticEvent(
            events,
            fix("gps", 2_000, latitude = 39.91, longitude = 116.41),
            60,
        )

        assertEquals(1, events.size)
        val row = events.single() as DiagnosticEvent.Fix
        assertEquals(2, row.updates)
        assertEquals(2_000L, row.timeMs)
        assertEquals(39.91, row.latitude, 0.000_001)
    }

    @Test
    fun `different providers keep separate live rows`() {
        var events = emptyList<DiagnosticEvent>()
        events = mergeDiagnosticEvent(events, fix("gps", 1_000), 60)
        events = mergeDiagnosticEvent(events, fix("network", 1_100), 60)
        events = mergeDiagnosticEvent(events, fix("fused", 1_200), 60)
        events = mergeDiagnosticEvent(events, fix("gps", 2_000), 60)

        assertEquals(listOf("fused", "network", "gps"), events.map { (it as DiagnosticEvent.Fix).provider })
        assertEquals(2, (events.last() as DiagnosticEvent.Fix).updates)
        assertEquals(1, (events.first() as DiagnosticEvent.Fix).updates)
    }

    @Test
    fun `non-fix events stay in front and respect the cap`() {
        val notice1 = DiagnosticEvent.Notice(1_000, "first")
        val notice2 = DiagnosticEvent.Notice(2_000, "second")
        val notice3 = DiagnosticEvent.Notice(3_000, "third")
        var events = emptyList<DiagnosticEvent>()
        events = mergeDiagnosticEvent(events, notice1, 2)
        events = mergeDiagnosticEvent(events, notice2, 2)
        events = mergeDiagnosticEvent(events, notice3, 2)

        assertEquals(listOf("third", "second"), events.map { (it as DiagnosticEvent.Notice).message })
    }

    @Test
    fun `a fix still merges after a provider state event`() {
        var events = emptyList<DiagnosticEvent>()
        events = mergeDiagnosticEvent(events, fix("gps", 1_000), 60)
        events = mergeDiagnosticEvent(
            events,
            DiagnosticEvent.ProviderState(1_500, "gps", enabled = true),
            60,
        )
        events = mergeDiagnosticEvent(events, fix("gps", 2_000), 60)

        assertEquals(2, events.size)
        assertTrue(events.first() is DiagnosticEvent.ProviderState)
        assertEquals(2, (events.last() as DiagnosticEvent.Fix).updates)
    }
}
