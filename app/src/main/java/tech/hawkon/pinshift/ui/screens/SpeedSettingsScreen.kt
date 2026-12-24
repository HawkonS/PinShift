package tech.hawkon.pinshift.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.model.SpeedPreset
import tech.hawkon.pinshift.core.policy.SettingsPolicy
import tech.hawkon.pinshift.ui.components.MessageDialog
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import java.math.BigDecimal
import java.util.UUID

@Composable
fun SpeedSettingsScreen(
    app: PinShiftApplication,
    onBack: () -> Unit,
) {
    val settings by app.store.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SpeedPreset?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SpeedPreset?>(null) }
    val canAdd = settings.speedPresets.size < SettingsPolicy.MAX_SPEED_PRESETS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PinShiftTopBar(title = "摇杆速度", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                text = "拖动摇杆时使用的移动速度。点按档位可修改，内置档位不可删除。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            settings.speedPresets.forEachIndexed { index, preset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editing = preset }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = preset.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatSpeedValue(preset.speedMps)} 米/秒",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (preset.builtIn) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "系统内置",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        IconButton(
                            onClick = { pendingDelete = preset },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "删除${preset.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (index != settings.speedPresets.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = canAdd) { adding = true }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = if (canAdd) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = if (canAdd) "新增速度档位" else "已达 ${SettingsPolicy.MAX_SPEED_PRESETS} 个档位上限",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (canAdd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    editing?.let { preset ->
        SpeedPresetDialog(
            preset = preset,
            onDismiss = { editing = null },
            onSave = { name, speed ->
                app.store.updateSettings { current ->
                    current.copy(
                        speedPresets = current.speedPresets.map {
                            if (it.id == preset.id) it.copy(name = name, speedMps = speed) else it
                        },
                    )
                }
                editing = null
            },
        )
    }

    if (adding) {
        SpeedPresetDialog(
            preset = null,
            onDismiss = { adding = false },
            onSave = { name, speed ->
                app.store.updateSettings { current ->
                    if (current.speedPresets.size >= SettingsPolicy.MAX_SPEED_PRESETS) {
                        current
                    } else {
                        current.copy(
                            speedPresets = current.speedPresets + SpeedPreset(
                                id = "custom-${UUID.randomUUID()}",
                                name = name,
                                speedMps = speed,
                                builtIn = false,
                            ),
                        )
                    }
                }
                adding = false
            },
        )
    }

    pendingDelete?.let { preset ->
        MessageDialog(
            title = "删除“${preset.name}”？",
            message = "删除后，悬浮窗中将不再显示这个速度档位。",
            confirmLabel = "删除",
            onConfirm = {
                app.store.updateSettings { current ->
                    current.copy(
                        speedPresets = current.speedPresets.filterNot { it.id == preset.id },
                    )
                }
                pendingDelete = null
            },
            dismissLabel = "取消",
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun SpeedPresetDialog(
    preset: SpeedPreset?,
    onDismiss: () -> Unit,
    onSave: (name: String, speed: Double) -> Unit,
) {
    var name by remember { mutableStateOf(preset?.name.orEmpty()) }
    var speedText by remember {
        mutableStateOf(preset?.speedMps?.let(::formatSpeedValue).orEmpty())
    }
    var attempted by remember { mutableStateOf(false) }
    val cleanName = name.trim()
    val speed = parseSpeed(speedText)
    val valid = cleanName.isNotEmpty() && speed != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (preset == null) "新增速度档位" else "编辑速度档位") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("名称") },
                    placeholder = { Text("例如：慢走") },
                    isError = attempted && cleanName.isEmpty(),
                )
                OutlinedTextField(
                    value = speedText,
                    onValueChange = { speedText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("速度（米/秒）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = attempted && speed == null,
                )
                if (preset?.builtIn == true) {
                    Text(
                        text = "系统内置档位不可删除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (attempted && !valid) {
                    Text(
                        text = "请输入名称和 0.1 至 100 之间的速度。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                attempted = true
                if (valid) onSave(cleanName, speed!!)
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun parseSpeed(text: String): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..100.0 }

private fun formatSpeedValue(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
