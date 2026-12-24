package tech.hawkon.pinshift.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.baidu.mapapi.map.BaiduMap
import com.baidu.mapapi.map.BMThemeMode
import com.baidu.mapapi.map.BitmapDescriptor
import com.baidu.mapapi.map.BitmapDescriptorFactory
import com.baidu.mapapi.map.MapPoi
import com.baidu.mapapi.map.MapStatus
import com.baidu.mapapi.map.MapStatusUpdateFactory
import com.baidu.mapapi.map.MapView
import com.baidu.mapapi.map.Marker
import com.baidu.mapapi.map.MarkerOptions
import com.baidu.mapapi.map.MyLocationData
import com.baidu.mapapi.model.LatLng
import com.baidu.mapapi.search.core.SearchResult
import com.baidu.mapapi.search.geocode.GeoCodeResult
import com.baidu.mapapi.search.geocode.GeoCoder
import com.baidu.mapapi.search.geocode.OnGetGeoCoderResultListener
import com.baidu.mapapi.search.geocode.ReverseGeoCodeOption
import com.baidu.mapapi.search.geocode.ReverseGeoCodeResult
import com.baidu.mapapi.search.sug.OnGetSuggestionResultListener
import com.baidu.mapapi.search.sug.SuggestionSearch
import com.baidu.mapapi.search.sug.SuggestionSearchOption
import com.baidu.mapapi.search.sug.SuggestionResult
import tech.hawkon.pinshift.R
import tech.hawkon.pinshift.core.geo.CoordinateConverter
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.Place
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * First-party adapter over Baidu's Android Map SDK. All coordinates crossing
 * this boundary are converted between BD-09 (SDK) and WGS-84 (app).
 */
object BaiduMapPlugin : MapPlugin {
    override val id: String = MapProviderIds.BAIDU

    @get:StringRes
    override val titleRes: Int = R.string.map_provider_baidu

    @get:StringRes
    override val summaryRes: Int = R.string.map_provider_baidu_summary

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun availability(settings: AppSettings): MapAvailability {
        if (!settings.consentAccepted) {
            return MapAvailability.Unavailable(
                reason = "请先同意《用户协议》",
                needsConsent = true,
            )
        }
        if (settings.baiduAk.trim().isEmpty()) {
            return MapAvailability.Unavailable(
                reason = "尚未配置百度地图 AK，地图与地点搜索暂不可用。",
                needsKey = true,
                unconfigured = true,
            )
        }
        if (BaiduMapRuntime.hasKeyMismatch(settings)) {
            return MapAvailability.Unavailable(
                reason = "百度地图 AK 已更改，重启应用后生效。",
                needsRestart = true,
            )
        }
        if (!BaiduMapRuntime.isReady()) {
            return MapAvailability.Unavailable(
                reason = BaiduMapRuntime.initError?.let { "地图服务初始化失败：$it" }
                    ?: "地图服务尚未初始化，请保存 AK 后重试。",
                needsKey = true,
            )
        }
        when (val auth = BaiduMapRuntime.authState) {
            is BaiduAuthState.Error -> return MapAvailability.Unavailable(
                reason = "百度地图鉴权失败（${auth.code}）：${
                    auth.message.ifBlank { "请检查 AK、包名与签名 SHA1 是否匹配" }
                }",
                needsKey = true,
            )
            else -> Unit
        }
        return MapAvailability.Ready
    }

    override fun search(keyword: String, onResult: (MapSearchOutcome) -> Unit): MapSearchHandle? {
        val query = keyword.trim()
        if (query.isEmpty()) {
            onResult(MapSearchOutcome.Empty("请输入要搜索的地点"))
            return null
        }
        val search = SuggestionSearch.newInstance()
        var finished = false
        fun finish(outcome: MapSearchOutcome) {
            if (finished) return
            finished = true
            deliver { onResult(outcome) }
            try {
                search.destroy()
            } catch (_: Throwable) {
                // Already destroyed.
            }
        }
        search.setOnGetSuggestionResultListener(OnGetSuggestionResultListener { result ->
            when (result?.error) {
                SearchResult.ERRORNO.NO_ERROR -> {
                    val suggestions = result.allSuggestions.orEmpty()
                    val mapped = suggestions.mapNotNull { info ->
                        val point = info.pt ?: return@mapNotNull null
                        val name = info.key?.trim().orEmpty().ifEmpty { "地图选点" }
                        val address = listOf(info.city, info.district, info.address)
                            .filterNotNull()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .joinToString(" ")
                        MapSearchResult(
                            name = name,
                            address = address,
                            point = fromBaidu(point),
                        )
                    }
                    if (mapped.isEmpty()) {
                        finish(MapSearchOutcome.Empty("没有找到匹配地点"))
                    } else {
                        finish(MapSearchOutcome.Success(mapped))
                    }
                }
                SearchResult.ERRORNO.RESULT_NOT_FOUND ->
                    finish(MapSearchOutcome.Empty("没有找到匹配地点"))
                else -> finish(
                    MapSearchOutcome.Failure(
                        when (result?.error) {
                            SearchResult.ERRORNO.NETWORK_ERROR,
                            SearchResult.ERRORNO.NETWORK_TIME_OUT,
                            -> "搜索失败，请检查网络连接"
                            SearchResult.ERRORNO.KEY_ERROR,
                            SearchResult.ERRORNO.PERMISSION_UNFINISHED,
                            -> "地图鉴权失败，请检查 AK、包名和签名 SHA1"
                            else -> "搜索失败，请稍后重试"
                        },
                    ),
                )
            }
        })
        val dispatched = try {
            search.requestSuggestion(
                SuggestionSearchOption()
                    .city("全国")
                    .keyword(query)
                    .citylimit(false),
            )
        } catch (error: Throwable) {
            finish(MapSearchOutcome.Failure("搜索失败：${error.message ?: "未知错误"}"))
            false
        }
        if (!dispatched) {
            finish(MapSearchOutcome.Failure("搜索请求未能发出，请稍后重试"))
            return null
        }
        return MapSearchHandle {
            if (!finished) {
                finished = true
                try {
                    search.destroy()
                } catch (_: Throwable) {
                    // Best effort.
                }
            }
        }
    }

    override fun reverseGeocode(point: GeoPoint, onResult: (Result<MapReverseResult>) -> Unit) {
        val coder = GeoCoder.newInstance()
        var finished = false
        fun finish(result: Result<MapReverseResult>) {
            if (finished) return
            finished = true
            deliver { onResult(result) }
            try {
                coder.destroy()
            } catch (_: Throwable) {
                // Already destroyed.
            }
        }
        coder.setOnGetGeoCodeResultListener(object : OnGetGeoCoderResultListener {
            override fun onGetGeoCodeResult(result: GeoCodeResult?) {
                // Not used: this adapter only performs reverse geocoding.
            }

            override fun onGetReverseGeoCodeResult(result: ReverseGeoCodeResult?) {
                if (result?.error == SearchResult.ERRORNO.NO_ERROR) {
                    val poiName = result.poiList?.firstOrNull()?.name?.trim().orEmpty()
                    val semantic = result.sematicDescription?.trim().orEmpty()
                    val formatted = result.formattedPoiAddress?.trim().orEmpty()
                    val address = result.address?.trim().orEmpty()
                    val name = poiName.ifEmpty { semantic.ifEmpty { formatted.ifEmpty { address.ifEmpty { "地图选点" } } } }
                    finish(Result.success(MapReverseResult(name = name, address = address.ifEmpty { formatted })))
                } else {
                    finish(Result.failure(IllegalStateException("无法解析该位置的名称")))
                }
            }
        })
        val dispatched = try {
            coder.reverseGeoCode(
                ReverseGeoCodeOption()
                    .location(toBaidu(point))
                    .newVersion(1)
                    .radius(300),
            )
        } catch (error: Throwable) {
            finish(Result.failure(error))
            false
        }
        if (!dispatched) {
            finish(Result.failure(IllegalStateException("逆地理请求未能发出")))
        }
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
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val latestOnPick = rememberUpdatedState(onPick)
        val latestOnViewportReady = rememberUpdatedState(onViewportReady)
        val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val scaleColor = MaterialTheme.colorScheme.onSurface.toArgb()
        val markerPrimaryColor = MaterialTheme.colorScheme.primary.toArgb()
        val markerActiveColor = MaterialTheme.colorScheme.primary.toArgb()
        val mapView = remember {
            try {
                MapView(context)
            } catch (error: Throwable) {
                null
            }
        }
        if (mapView == null) {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Text(
                    text = "地图组件初始化失败",
                    color = ComposeColor(0xFF425460),
                )
            }
            return
        }

        val viewportController = remember(mapView) {
            val map = try {
                mapView.getMap()
            } catch (_: Throwable) {
                null
            }
            BaiduMapViewportController(map)
        }

        DisposableEffect(viewportController) {
            latestOnViewportReady.value(viewportController)
            onDispose { latestOnViewportReady.value(null) }
        }

        DisposableEffect(lifecycleOwner, mapView) {
            val lifecycle = lifecycleOwner.lifecycle
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                mapView.onResume()
            }
            onDispose {
                lifecycle.removeObserver(observer)
                try {
                    mapView.onPause()
                    mapView.onDestroy()
                } catch (_: Throwable) {
                    // MapView may already be detached.
                }
            }
        }

        val holder = remember(mapView) { BaiduMapHolder() }
        // Baidu paints a light/blank frame before the dark style and its
        // tiles have rendered. Keep a map-coloured cover over it until the
        // SDK reports the map loaded (with a timeout so it can never stick).
        var mapLoaded by remember { mutableStateOf(false) }
        var mapRevealed by remember(darkTheme) { mutableStateOf(!darkTheme) }
        LaunchedEffect(darkTheme) {
            if (!darkTheme) return@LaunchedEffect
            mapLoaded = false
            delay(200)
            withTimeoutOrNull(1600) { snapshotFlow { mapLoaded }.first { it } }
            mapRevealed = true
        }
        val selectedIcon = remember(context, markerPrimaryColor) {
            MarkerIcons.target(context, markerPrimaryColor)
        }
        val activeIcon = remember(context, markerActiveColor) {
            MarkerIcons.active(context, markerActiveColor)
        }

        fun applyMarkerScale(zoom: Float) {
            val scale = markerScaleForZoom(zoom)
            if (abs(scale - holder.markerScale) < 0.004f) return
            holder.markerScale = scale
            holder.selectedMarker?.setScale(scale)
            holder.activeMarker?.setScale(scale)
        }

        Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                val map = mapView.getMap()
                map.setMapType(BaiduMap.MAP_TYPE_NORMAL)
                map.setMapThemeMode(
                    if (darkTheme) BMThemeMode.MapThemeModeDark else BMThemeMode.MapThemeModeDefault,
                )
                val mapBackground = mapBackgroundColor(darkTheme)
                map.setMapBackgroundColor(mapBackground)
                mapView.setBackgroundColor(mapBackground)
                holder.lastDarkTheme = darkTheme
                mapView.setScaleControlTextColor(scaleColor, scaleColor)
                mapView.setScaleControlBarColor(scaleColor)
                map.showMapPoi(true)
                map.setMyLocationEnabled(false)
                mapView.showZoomControls(false)
                map.uiSettings.isCompassEnabled = false
                map.uiSettings.isRotateGesturesEnabled = false
                map.uiSettings.isOverlookingGesturesEnabled = false
                map.setOnMapClickListener(object : BaiduMap.OnMapClickListener {
                    override fun onMapClick(latLng: LatLng) {
                        latestOnPick.value(fromBaidu(latLng))
                    }

                    override fun onMapPoiClick(mapPoi: MapPoi) {
                        mapPoi.position?.let { latestOnPick.value(fromBaidu(it)) }
                    }
                })
                map.setOnMapStatusChangeListener(object : BaiduMap.OnMapStatusChangeListener {
                    override fun onMapStatusChangeStart(status: MapStatus) = Unit
                    override fun onMapStatusChangeStart(status: MapStatus, reason: Int) = Unit
                    override fun onMapStatusChange(status: MapStatus) {
                        applyMarkerScale(status.zoom)
                    }
                    override fun onMapStatusChangeFinish(status: MapStatus) {
                        applyMarkerScale(status.zoom)
                        BaiduMapRuntime.viewport = MapViewportSnapshot(
                            center = fromBaidu(status.target),
                            zoom = status.zoom,
                        )
                    }
                })
                map.setOnMapLoadedCallback {
                    mapLoaded = true
                }
                val restoredViewport = BaiduMapRuntime.viewport
                val initial = restoredViewport?.center ?: selected?.point ?: DEFAULT_CENTER
                map.setMapStatus(
                    MapStatusUpdateFactory.newLatLngZoom(
                        toBaidu(initial),
                        restoredViewport?.zoom ?: DEFAULT_ZOOM,
                    ),
                )
                mapView
            },
            update = { view ->
                val map = try {
                    view.getMap()
                } catch (_: Throwable) {
                    return@AndroidView
                }
                if (holder.lastDarkTheme != darkTheme) {
                    holder.lastDarkTheme = darkTheme
                    map.setMapThemeMode(
                        if (darkTheme) BMThemeMode.MapThemeModeDark else BMThemeMode.MapThemeModeDefault,
                    )
                    val mapBackground = mapBackgroundColor(darkTheme)
                    map.setMapBackgroundColor(mapBackground)
                    view.setBackgroundColor(mapBackground)
                    view.setScaleControlTextColor(scaleColor, scaleColor)
                    view.setScaleControlBarColor(scaleColor)
                }
                // While a simulation is running the system's own providers are
                // replaced by our test providers. The simulation marker is
                // the only "current position" that makes sense then.
                if (running) map.setMyLocationEnabled(false)
                if (holder.selectedIcon !== selectedIcon) {
                    holder.selectedIcon = selectedIcon
                    holder.selectedMarker?.let { marker ->
                        marker.setIcon(selectedIcon)
                        marker.setScale(holder.markerScale)
                    }
                }
                if (holder.activeIcon !== activeIcon) {
                    holder.activeIcon = activeIcon
                    holder.activeMarker?.let { marker ->
                        marker.setIcon(activeIcon)
                        marker.setScale(holder.markerScale)
                    }
                }
                val selectedBd = selected?.let { toBaidu(it.point) }
                if (running || selectedBd == null) {
                    holder.selectedMarker?.remove()
                    holder.selectedMarker = null
                } else {
                    val marker = holder.selectedMarker
                    if (marker == null) {
                        holder.selectedMarker = map.addOverlay(
                            MarkerOptions()
                                .position(selectedBd)
                                .icon(selectedIcon)
                                .anchor(0.5f, 0.5f)
                                .scaleX(holder.markerScale)
                                .scaleY(holder.markerScale)
                                .zIndex(9),
                        ) as? Marker
                    } else {
                        marker.position = selectedBd
                    }
                }
                if (
                    autoFocusSelection &&
                    selected != null &&
                    selectedBd != null &&
                    holder.lastCenteredId != selected.id
                ) {
                    holder.lastCenteredId = selected.id
                    BaiduMapRuntime.lastCenteredSelectionId = selected.id
                    map.animateMapStatus(
                        MapStatusUpdateFactory.newLatLngZoom(selectedBd, FOCUS_ZOOM),
                    )
                } else if (!autoFocusSelection && selected != null) {
                    // A map tap already leaves the camera on the new point.
                    // Remember that so returning to this tab does not re-zoom.
                    holder.lastCenteredId = selected.id
                    BaiduMapRuntime.lastCenteredSelectionId = selected.id
                } else if (selected == null) {
                    holder.lastCenteredId = null
                    BaiduMapRuntime.lastCenteredSelectionId = null
                }

                val simulatedBd = if (running) simulated?.let(::toBaidu) else null
                if (simulatedBd == null) {
                    holder.activeMarker?.remove()
                    holder.activeMarker = null
                } else {
                    val marker = holder.activeMarker
                    if (marker == null) {
                        holder.activeMarker = map.addOverlay(
                            MarkerOptions()
                                .position(simulatedBd)
                                .icon(activeIcon)
                                .anchor(0.5f, 0.5f)
                                .scaleX(holder.markerScale)
                                .scaleY(holder.markerScale)
                                .zIndex(10),
                        ) as? Marker
                    } else {
                        marker.position = simulatedBd
                    }
                }
                viewportController.anchor = simulatedBd ?: selectedBd
            },
        )
        if (darkTheme && !mapRevealed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor(mapBackgroundColor(darkTheme))),
            )
        }
        }
    }

    private fun deliver(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun toBaidu(point: GeoPoint): LatLng {
        val bd = CoordinateConverter.wgs84ToBd09(point)
        return LatLng(bd.latitude, bd.longitude)
    }

    private fun fromBaidu(latLng: LatLng): GeoPoint =
        CoordinateConverter.bd09ToWgs84(GeoPoint(latLng.latitude, latLng.longitude))

    private class BaiduMapHolder {
        var selectedMarker: Marker? = null
        var activeMarker: Marker? = null
        var selectedIcon: BitmapDescriptor? = null
        var activeIcon: BitmapDescriptor? = null
        var markerScale: Float = markerScaleForZoom(DEFAULT_ZOOM)
        var lastCenteredId: String? = BaiduMapRuntime.lastCenteredSelectionId
        var lastDarkTheme: Boolean? = null
    }

    private class BaiduMapViewportController(
        private val map: BaiduMap?,
    ) : MapViewportController {
        var anchor: LatLng? = null

        override fun zoomIn() {
            val current = map ?: return
            val zoom = current.mapStatus?.zoom ?: DEFAULT_ZOOM
            current.animateMapStatus(
                MapStatusUpdateFactory.zoomTo((zoom + 1f).coerceAtMost(19f)),
            )
        }

        override fun zoomOut() {
            val current = map ?: return
            val zoom = current.mapStatus?.zoom ?: DEFAULT_ZOOM
            current.animateMapStatus(
                MapStatusUpdateFactory.zoomTo((zoom - 1f).coerceAtLeast(4f)),
            )
        }

        override fun showMyLocation(point: GeoPoint, accuracyMeters: Float) {
            val current = map ?: return
            val bd = CoordinateConverter.wgs84ToBd09(point)
            val target = LatLng(bd.latitude, bd.longitude)
            current.setMyLocationEnabled(true)
            current.setMyLocationData(
                MyLocationData.Builder()
                    .latitude(target.latitude)
                    .longitude(target.longitude)
                    .accuracy(accuracyMeters.coerceAtLeast(0f))
                    .build(),
            )
            val zoom = (current.mapStatus?.zoom ?: DEFAULT_ZOOM).coerceAtLeast(FOCUS_ZOOM)
            current.animateMapStatus(
                MapStatusUpdateFactory.newLatLngZoom(target, zoom),
            )
        }

        override fun recenter() {
            val current = map ?: return
            val target = anchor ?: return
            val zoom = current.mapStatus?.zoom ?: FOCUS_ZOOM
            current.animateMapStatus(
                MapStatusUpdateFactory.newLatLngZoom(target, zoom),
            )
        }
    }

    private fun markerScaleForZoom(zoom: Float): Float =
        2.0.pow(((zoom - FOCUS_ZOOM) * 0.24).toDouble())
            .toFloat()
            .coerceIn(0.62f, 1.3f)

    /** Match the map's own tile palette so blank frames never flash white. */
    private fun mapBackgroundColor(darkTheme: Boolean): Int =
        if (darkTheme) {
            Color.rgb(49, 66, 92)
        } else {
            Color.rgb(245, 244, 244)
        }

    private val DEFAULT_CENTER = GeoPoint(39.9042, 116.4074)
    private const val DEFAULT_ZOOM = 15f
    private const val FOCUS_ZOOM = 17f
}

private object MarkerIcons {
    private val cache = mutableMapOf<String, BitmapDescriptor>()

    fun target(context: Context, color: Int): BitmapDescriptor {
        val key = "target-$color-${context.resources.displayMetrics.density}"
        return cache.getOrPut(key) {
            BitmapDescriptorFactory.fromBitmap(drawTarget(context, color))
        }
    }

    fun active(context: Context, color: Int): BitmapDescriptor {
        val key = "active-$color-${context.resources.displayMetrics.density}"
        return cache.getOrPut(key) {
            BitmapDescriptorFactory.fromBitmap(drawActive(context, color))
        }
    }

    /** A compact target ring for the selected place; no oversized pin. */
    private fun drawTarget(context: Context, color: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (28f * density).roundToInt().coerceAtLeast(36)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = size / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fill.color = withAlpha(color, 0.16f)
        canvas.drawCircle(center, center, size * 0.47f, fill)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            strokeCap = Paint.Cap.ROUND
        }
        ring.color = color
        canvas.drawCircle(center, center, size * 0.26f, ring)

        fill.color = color
        canvas.drawCircle(center, center, size * 0.085f, fill)
        return bitmap
    }

    /**
     * A slim navigation-style arrow for the simulated position. Deliberately
     * no circular dot or halo, and it follows the theme's primary color so it
     * remains readable on dark map tiles without using a red accent.
     */
    private fun drawActive(context: Context, color: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (26f * density).roundToInt().coerceAtLeast(36)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val side = size.toFloat()
        val arrow = Path().apply {
            moveTo(side * 0.50f, side * 0.08f)
            lineTo(side * 0.88f, side * 0.90f)
            lineTo(side * 0.50f, side * 0.70f)
            lineTo(side * 0.12f, side * 0.90f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
            setShadowLayer(2f * density, 0f, 0.8f * density, withAlpha(Color.BLACK, 0.38f))
        }
        canvas.drawPath(arrow, paint)
        return bitmap
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb(
            (alpha * 255f).roundToInt(),
            Color.red(color),
            Color.green(color),
            Color.blue(color),
        )
}
