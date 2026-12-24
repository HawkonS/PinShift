package tech.hawkon.pinshift.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.map.MapAvailability
import tech.hawkon.pinshift.map.MapRegistry
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.ui.theme.LocalPinShiftColors

private const val MAX_EVENTS = 60
private const val COLLAPSED_EVENTS = 8
private const val REQUIRED_CHECKS = 2

@SuppressLint("MissingPermission")
@Composable
fun DiagnosticsScreen(
    app: PinShiftApplication,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val runtimeState by app.runtime.state.collectAsStateWithLifecycle()
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var events by remember { mutableStateOf(listOf<DiagnosticEvent>()) }
    val pendingEvents = remember { ArrayDeque<DiagnosticEvent>() }
    var paused by rememberSaveable { mutableStateOf(false) }
    var showAllEvents by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { tick = System.currentTimeMillis() }

    val hasLocationPermission = DeviceDiagnostics.hasFineLocation(context) ||
        DeviceDiagnostics.hasCoarseLocation(context)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        tick = System.currentTimeMillis()
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            tick = System.currentTimeMillis()
            if (pendingEvents.isNotEmpty()) {
                val batch = pendingEvents.toList()
                pendingEvents.clear()
                events = batch.fold(events) { current, event ->
                    mergeDiagnosticEvent(current, event, MAX_EVENTS)
                }
            }
            delay(1_000L)
        }
    }

    DisposableEffect(hasLocationPermission, paused) {
        if (!hasLocationPermission || paused) {
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(LocationManager::class.java)
        fun add(event: DiagnosticEvent) {
            // Test providers can emit several fixes per second. Buffer them and
            // commit once per UI tick so the page stays quiet and readable.
            pendingEvents.addLast(event)
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                add(
                    DiagnosticEvent.Fix(
                        timeMs = System.currentTimeMillis(),
                        provider = location.provider ?: LocationManager.GPS_PROVIDER,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = location.accuracy,
                        isMock = location.isMockFix(),
                    ),
                )
            }

            override fun onProviderEnabled(provider: String) {
                add(DiagnosticEvent.ProviderState(System.currentTimeMillis(), provider, true))
            }

            override fun onProviderDisabled(provider: String) {
                add(DiagnosticEvent.ProviderState(System.currentTimeMillis(), provider, false))
            }

            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }
        for (provider in providers) {
            try {
                manager?.requestLocationUpdates(provider, 1_000L, 0f, listener)
            } catch (error: Throwable) {
                add(
                    DiagnosticEvent.Notice(
                        timeMs = System.currentTimeMillis(),
                        message = "无法监听 ${providerLabel(provider)}：${error.message ?: error.javaClass.simpleName}",
                        isError = true,
                    ),
                )
            }
        }
        onDispose {
            try {
                manager?.removeUpdates(listener)
            } catch (_: Throwable) {
                // The manager may already be gone.
            }
        }
    }

    val now = tick
    val fine = DeviceDiagnostics.hasFineLocation(context)
    val coarse = DeviceDiagnostics.hasCoarseLocation(context)
    val mockAllowed = DeviceDiagnostics.isMockLocationAllowed(context)
    val gpsEnabled = DeviceDiagnostics.isGpsEnabled(context)
    val networkEnabled = DeviceDiagnostics.isNetworkEnabled(context)
    val overlayAllowed = DeviceDiagnostics.canDrawOverlays(context)
    val developerOptions = DeviceDiagnostics.isDeveloperOptionsEnabled(context)
    val gpsLocation = DeviceDiagnostics.lastKnownLocation(context, LocationManager.GPS_PROVIDER)
    val networkLocation = DeviceDiagnostics.lastKnownLocation(context, LocationManager.NETWORK_PROVIDER)
    val fusedSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val fusedEnabled = fusedSupported &&
        DeviceDiagnostics.isProviderEnabled(context, LocationManager.FUSED_PROVIDER)
    val fusedLocation = if (fusedSupported) {
        DeviceDiagnostics.lastKnownLocation(context, LocationManager.FUSED_PROVIDER)
    } else {
        null
    }
    val plugin = MapRegistry.byId(settings.mapProviderId)
    val availability = plugin.availability(settings)
    val pluginTitle = context.getString(plugin.titleRes)
    val palette = LocalPinShiftColors.current

    val passedChecks = listOf(fine, mockAllowed).count { it }
    val ready = fine && mockAllowed
    val requestLocation = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }
    val missingAction: Pair<String, () -> Unit>? = when {
        !fine && coarse -> "在应用设置中开启精确位置" to { DeviceDiagnostics.openAppSettings(context) }
        !fine -> "授予位置权限" to requestLocation
        !mockAllowed -> "前往开发者选项" to { DeviceDiagnostics.openDeveloperOptions(context) }
        else -> null
    }
    val mapServiceText = when (availability) {
        is MapAvailability.Ready -> "$pluginTitle · 已就绪"
        is MapAvailability.Unavailable -> "$pluginTitle · ${availability.reason}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PinShiftTopBar(title = "定位诊断", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp, bottom = 28.dp),
        ) {
            DiagnosticsSummary(
                ready = ready,
                running = runtimeState.running,
                passed = passedChecks,
                required = REQUIRED_CHECKS,
                placeName = runtimeState.placeName,
                nowMs = now,
                actionLabel = missingAction?.first,
                onAction = missingAction?.second,
                warnings = runtimeState.warnings,
            )

            Spacer(Modifier.height(24.dp))
            SectionTitle("运行准备")
            Spacer(Modifier.height(4.dp))
            PermissionRow(
                title = "位置权限",
                detail = when {
                    fine -> "精确位置可用于读取系统位置并写入模拟位置"
                    coarse -> "当前仅有大致位置，模拟位置需要精确位置"
                    else -> "用于读取系统位置并写入模拟位置"
                },
                status = when {
                    fine -> "已授权"
                    coarse -> "仅大致"
                    else -> "未授权"
                },
                statusColor = if (fine) palette.success else MaterialTheme.colorScheme.tertiary,
                onClick = if (fine || coarse) {
                    { DeviceDiagnostics.openAppSettings(context) }
                } else {
                    requestLocation
                },
            )
            Hairline()
            PermissionRow(
                title = "模拟位置授权",
                detail = when {
                    mockAllowed -> "「移点」已被设为模拟位置信息应用"
                    developerOptions -> "在开发者选项中选择「移点」"
                    else -> "请先开启开发者选项，再选择「移点」"
                },
                status = if (mockAllowed) "已授权" else "未授权",
                statusColor = if (mockAllowed) palette.success else MaterialTheme.colorScheme.tertiary,
                onClick = { DeviceDiagnostics.openDeveloperOptions(context) },
            )
            Hairline()
            PermissionRow(
                title = "悬浮窗权限",
                detail = if (overlayAllowed) "可用于显示悬浮摇杆" else "仅在使用悬浮摇杆时需要",
                status = if (overlayAllowed) "已授权" else "未开启",
                statusColor = if (overlayAllowed) palette.success else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { DeviceDiagnostics.openOverlaySettings(context) },
            )

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("定位数据源", Modifier.weight(1f))
                TextButton(
                    onClick = { DeviceDiagnostics.openLocationSettings(context) },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(
                        text = "定位设置",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            ProviderBlock(
                name = "GPS",
                enabled = gpsEnabled,
                location = gpsLocation,
                hasPermission = hasLocationPermission,
                nowMs = now,
            )
            Hairline()
            ProviderBlock(
                name = "NETWORK",
                enabled = networkEnabled,
                location = networkLocation,
                hasPermission = hasLocationPermission,
                nowMs = now,
            )
            if (fusedSupported) {
                Hairline()
                ProviderBlock(
                    name = "FUSED",
                    enabled = fusedEnabled,
                    location = fusedLocation,
                    hasPermission = hasLocationPermission,
                    nowMs = now,
                )
            }

            Spacer(Modifier.height(24.dp))
            EventsSection(
                events = events,
                nowMs = now,
                paused = paused,
                hasPermission = hasLocationPermission,
                showAll = showAllEvents,
                onTogglePause = { paused = !paused },
                onClear = {
                    pendingEvents.clear()
                    events = emptyList()
                    showAllEvents = false
                },
                onToggleShowAll = { showAllEvents = !showAllEvents },
            )

            Spacer(Modifier.height(24.dp))
            SectionTitle("设备与服务")
            Spacer(Modifier.height(4.dp))
            InfoRow("系统版本", DeviceDiagnostics.androidVersionLabel())
            InfoRow("应用包名", context.packageName, monospace = true)
            InfoRow("地图服务", mapServiceText)
            InfoRow("开发者选项", if (developerOptions) "已开启" else "未开启")
            InfoRow(
                label = "模拟会话",
                value = if (runtimeState.running) {
                    "运行中 · ${runtimeState.placeName.ifBlank { "未命名位置" }}"
                } else {
                    "未运行"
                },
            )

            Spacer(Modifier.height(20.dp))
            Text(
                text = "仅显示系统 Provider 上报的位置，无法判断第三方应用是否过滤模拟位置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DiagnosticsSummary(
    ready: Boolean,
    running: Boolean,
    passed: Int,
    required: Int,
    placeName: String,
    nowMs: Long,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    warnings: List<String>,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "运行状态",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "自动刷新 · ${formatClock(nowMs)}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = when {
            running -> "正在模拟位置"
            ready -> "模拟位置已就绪"
            else -> "还差 ${required - passed} 项设置"
        },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (ready || running) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.tertiary
        },
    )
    Spacer(Modifier.height(2.dp))
    Text(
        text = when {
            running -> placeName.ifBlank { "未命名位置" }
            ready -> "位置权限和模拟位置授权均已开启。"
            else -> "完成下方设置后即可开始模拟位置。"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (actionLabel != null && onAction != null) {
        Spacer(Modifier.height(2.dp))
        TextButton(
            onClick = onAction,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }
    if (warnings.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = "部分位置源不可用：${warnings.joinToString("；")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
}

@Composable
private fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Hairline() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    status: String,
    statusColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ProviderBlock(
    name: String,
    enabled: Boolean,
    location: Location?,
    hasPermission: Boolean,
    nowMs: Long,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (enabled) "已开启" else "已关闭",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasPermission && location != null) {
                Spacer(Modifier.weight(1f))
                val isMock = location.isMockFix()
                Text(
                    text = if (isMock) "模拟位置" else "系统位置",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (isMock) {
                        LocalPinShiftColors.current.success
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        when {
            !hasPermission -> {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "缺少位置权限，无法读取最近位置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            location == null -> {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "暂无最近位置",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = formatDiagnosticCoordinate(location.latitude, location.longitude),
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Metric(
                        label = "精度",
                        value = if (location.hasAccuracy()) {
                            "${formatDecimal(location.accuracy.toDouble())} m"
                        } else {
                            "—"
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Metric(
                        label = "海拔",
                        value = if (location.hasAltitude()) {
                            "${formatDecimal(location.altitude)} m"
                        } else {
                            "—"
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Metric(
                        label = "速度",
                        value = if (location.hasSpeed()) {
                            "${formatDecimal(location.speed.toDouble(), 2)} m/s"
                        } else {
                            "—"
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Metric(
                        label = "方向",
                        value = if (location.hasBearing()) {
                            "${formatDecimal(location.bearing.toDouble())}°"
                        } else {
                            "—"
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                val reportedAt = location.time
                Text(
                    text = if (reportedAt > 0L) {
                        "上报于 ${formatClock(reportedAt)} · ${formatRelativeAge(nowMs - reportedAt)}"
                    } else {
                        "上报时间未知"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val extraKeys = location.extras?.keySet()?.filter { it.isNotBlank() }.orEmpty()
                if (extraKeys.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "附带字段 · ${extraKeys.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Metric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EventsSection(
    events: List<DiagnosticEvent>,
    nowMs: Long,
    paused: Boolean,
    hasPermission: Boolean,
    showAll: Boolean,
    onTogglePause: () -> Unit,
    onClear: () -> Unit,
    onToggleShowAll: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("实时事件", Modifier.weight(1f))
        TextButton(
            onClick = onTogglePause,
            enabled = hasPermission,
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Text(
                text = if (paused) "继续" else "暂停",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
        TextButton(
            onClick = onClear,
            enabled = events.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Text(
                text = "清空",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
    Text(
        text = when {
            !hasPermission -> "需要位置权限 · 最多保留 $MAX_EVENTS 条"
            paused -> "已暂停记录 · 最多保留 $MAX_EVENTS 条"
            else -> "正在监听 · 同源连续上报自动合并 · 最多保留 $MAX_EVENTS 条"
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (events.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                !hasPermission -> "缺少位置权限"
                paused -> "记录已暂停"
                else -> "等待位置事件"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = when {
                !hasPermission -> "授权后会自动开始监听系统位置更新。"
                paused -> "点击“继续”恢复监听。"
                else -> "GPS、NETWORK 与 FUSED 上报的新位置会实时显示在这里。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        val visibleEvents = if (showAll) events else events.take(COLLAPSED_EVENTS)
        Spacer(Modifier.height(4.dp))
        visibleEvents.forEachIndexed { index, event ->
            if (index > 0) Hairline()
            EventRow(event = event, nowMs = nowMs)
        }
        if (events.size > COLLAPSED_EVENTS) {
            Hairline()
            TextButton(
                onClick = onToggleShowAll,
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Text(
                    text = if (showAll) "收起" else "展开全部 ${events.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun EventRow(
    event: DiagnosticEvent,
    nowMs: Long,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = formatClock(event.timeMs),
            modifier = Modifier
                .width(60.dp)
                .padding(top = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            when (event) {
                is DiagnosticEvent.Fix -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = providerLabel(event.provider),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (event.isMock) "模拟位置" else "系统位置",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (event.isMock) {
                                LocalPinShiftColors.current.success
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (event.updates > 1) {
                                "累计 ${event.updates} 次 · ${formatRelativeAge(nowMs - event.timeMs)}"
                            } else {
                                formatRelativeAge(nowMs - event.timeMs)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatDiagnosticCoordinate(event.latitude, event.longitude),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = if (event.accuracyMeters > 0f) {
                            "精度 ${formatDecimal(event.accuracyMeters.toDouble())} m"
                        } else {
                            "精度未知"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is DiagnosticEvent.ProviderState -> {
                    Text(
                        text = "${providerLabel(event.provider)} ${if (event.enabled) "已开启" else "已关闭"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                is DiagnosticEvent.Notice -> {
                    Text(
                        text = event.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (event.isError) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(84.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (monospace) FontFamily.Monospace else null,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun providerLabel(provider: String): String = when (provider) {
    LocationManager.GPS_PROVIDER -> "GPS"
    LocationManager.NETWORK_PROVIDER -> "NETWORK"
    else -> provider.uppercase(Locale.ROOT)
}

@Suppress("DEPRECATION")
private fun Location.isMockFix(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock else isFromMockProvider

private fun formatClock(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault()))
