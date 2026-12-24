package tech.hawkon.pinshift.map

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tech.hawkon.pinshift.R
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.ui.theme.LocalPinShiftColors

/**
 * Offline fallback provider. It needs no key or network and keeps the
 * coordinate-input, history and mock-location features fully usable.
 */
object CoordinatesMapPlugin : MapPlugin {
    override val id: String = MapProviderIds.COORDINATES

    @get:StringRes
    override val titleRes: Int = R.string.map_provider_coordinates

    @get:StringRes
    override val summaryRes: Int = R.string.map_provider_coordinates_summary

    override fun availability(settings: AppSettings): MapAvailability = MapAvailability.Ready

    override fun search(keyword: String, onResult: (MapSearchOutcome) -> Unit): MapSearchHandle? {
        onResult(MapSearchOutcome.Failure("当前为坐标模式，不支持在线搜索。可在设置中切换到百度地图。"))
        return null
    }

    override fun reverseGeocode(point: GeoPoint, onResult: (Result<MapReverseResult>) -> Unit) {
        onResult(Result.failure(IllegalStateException("坐标模式不支持地址解析")))
    }

    @Composable
    override fun MapCanvas(
        modifier: Modifier,
        selected: Place?,
        simulated: GeoPoint?,
        running: Boolean,
        onPick: (GeoPoint) -> Unit,
        onViewportReady: (MapViewportController?) -> Unit,
        autoFocusSelection: Boolean,
    ) {
        val palette = LocalPinShiftColors.current
        Box(
            modifier = modifier
                .background(
                    Brush.linearGradient(
                        listOf(palette.coordinateSurfaceStart, palette.coordinateSurfaceEnd),
                    ),
                ),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val step = 44.dp.toPx()
                val line = palette.coordinateGrid
                var x = 0f
                while (x < size.width) {
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
                drawCircle(
                    color = line.copy(alpha = 0.55f),
                    radius = step * 1.5f,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                )
            }
            if (selected != null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(0.dp),
                    )
                    Text(
                        text = selected.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
