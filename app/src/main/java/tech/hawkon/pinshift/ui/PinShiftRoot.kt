package tech.hawkon.pinshift.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.ui.screens.AboutScreen
import tech.hawkon.pinshift.ui.screens.DiagnosticsScreen
import tech.hawkon.pinshift.ui.screens.HistoryScreen
import tech.hawkon.pinshift.ui.screens.LegalScreen
import tech.hawkon.pinshift.ui.screens.MapHomeScreen
import tech.hawkon.pinshift.ui.screens.MapSettingsScreen
import tech.hawkon.pinshift.ui.screens.OnboardingScreen
import tech.hawkon.pinshift.ui.screens.SettingsScreen
import tech.hawkon.pinshift.ui.screens.SpeedSettingsScreen
import tech.hawkon.pinshift.ui.screens.UsageGuideScreen
import tech.hawkon.pinshift.util.useHistoryPlace

private enum class MainTab(val label: String, val icon: ImageVector) {
    MAP("地图", Icons.Outlined.Map),
    HISTORY("历史", Icons.Outlined.History),
    SETTINGS("设置", Icons.Outlined.Settings),
}

@Composable
fun PinShiftRoot(app: PinShiftApplication) {
    val settings by app.store.settings.collectAsStateWithLifecycle()
    if (!settings.consentAccepted || !settings.onboardingComplete) {
        OnboardingScreen(app)
        return
    }

    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        app.store.updateSettings { settings -> settings.copy(notificationPrompted = true) }
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !settings.notificationPrompted &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var tabName by rememberSaveable { mutableStateOf(MainTab.MAP.name) }
    val tab = MainTab.entries.firstOrNull { it.name == tabName } ?: MainTab.MAP
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var documentReturn by rememberSaveable { mutableStateOf<String?>(null) }
    var searchRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    val stateHolder = rememberSaveableStateHolder()

    BackHandler(enabled = detail != null) {
        detail = if (detail == "legal" || detail == "usage") documentReturn else null
    }

    if (detail == "legal") {
        LegalScreen(onBack = { detail = documentReturn })
        return
    }
    if (detail == "usage") {
        UsageGuideScreen(onBack = { detail = documentReturn })
        return
    }
    if (showSetup) {
        OnboardingScreen(
            app = app,
            onBack = { showSetup = false },
            onFinished = { showSetup = false },
        )
        return
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!imeVisible) {
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    MainTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = {
                                detail = null
                                tabName = item.name
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (detail == "about") {
                AboutScreen(
                    onBack = { detail = null },
                    onOpenLegal = {
                        documentReturn = "about"
                        detail = "legal"
                    },
                    onOpenUsageGuide = {
                        documentReturn = "about"
                        detail = "usage"
                    },
                )
            } else if (detail == "map_settings") {
                MapSettingsScreen(app = app, onBack = { detail = null })
            } else if (detail == "speed_presets") {
                SpeedSettingsScreen(app = app, onBack = { detail = null })
            } else if (detail == "diagnostics") {
                DiagnosticsScreen(app = app, onBack = { detail = null })
            } else stateHolder.SaveableStateProvider(tab.name) {
                when (tab) {
                    MainTab.MAP -> MapHomeScreen(
                        app = app,
                        searchRequest = searchRequest,
                        onSearchRequestHandled = { searchRequest = null },
                        onOpenMapSettings = { detail = "map_settings" },
                        onOpenLegal = {
                            documentReturn = null
                            detail = "legal"
                        },
                        onOpenPermissions = { showSetup = true },
                    )
                    MainTab.HISTORY -> HistoryScreen(
                        app = app,
                        onChoosePlace = { place ->
                            BaiduMapRuntime.lastCenteredSelectionId = null
                            useHistoryPlace(app.store, place, settings)
                            val selected = app.store.selection.value
                            if (selected != null && app.runtime.isRunning) {
                                app.runtime.moveTo(selected.point, selected.name)
                            }
                            tabName = MainTab.MAP.name
                        },
                        onSearchKeyword = { keyword ->
                            searchRequest = keyword
                            tabName = MainTab.MAP.name
                        },
                        onOpenPermissions = { showSetup = true },
                    )
                    MainTab.SETTINGS -> SettingsScreen(
                        app = app,
                        onOpenAbout = { detail = "about" },
                        onOpenDiagnostics = { detail = "diagnostics" },
                        onOpenSpeedSettings = { detail = "speed_presets" },
                        onOpenPermissions = { showSetup = true },
                    )
                }
            }
        }
    }
}
