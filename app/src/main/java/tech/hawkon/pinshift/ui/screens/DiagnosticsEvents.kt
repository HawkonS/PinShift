package tech.hawkon.pinshift.ui.screens

internal sealed interface DiagnosticEvent {
    val timeMs: Long

    data class Fix(
        override val timeMs: Long,
        val provider: String,
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val isMock: Boolean,
        val updates: Int = 1,
    ) : DiagnosticEvent

    data class ProviderState(
        override val timeMs: Long,
        val provider: String,
        val enabled: Boolean,
    ) : DiagnosticEvent

    data class Notice(
        override val timeMs: Long,
        val message: String,
        val isError: Boolean = false,
    ) : DiagnosticEvent
}

/**
 * Keeps one live row per provider: repeated fixes only update that row in place
 * and increase its counter, so a 1 Hz+ location stream does not keep inserting
 * new rows or shifting the diagnostics page. Other event types remain an
 * append-only, capped history.
 */
internal fun mergeDiagnosticEvent(
    events: List<DiagnosticEvent>,
    event: DiagnosticEvent,
    maxEvents: Int,
): List<DiagnosticEvent> {
    if (event is DiagnosticEvent.Fix) {
        val index = events.indexOfFirst {
            it is DiagnosticEvent.Fix && it.provider == event.provider
        }
        if (index >= 0) {
            val previous = events[index] as DiagnosticEvent.Fix
            val merged = event.copy(updates = previous.updates + event.updates)
            return events.toMutableList().apply { set(index, merged) }
        }
    }
    return (listOf(event) + events).take(maxEvents)
}
