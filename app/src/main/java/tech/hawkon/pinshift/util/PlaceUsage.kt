package tech.hawkon.pinshift.util

import tech.hawkon.pinshift.core.geo.GeoMath
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.data.AppStore
import kotlin.random.Random

/**
 * Uses a history entry as the simulation target. The optional random offset
 * applies only here (not to search results or map picks), matching the
 * setting's stated scope. Offset targets are transient and never overwrite
 * the stored history coordinates.
 */
fun useHistoryPlace(store: AppStore, place: Place, settings: AppSettings) {
    if (!settings.randomOffsetEnabled) {
        store.choosePlace(place)
        return
    }
    val point = GeoMath.randomOffset(
        point = place.point,
        maxNorthMeters = settings.latitudeOffsetMeters,
        maxEastMeters = settings.longitudeOffsetMeters,
        random = Random.Default,
    )
    // Keep the history id: clearing history uses it to decide whether the
    // original entry (for example, a favorite that survives clearing) still
    // backs the current selection.
    store.setSelection(place.copy(point = point))
}
