package tech.hawkon.pinshift.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import tech.hawkon.pinshift.BuildConfig
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.ThemePreference
import tech.hawkon.pinshift.core.policy.SettingsPolicy
import tech.hawkon.pinshift.map.BaiduAuthState
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.map.MapAvailability
import tech.hawkon.pinshift.map.MapPlugin
import tech.hawkon.pinshift.map.MapRegistry
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.ui.components.MessageDialog
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.updates.UpdateHost
import tech.hawkon.pinshift.updates.UpdateViewModel
import java.math.BigDecimal
import kotlin.math.roundToInt

private enum class SettingsDialog {
    ALTITUDE,
    OFFSET,
    DISPLAY,
}

@Composable
fun SettingsScreen(
    app: PinShiftApplication,
    onOpenAbout: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSpeedSettings: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val updateViewModel: UpdateViewModel = viewModel()
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsEnabled = remember(resumeTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    var activeDialog by remember { mutableStateOf<SettingsDialog?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PinShiftTopBar(title = "设置")

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SettingsGroup(title = "模拟") {
                SettingsEntry(
                    title = "摇杆速度",
                    value = "${settings.speedPresets.size} 档",
                    icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
                    onClick = onOpenSpeedSettings,
                )
                SettingsEntry(
                    title = "海拔设置",
                    value = "${formatSettingNumber(settings.altitudeMeters)} 米",
                    icon = Icons.Outlined.Terrain,
                    onClick = { activeDialog = SettingsDialog.ALTITUDE },
                )
                SettingsEntry(
                    title = "位置偏移",
                    value = if (settings.randomOffsetEnabled) "已开启" else "关闭",
                    icon = Icons.Outlined.Shuffle,
                    onClick = { activeDialog = SettingsDialog.OFFSET },
                )
            }

            SettingsGroup(title = "通用") {
                SettingsEntry(
                    title = "诊断",
                    value = "查看",
                    icon = Icons.Outlined.MonitorHeart,
                    onClick = onOpenDiagnostics,
                )
                SettingsEntry(
                    title = "外观",
                    value = themeLabel(settings.theme),
                    icon = Icons.Outlined.Palette,
                    onClick = { activeDialog = SettingsDialog.DISPLAY },
                )
                SettingsEntry(
                    title = "通知设置",
                    value = if (notificationsEnabled) "已开启" else "未开启",
                    icon = Icons.Outlined.Notifications,
                    onClick = { DeviceDiagnostics.openNotificationSettings(context) },
                )
            }

            SettingsGroup(title = "关于") {
                SettingsEntry(
                    title = "版本信息",
                    value = BuildConfig.VERSION_NAME,
                    icon = Icons.Outlined.Refresh,
                    onClick = { updateViewModel.open() },
                )
                SettingsEntry(
                    title = "关于移点",
                    value = "",
                    icon = Icons.Outlined.Info,
                    onClick = onOpenAbout,
                )
            }

            Spacer(Modifier.height(8.dp))
        }

        Text(
            text = "仅供学习、研究与测试 · 请遵守法律法规及平台规则",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }

    UpdateHost(viewModel = updateViewModel)

    when (activeDialog) {
        SettingsDialog.ALTITUDE -> EditAltitudeDialog(
            settings = settings,
            onDismiss = { activeDialog = null },
            onSave = { altitude ->
                app.store.updateSettings { it.copy(altitudeMeters = altitude) }
                activeDialog = null
            },
        )
        SettingsDialog.OFFSET -> EditOffsetDialog(
            settings = settings,
            onDismiss = { activeDialog = null },
            onSave = { enabled, latitude, longitude ->
                app.store.updateSettings {
                    it.copy(
                        randomOffsetEnabled = enabled,
                        latitudeOffsetMeters = latitude,
                        longitudeOffsetMeters = longitude,
                    )
                }
                activeDialog = null
            },
        )
        SettingsDialog.DISPLAY -> DisplayDialog(
            settings = settings,
            onThemeChange = { preference ->
                app.store.updateSettings { it.copy(theme = preference) }
            },
            onTransparencyChange = { transparency ->
                app.store.updateSettings { it.copy(overlayTransparency = transparency) }
            },
            onDismiss = { activeDialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun SettingsEntry(
    title: String,
    value: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EditAltitudeDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (altitude: Double) -> Unit,
) {
    var altitudeText by remember { mutableStateOf(formatSettingNumber(settings.altitudeMeters)) }
    var attempted by remember { mutableStateOf(false) }
    val altitude = parseNumberInRange(altitudeText, -1000.0, 10000.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("海拔") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericSettingField(
                    label = "海拔高度（米）",
                    text = altitudeText,
                    onTextChange = { altitudeText = it },
                    isError = attempted && altitude == null,
                )
                if (attempted && altitude == null) {
                    Text(
                        text = "请输入 -1000 到 10000 之间的数字。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                attempted = true
                if (altitude != null) onSave(altitude)
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun EditOffsetDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (enabled: Boolean, latitude: Double, longitude: Double) -> Unit,
) {
    var enabled by remember { mutableStateOf(settings.randomOffsetEnabled) }
    var latitudeText by remember { mutableStateOf(formatSettingNumber(settings.latitudeOffsetMeters)) }
    var longitudeText by remember { mutableStateOf(formatSettingNumber(settings.longitudeOffsetMeters)) }
    var attempted by remember { mutableStateOf(false) }

    val latitude = parseNumberInRange(latitudeText, 0.0, 1000.0)
    val longitude = parseNumberInRange(longitudeText, 0.0, 1000.0)
    val valid = latitude != null && longitude != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("位置偏移") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "随机偏移",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Medium,
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Text(
                    text = "仅在从位置历史选择地点时生效：坐标会在指定范围内随机偏移，不会改动已保存的历史位置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NumericSettingField(
                    label = "纬度最大偏移（米）",
                    text = latitudeText,
                    onTextChange = { latitudeText = it },
                    isError = attempted && latitude == null,
                    enabled = enabled,
                )
                NumericSettingField(
                    label = "经度最大偏移（米）",
                    text = longitudeText,
                    onTextChange = { longitudeText = it },
                    isError = attempted && longitude == null,
                    enabled = enabled,
                )
                if (attempted && !valid) {
                    Text(
                        text = "请输入 0 到 1000 之间的数字。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                attempted = true
                if (latitude != null && longitude != null) {
                    onSave(enabled, latitude, longitude)
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun DisplayDialog(
    settings: AppSettings,
    onThemeChange: (ThemePreference) -> Unit,
    onTransparencyChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("外观") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column {
                    Text(
                        text = "主题",
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    listOf(ThemePreference.SYSTEM, ThemePreference.LIGHT, ThemePreference.DARK).forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.RadioButton) { onThemeChange(option) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                selected = settings.theme == option,
                                onClick = null,
                            )
                            Text(themeLabel(option))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "浮窗透明度",
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${(settings.overlayTransparency * 100).roundToInt()}%",
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = settings.overlayTransparency,
                        onValueChange = onTransparencyChange,
                        valueRange = 0f..SettingsPolicy.MAX_OVERLAY_TRANSPARENCY,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "浮窗透明度" },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(text = "不透明", style = MaterialTheme.typography.bodySmall)
                        Text(text = "更透明", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
private fun NumericSettingField(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    isError: Boolean,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = isError,
    )
}

private fun parseNumberInRange(text: String, min: Double, max: Double): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in min..max }

private fun themeLabel(preference: ThemePreference): String = when (preference) {
    ThemePreference.SYSTEM -> "跟随系统"
    ThemePreference.LIGHT -> "浅色"
    ThemePreference.DARK -> "深色"
}

private fun formatSettingNumber(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
