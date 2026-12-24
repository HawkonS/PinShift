package tech.hawkon.pinshift.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tech.hawkon.pinshift.core.geo.CoordinateConverter
import tech.hawkon.pinshift.core.geo.CoordinateParser
import tech.hawkon.pinshift.core.model.CoordinateSystem
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.ui.components.ChoicePill
import tech.hawkon.pinshift.ui.components.PrimaryButton
import tech.hawkon.pinshift.ui.components.SecondaryButton
import java.util.Locale

/**
 * Coordinate entry dialog. Values default to the current selection shown in
 * BD-09 (Baidu's display system) and can be switched to GPS/WGS-84; the
 * callback always receives WGS-84, which is what Android's location API uses.
 */
@Composable
fun CoordinateInputDialog(
    current: Place?,
    onDismiss: () -> Unit,
    onConfirm: (GeoPoint) -> Unit,
) {
    var system by remember { mutableStateOf(CoordinateSystem.BD09) }
    var latitudeText by remember {
        mutableStateOf(
            current?.let {
                formatNumber(CoordinateConverter.convertFromWgs84(it.point, CoordinateSystem.BD09).latitude)
            }.orEmpty(),
        )
    }
    var longitudeText by remember {
        mutableStateOf(
            current?.let {
                formatNumber(CoordinateConverter.convertFromWgs84(it.point, CoordinateSystem.BD09).longitude)
            }.orEmpty(),
        )
    }
    var attempted by remember { mutableStateOf(false) }

    val latitude = CoordinateParser.parseLatitude(latitudeText)
    val longitude = CoordinateParser.parseLongitude(longitudeText)
    val error = when {
        latitude == null -> "纬度需为 -90 到 90 之间的数字"
        longitude == null -> "经度需为 -180 到 180 之间的数字"
        else -> null
    }

    fun switchSystem(target: CoordinateSystem) {
        if (target == system) return
        val lat = latitude
        val lon = longitude
        if (lat != null && lon != null) {
            val point = CoordinateConverter.convertToWgs84(GeoPoint(lat, lon), system)
            val converted = CoordinateConverter.convertFromWgs84(point, target)
            latitudeText = formatNumber(converted.latitude)
            longitudeText = formatNumber(converted.longitude)
        }
        system = target
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .imePadding(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Text(
                    text = "输入坐标",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "选择坐标格式并输入经纬度。移点会将其转换为 WGS-84 后用于模拟位置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePill(
                        text = "BD-09 百度地图",
                        selected = system == CoordinateSystem.BD09,
                        onClick = { switchSystem(CoordinateSystem.BD09) },
                    )
                    ChoicePill(
                        text = "GPS · WGS-84",
                        selected = system == CoordinateSystem.WGS84,
                        onClick = { switchSystem(CoordinateSystem.WGS84) },
                    )
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = latitudeText,
                    onValueChange = { latitudeText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("纬度") },
                    placeholder = { Text("例如 39.9042") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = attempted && latitude == null,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = longitudeText,
                    onValueChange = { longitudeText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("经度") },
                    placeholder = { Text("例如 116.4074") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = attempted && longitude == null,
                )
                if (attempted && error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (system == CoordinateSystem.BD09) {
                        "当前使用百度 BD-09 坐标，可直接从百度地图复制。"
                    } else {
                        "当前使用 GPS/WGS-84 坐标，适合从定位工具或系统读取。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "使用该位置",
                        onClick = {
                            attempted = true
                            val lat = latitude
                            val lon = longitude
                            if (lat != null && lon != null) {
                                onConfirm(
                                    CoordinateConverter.convertToWgs84(
                                        GeoPoint(lat, lon),
                                        system,
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            }
        }
    }
}

private fun formatNumber(value: Double): String =
    String.format(Locale.US, "%.6f", value)
