package tech.hawkon.pinshift.map

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.core.model.Place

sealed interface MapAvailability {
    data object Ready : MapAvailability
    data class Unavailable(
        val reason: String,
        val needsConsent: Boolean = false,
        val needsKey: Boolean = false,
        val needsRestart: Boolean = false,
        val unconfigured: Boolean = false,
    ) : MapAvailability
}

data class MapSearchResult(
    val name: String,
    val address: String,
    val point: GeoPoint,
)

data class MapReverseResult(
    val name: String,
    val address: String,
)

sealed interface MapSearchOutcome {
    data class Success(val results: List<MapSearchResult>) : MapSearchOutcome
    data class Empty(val message: String) : MapSearchOutcome
    data class Failure(val message: String) : MapSearchOutcome
}

fun interface MapSearchHandle {
    fun cancel()
}

/**
 * Camera actions exposed by map surfaces that support panning and zooming.
 * Coordinate mode is a static grid and does not provide a controller.
 */
interface MapViewportController {
    fun zoomIn()
    fun zoomOut()

    /** Centers the map on the device's own location and marks it. */
    fun showMyLocation(point: GeoPoint, accuracyMeters: Float)

    /** Centers the map on the selected or simulated point. */
    fun recenter()
}

/**
 * A pluggable map backend. The rest of the app talks only to this interface:
 * search, reverse geocoding and the map surface are all supplied by the
 * selected provider. Adding another provider means implementing this interface
 * and registering it in [MapRegistry].
 */
interface MapPlugin {
    val id: String

    @get:StringRes
    val titleRes: Int

    @get:StringRes
    val summaryRes: Int

    fun availability(settings: AppSettings): MapAvailability

    fun search(keyword: String, onResult: (MapSearchOutcome) -> Unit): MapSearchHandle?

    fun reverseGeocode(point: GeoPoint, onResult: (Result<MapReverseResult>) -> Unit)

    @Composable
    fun MapCanvas(
        modifier: Modifier,
        selected: Place?,
        simulated: GeoPoint?,
        running: Boolean,
        onPick: (GeoPoint) -> Unit,
        onViewportReady: (MapViewportController?) -> Unit,
        autoFocusSelection: Boolean,
    )
}

object MapRegistry {
    val all: List<MapPlugin> = listOf(BaiduMapPlugin, CoordinatesMapPlugin)

    fun byId(id: String): MapPlugin =
        all.firstOrNull { it.id == id } ?: CoordinatesMapPlugin
}
