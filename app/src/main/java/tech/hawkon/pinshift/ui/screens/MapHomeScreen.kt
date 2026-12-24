package tech.hawkon.pinshift.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditLocationAlt
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.map.MapAvailability
import tech.hawkon.pinshift.map.MapPlugin
import tech.hawkon.pinshift.map.MapRegistry
import tech.hawkon.pinshift.map.MapSearchHandle
import tech.hawkon.pinshift.map.MapSearchOutcome
import tech.hawkon.pinshift.map.MapSearchResult
import tech.hawkon.pinshift.map.MapViewportController
import tech.hawkon.pinshift.system.DeviceLocation
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.ui.components.BottomActionBar
import tech.hawkon.pinshift.ui.components.ChoicePill
import tech.hawkon.pinshift.ui.components.InfoBanner
import tech.hawkon.pinshift.ui.components.InfoValueRow
import tech.hawkon.pinshift.ui.components.MessageDialog
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.ui.components.PrimaryButton
import tech.hawkon.pinshift.ui.components.SecondaryButton
import tech.hawkon.pinshift.ui.components.SectionCard
import tech.hawkon.pinshift.ui.theme.LocalPinShiftColors
import tech.hawkon.pinshift.util.restartApp
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay

private sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Results(val items: List<MapSearchResult>) : SearchUiState
    data class Message(val text: String) : SearchUiState
}

@Composable
fun MapHomeScreen(
    app: PinShiftApplication,
    searchRequest: String?,
    onSearchRequestHandled: () -> Unit,
    onOpenMapSettings: () -> Unit,
    onOpenLegal: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val selection by app.store.selection.collectAsStateWithLifecycle()
    val history by app.store.history.collectAsStateWithLifecycle()
    val runtimeState by app.runtime.state.collectAsStateWithLifecycle()
    val overlayVisible by app.overlay.visible.collectAsStateWithLifecycle()
    val plugin = remember(settings.mapProviderId) { MapRegistry.byId(settings.mapProviderId) }
    val availability = plugin.availability(settings)
    val mapReady = availability is MapAvailability.Ready
    val unavailable = availability as? MapAvailability.Unavailable
    val mapActionLabel = when {
        unavailable == null -> null
        unavailable.needsKey -> "填写百度地图 AK"
        unavailable.needsRestart -> "重启应用"
        unavailable.needsConsent -> "查看用户协议"
        else -> null
    }
    val mapAction: (() -> Unit)? = when {
        unavailable == null -> null
        unavailable.needsKey -> onOpenMapSettings
        unavailable.needsRestart -> ({ restartApp(context) })
        unavailable.needsConsent -> ({ onOpenLegal() })
        else -> null
    }
    val palette = LocalPinShiftColors.current

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var message by remember { mutableStateOf<String?>(null) }
    var showMockGuide by remember { mutableStateOf(false) }
    var coordinateDialogVisible by rememberSaveable { mutableStateOf(false) }
    var startRequested by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchPanelVisible by remember { mutableStateOf(false) }
    var searchState by remember { mutableStateOf<SearchUiState>(SearchUiState.Idle) }
    var searchHandle by remember { mutableStateOf<MapSearchHandle?>(null) }
    var immediateNextSearch by remember { mutableStateOf(false) }
    var searchRevision by remember { mutableStateOf(0) }
    var mapViewport by remember { mutableStateOf<MapViewportController?>(null) }
    var locating by remember { mutableStateOf(false) }
    // A counter, not a boolean: the effect suspends while resolving a fix.
    // Flipping the effect's own key before that suspension would cancel it
    // immediately and the locate action would silently do nothing.
    var locateRequest by remember { mutableStateOf(0) }
    var lastMapTapSelectionId by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (DeviceDiagnostics.hasFineLocation(context)) {
            startRequested = true
        } else {
            message = "未获得精确位置权限，无法启动位置模拟。"
        }
    }
    val locatePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (DeviceLocation.hasPermission(context)) {
            locateRequest++
        } else {
            message = "未获得位置权限，无法定位到当前位置。"
        }
    }

    fun dismissSearchPanel() {
        searchHandle?.cancel()
        searchHandle = null
        searchPanelVisible = false
        searchState = SearchUiState.Idle
        immediateNextSearch = false
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun submitSearch(raw: String) {
        val query = raw.trim()
        if (query.isEmpty()) {
            searchPanelVisible = false
            return
        }
        searchQuery = query
        app.store.addSearch(query)
        searchPanelVisible = true
        immediateNextSearch = true
        searchRevision++
        keyboard?.hide()
    }

    fun locateMyLocation() {
        dismissSearchPanel()
        if (app.runtime.state.value.running) {
            mapViewport?.recenter()
            return
        }
        if (!DeviceLocation.hasPermission(context)) {
            locatePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            return
        }
        if (!locating) locateRequest++
    }

    fun toggleFloatingWindow() {
        if (app.overlay.visible.value) {
            app.overlay.hide()
            return
        }
        if (!DeviceDiagnostics.canDrawOverlays(context)) {
            DeviceDiagnostics.openOverlaySettings(context)
            message = "请允许「移点」显示在其他应用上层，返回后再次点击底栏的浮窗图标。"
        } else if (!app.overlay.show()) {
            message = "悬浮窗显示失败，请检查悬浮窗权限后重试。"
        }
    }

    fun closeCoordinateDialog() {
        focusManager.clearFocus()
        keyboard?.hide()
        coordinateDialogVisible = false
    }

    LaunchedEffect(coordinateDialogVisible) {
        if (!coordinateDialogVisible) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    LaunchedEffect(startRequested) {
        if (!startRequested) return@LaunchedEffect
        if (!DeviceDiagnostics.hasFineLocation(context)) {
            startRequested = false
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            return@LaunchedEffect
        }
        if (!DeviceDiagnostics.isMockLocationAllowed(context)) {
            startRequested = false
            showMockGuide = true
            return@LaunchedEffect
        }
        val place = app.store.selection.value
        if (place == null) {
            startRequested = false
            message = "请先选择一个位置，再开始模拟。"
            return@LaunchedEffect
        }
        app.runtime.startOrMoveTo(place.point, place.name)
        if (app.runtime.state.value.running) {
            if (DeviceDiagnostics.canDrawOverlays(context)) {
                if (!app.overlay.show()) {
                    message = "模拟已开始，但悬浮窗显示失败，请检查悬浮窗权限后重试。"
                }
            } else {
                message = "模拟已开始。要使用悬浮摇杆，请点击底栏的浮窗图标并允许悬浮窗权限。"
            }
        }
        startRequested = false
    }

    LaunchedEffect(locateRequest) {
        if (locateRequest == 0) return@LaunchedEffect
        if (app.runtime.state.value.running) {
            mapViewport?.recenter()
            return@LaunchedEffect
        }
        val viewport = mapViewport
        if (viewport == null) {
            message = "地图尚未准备好，请稍后重试。"
            return@LaunchedEffect
        }
        locating = true
        try {
            val fix = DeviceLocation.currentLocation(context)
            if (fix == null) {
                message = "暂时无法获取当前位置，请确认系统定位已开启后重试。"
            } else {
                message = null
                viewport.showMyLocation(fix.point, fix.accuracyMeters)
            }
        } finally {
            locating = false
        }
    }

    LaunchedEffect(searchRequest, plugin.id, mapReady) {
        val request = searchRequest
        if (!request.isNullOrBlank()) {
            onSearchRequestHandled()
            when {
                plugin.id != MapProviderIds.BAIDU -> {
                    message = "当前为坐标模式，不支持在线搜索。请切换到百度地图后再试。"
                }
                !mapReady -> {
                    message = "百度地图尚未就绪，暂时无法搜索。"
                }
                else -> {
                    searchPanelVisible = true
                    submitSearch(request)
                }
            }
        }
    }

    var lastUsedPluginId by rememberSaveable { mutableStateOf(plugin.id) }
    LaunchedEffect(plugin.id) {
        if (lastUsedPluginId != plugin.id) {
            lastUsedPluginId = plugin.id
            searchHandle?.cancel()
            searchHandle = null
            searchState = SearchUiState.Idle
            searchPanelVisible = false
            immediateNextSearch = false
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    LaunchedEffect(searchQuery, searchRevision, plugin.id, mapReady, searchPanelVisible) {
        val query = searchQuery.trim()
        searchHandle?.cancel()
        searchHandle = null
        if (query.isEmpty()) {
            searchState = SearchUiState.Idle
            immediateNextSearch = false
            return@LaunchedEffect
        }
        if (!searchPanelVisible || !mapReady || plugin.id != MapProviderIds.BAIDU) {
            immediateNextSearch = false
            return@LaunchedEffect
        }
        if (!immediateNextSearch) {
            delay(250)
        }
        immediateNextSearch = false
        searchState = SearchUiState.Loading
        searchHandle = plugin.search(query) { outcome ->
            if (searchQuery.trim() == query) {
                searchState = when (outcome) {
                    is MapSearchOutcome.Success -> SearchUiState.Results(outcome.results)
                    is MapSearchOutcome.Empty -> SearchUiState.Message(outcome.message)
                    is MapSearchOutcome.Failure -> SearchUiState.Message(outcome.message)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { searchHandle?.cancel() }
    }

    BackHandler(enabled = searchPanelVisible) {
        dismissSearchPanel()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding(),
        ) {
            PinShiftTopBar(
                title = "移点 PinShift",
                showStatus = true,
                onOpenPermissions = onOpenPermissions,
            )

            MapModeSwitcher(
                selectedProviderId = settings.mapProviderId,
                onSelect = { providerId ->
                    if (providerId != settings.mapProviderId) {
                        val updated = app.store.updateSettings {
                            it.copy(mapProviderId = providerId)
                        }
                        if (providerId == MapProviderIds.BAIDU) {
                            BaiduMapRuntime.initializeIfPossible(context.applicationContext, updated)
                        }
                    }
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (mapReady) {
                    plugin.MapCanvas(
                        modifier = Modifier.fillMaxSize(),
                        selected = selection,
                        simulated = runtimeState.point.takeIf { runtimeState.running },
                        running = runtimeState.running,
                        onPick = { point ->
                            dismissSearchPanel()
                            val place = app.store.chooseMapPoint(point)
                            lastMapTapSelectionId = place.id
                            app.runtime.moveTo(place.point, place.name)
                            plugin.reverseGeocode(point) { result ->
                                result.onSuccess { resolved ->
                                    app.store.renamePlace(place.id, resolved.name, resolved.address)
                                    if (app.runtime.isRunning && app.store.selection.value?.id == place.id) {
                                        app.runtime.moveTo(place.point, resolved.name)
                                    }
                                }
                            }
                        },
                        onViewportReady = { mapViewport = it },
                        autoFocusSelection = selection?.id != lastMapTapSelectionId,
                    )
                    if (settings.mapProviderId == MapProviderIds.BAIDU) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxSize(),
                        ) {
                            MapOverlayToolbar(
                                searchQuery = searchQuery,
                                onSearchQueryChange = {
                                    searchQuery = it
                                    immediateNextSearch = false
                                    searchPanelVisible = it.isNotBlank()
                                },
                                onSearch = { submitSearch(searchQuery) },
                                onSearchFieldFocused = { focused ->
                                    if (focused && searchQuery.isNotBlank()) {
                                        searchPanelVisible = true
                                    }
                                },
                                onCoordinate = {
                                    dismissSearchPanel()
                                    coordinateDialogVisible = true
                                },
                                onMapSettings = {
                                    dismissSearchPanel()
                                    onOpenMapSettings()
                                },
                            )
                            if (searchPanelVisible && searchQuery.isNotBlank()) {
                                MapSearchResultsPanel(
                                    query = searchQuery,
                                    state = searchState,
                                    onRetry = { submitSearch(searchQuery) },
                                    onPick = { result ->
                                        val query = searchQuery.trim()
                                        if (query.isNotEmpty()) app.store.addSearch(query)
                                        val place = Place(
                                            id = UUID.randomUUID().toString(),
                                            name = result.name,
                                            address = result.address,
                                            point = result.point,
                                            createdAtEpochMs = System.currentTimeMillis(),
                                        )
                                        app.store.choosePlace(place)
                                        app.runtime.moveTo(place.point, place.name)
                                        searchQuery = result.name
                                        dismissSearchPanel()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .heightIn(max = 360.dp)
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                )
                            }
                        }
                        if (!searchPanelVisible) {
                            MapViewportControls(
                                simulating = runtimeState.running,
                                locating = locating,
                                onZoomIn = { mapViewport?.zoomIn() },
                                onZoomOut = { mapViewport?.zoomOut() },
                                onLocate = { locateMyLocation() },
                                modifier = Modifier.align(Alignment.BottomEnd),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CoordinateOverlayButton(onClick = { coordinateDialogVisible = true })
                            CoordinateSettingsButton(
                                onClick = {
                                    dismissSearchPanel()
                                    onOpenMapSettings()
                                },
                            )
                        }
                    }
                } else {
                    MapUnavailablePanel(
                        unavailable = availability as MapAvailability.Unavailable,
                        onUseCoordinates = {
                            app.store.updateSettings {
                                it.copy(mapProviderId = MapProviderIds.COORDINATES)
                            }
                        },
                    )
                }
            }

            if (mapReady) {
                MapBottomControls(
                    selection = selection,
                    emptyHint = if (plugin.id == MapProviderIds.COORDINATES) {
                        "输入坐标或从历史选择"
                    } else {
                        "点地图、搜索或输入坐标"
                    },
                    running = runtimeState.running,
                    overlayVisible = overlayVisible,
                    mainEnabled = runtimeState.running || selection != null,
                    onToggleOverlay = { toggleFloatingWindow() },
                    onMainClick = {
                        if (runtimeState.running) app.runtime.stop() else startRequested = true
                    },
                )
            } else {
                val bottomIsMapAction = !runtimeState.running && mapAction != null
                BottomActionBar(
                    label = when {
                        runtimeState.running -> "停止模拟"
                        bottomIsMapAction && mapActionLabel != null -> mapActionLabel
                        else -> "开始模拟"
                    },
                    icon = when {
                        runtimeState.running -> Icons.Rounded.PowerSettingsNew
                        bottomIsMapAction -> when {
                            unavailable?.needsKey == true -> Icons.Outlined.Key
                            unavailable?.needsRestart == true -> Icons.Outlined.Refresh
                            else -> Icons.Outlined.Description
                        }
                        else -> Icons.Rounded.PlayArrow
                    },
                    enabled = runtimeState.running || bottomIsMapAction,
                    onClick = {
                        when {
                            runtimeState.running -> app.runtime.stop()
                            mapAction != null -> mapAction()
                            else -> startRequested = true
                        }
                    },
                )
            }
        }

        if (coordinateDialogVisible) {
            CoordinateInputDialog(
                current = selection,
                onDismiss = { closeCoordinateDialog() },
                onConfirm = { point ->
                    val place = Place(
                        id = UUID.randomUUID().toString(),
                        name = "坐标输入",
                        address = "",
                        point = point,
                        createdAtEpochMs = System.currentTimeMillis(),
                    )
                    app.store.choosePlace(place)
                    app.runtime.moveTo(point, place.name)
                    closeCoordinateDialog()
                    searchQuery = ""
                },
            )
        }

        if (showMockGuide) {
            AlertDialog(
                onDismissRequest = { showMockGuide = false },
                title = { Text("授权模拟位置", fontWeight = FontWeight.SemiBold) },
                text = {
                    Column {
                        Text("Android 需要您在系统设置中指定模拟位置应用，应用无法自行授予此权限。")
                        Spacer(Modifier.height(10.dp))
                        Text("1. 打开开发者选项（如尚未开启，可在“关于手机”中连续点击版本号开启）。")
                        Spacer(Modifier.height(4.dp))
                        Text("2. 找到“选择模拟位置信息应用”。")
                        Spacer(Modifier.height(4.dp))
                        Text("3. 选择「移点」。")
                        Spacer(Modifier.height(4.dp))
                        Text("4. 返回后点击“我已设置，重试”。")
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showMockGuide = false
                        DeviceDiagnostics.openDeveloperOptions(context)
                    }) { Text("前往开发者选项") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { showMockGuide = false }) { Text("稍后") }
                        TextButton(onClick = {
                            showMockGuide = false
                            startRequested = true
                        }) { Text("我已设置，重试") }
                    }
                },
            )
        }

        message?.let { text ->
            MessageDialog(
                title = "提示",
                message = text,
                onConfirm = { message = null },
                onDismiss = { message = null },
                dismissLabel = "关闭",
            )
        }

        runtimeState.error?.let { error ->
            MessageDialog(
                title = "无法模拟位置",
                message = error,
                onConfirm = { app.runtime.clearError() },
                onDismiss = { app.runtime.clearError() },
                dismissLabel = "关闭",
            )
        }
    }
}

@Composable
private fun RunningStatusCard(
    app: PinShiftApplication,
    overlayShown: Boolean,
) {
    val state by app.runtime.state.collectAsStateWithLifecycle()
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val activePreset = settings.speedPresets.firstOrNull {
        it.id == state.activePresetId
    } ?: settings.speedPresets.firstOrNull()
    SectionCard(title = "模拟状态") {
        InfoValueRow(
            label = "当前模拟坐标（WGS-84）",
            value = state.point?.let { formatPoint(it.latitude, it.longitude) } ?: "—",
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "摇杆模式",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${activePreset?.name ?: "默认"} · ${formatSpeed(activePreset?.speedMps ?: 1.2)} m/s",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (overlayShown) {
                "悬浮窗已显示。拖动摇杆圆点可以移动位置，停住约 0.3 秒锁定方向；锁定后松手继续移动。"
            } else {
                "点击底栏的浮窗图标即可显示或隐藏悬浮窗；主页面、悬浮面板或通知栏的“停止”按钮都可结束模拟。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.warnings.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            InfoBanner(
                text = "部分位置源不可用：${state.warnings.joinToString("；")}",
                container = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun MapBottomControls(
    selection: Place?,
    emptyHint: String,
    running: Boolean,
    overlayVisible: Boolean,
    mainEnabled: Boolean,
    onToggleOverlay: () -> Unit,
    onMainClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = modifier.fillMaxWidth(), color = colors.surface) {
        Column {
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = if (selection != null) {
                        colors.primary
                    } else {
                        colors.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selection?.name ?: "选择一个位置",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selection != null) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            selection == null -> emptyHint
                            selection.address.isNotBlank() -> selection.address
                            else -> formatPoint(selection.point.latitude, selection.point.longitude)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                FloatingWindowIconButton(
                    visible = overlayVisible,
                    onClick = onToggleOverlay,
                )
                Spacer(Modifier.width(10.dp))
                MainRoundButton(
                    running = running,
                    enabled = mainEnabled,
                    onClick = onMainClick,
                )
            }
        }
    }
}

@Composable
private fun FloatingWindowIconButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = if (visible) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val content = if (visible) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
    }
    Surface(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.size(22.dp)) {
                Icon(
                    imageVector = Icons.Outlined.PictureInPictureAlt,
                    contentDescription = if (visible) "隐藏浮窗" else "显示浮窗",
                    modifier = Modifier.matchParentSize(),
                )
                if (!visible) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawLine(
                            color = content,
                            start = Offset(size.width * 0.12f, size.height * 0.88f),
                            end = Offset(size.width * 0.88f, size.height * 0.12f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainRoundButton(
    running: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
            running -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.primary
        },
        contentColor = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            running -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onPrimary
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (running) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                contentDescription = if (running) "停止模拟" else "开始模拟",
                modifier = Modifier.size(if (running) 22.dp else 26.dp),
            )
        }
    }
}

@Composable
private fun MapUnavailablePanel(
    unavailable: MapAvailability.Unavailable,
    onUseCoordinates: () -> Unit,
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(container, MaterialTheme.colorScheme.surfaceContainer),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "地图未启用",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = unavailable.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onUseCoordinates) {
                Text("改用坐标模式", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapSearchSheet(
    query: String,
    state: SearchUiState,
    recent: List<String>,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onRecentKeyword: (String) -> Unit,
    onPick: (MapSearchResult) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (query.isBlank()) "搜索地点" else "搜索“$query”",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭搜索")
                }
            }
            Spacer(Modifier.height(4.dp))
            when (state) {
                SearchUiState.Idle -> {
                    if (recent.isEmpty()) {
                        Text(
                            text = "输入地点名称或地址开始搜索。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "最近搜索",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            recent.forEach { keyword ->
                                ChoicePill(
                                    text = keyword,
                                    selected = false,
                                    onClick = { onRecentKeyword(keyword) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "搜索由当前地图服务提供。若切换为坐标模式，将无法在线搜索。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SearchUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 34.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("正在搜索…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is SearchUiState.Results -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.items) { result ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(result) },
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                    Text(
                                        text = result.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (result.address.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = result.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "WGS-84  ${formatPoint(result.point.latitude, result.point.longitude)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                is SearchUiState.Message -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onRetry) { Text("重试") }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapOverlayToolbar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSearchFieldFocused: (Boolean) -> Unit,
    onCoordinate: () -> Unit,
    onMapSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { onSearchFieldFocused(it.isFocused) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                decorationBox = { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "搜索地点或地址",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "清空搜索",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                },
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 1.dp)
                    .width(1.dp)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            )
            IconButton(
                onClick = onCoordinate,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.EditLocationAlt,
                    contentDescription = "输入坐标",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(
                onClick = onMapSettings,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "地图设置",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun MapViewportControls(
    simulating: Boolean,
    locating: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onLocate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(12.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f),
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onZoomIn,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "放大地图",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            HorizontalDivider(
                modifier = Modifier.width(24.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            IconButton(
                onClick = onZoomOut,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "缩小地图",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            HorizontalDivider(
                modifier = Modifier.width(24.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            IconButton(
                onClick = onLocate,
                enabled = !locating,
                modifier = Modifier.size(44.dp),
            ) {
                if (locating) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .semantics { contentDescription = "正在获取当前位置" },
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = if (simulating) "回到模拟位置" else "定位到我的位置",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MapSearchResultsPanel(
    query: String,
    state: SearchUiState,
    onRetry: () -> Unit,
    onPick: (MapSearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
        ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        when (state) {
            SearchUiState.Idle, SearchUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "正在搜索…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is SearchUiState.Results -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(state.items) { result ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(result) }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                        ) {
                            Text(
                                text = result.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (result.address.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = result.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        )
                    }
                }
            }
            is SearchUiState.Message -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (query.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onRetry) { Text("重试") }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoordinateOverlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.EditLocationAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "输入坐标",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CoordinateSettingsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "地图设置",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun MapModeSwitcher(
    selectedProviderId: String,
    onSelect: (String) -> Unit,
) {
    val options = listOf(
        Triple(MapProviderIds.BAIDU, "百度地图", Icons.Outlined.Map),
        Triple(MapProviderIds.COORDINATES, "坐标模式", Icons.Outlined.Layers),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        options.forEach { (providerId, label, icon) ->
            val active = selectedProviderId == providerId
            Surface(
                onClick = { onSelect(providerId) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = label,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

fun formatPoint(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.6f, %.6f", latitude, longitude)

fun formatSpeed(value: Double): String = String.format(Locale.US, "%.1f", value)
