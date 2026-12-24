package tech.hawkon.pinshift.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.system.DeviceDiagnostics

/**
 * Shared fixed page header. It has no subtitle: the page name is on the left.
 * The simulation status pill is opt-in because it only belongs on the map
 * page, where starting/stopping happens.
 */
@Composable
fun PinShiftTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    showStatus: Boolean = false,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? PinShiftApplication
    val runtimeState = if (app != null) {
        app.runtime.state.collectAsStateWithLifecycle().value
    } else {
        null
    }
    val running = runtimeState?.running == true
    val ready = rememberRuntimeReady()
    var permissionDialogVisible by remember { mutableStateOf(false) }

    val statusText: String
    val statusContainer = when {
        running -> MaterialTheme.colorScheme.primaryContainer
        ready -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val statusContent = when {
        running -> MaterialTheme.colorScheme.onPrimaryContainer
        ready -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    statusText = when {
        running -> "运行中"
        ready -> "准备就绪"
        else -> "启用权限"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showStatus) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusContainer)
                        .then(
                            if (!running && !ready) {
                                Modifier.clickable { permissionDialogVisible = true }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusContent,
                    )
                }
            }
        }
    }

    if (permissionDialogVisible) {
        AlertDialog(
            onDismissRequest = { permissionDialogVisible = false },
            title = { Text("启用模拟位置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("位置模拟还需要以下准备：")
                    Text("1. 授予精确位置权限。")
                    Text("2. 在开发者选项中将「移点」设为模拟位置信息应用。")
                    Text("悬浮窗权限仅在需要显示悬浮摇杆时使用。")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    permissionDialogVisible = false
                    DeviceDiagnostics.openDeveloperOptions(context)
                }) { Text("开发者选项") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { permissionDialogVisible = false }) { Text("关闭") }
                    TextButton(onClick = {
                        permissionDialogVisible = false
                        DeviceDiagnostics.openAppSettings(context)
                    }) { Text("应用权限") }
                }
            },
        )
    }
}

@Composable
fun rememberRuntimeReady(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return remember(resumeTick) {
        DeviceDiagnostics.hasFineLocation(context) &&
            DeviceDiagnostics.isMockLocationAllowed(context)
    }
}
