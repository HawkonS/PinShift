package tech.hawkon.pinshift.updates

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.BuildConfig
import tech.hawkon.pinshift.util.AppLinks
import tech.hawkon.pinshift.util.openUrl

@Composable
fun UpdateHost(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.visible) return
    UpdateDialog(
        state = state,
        onDismiss = viewModel::dismiss,
        onCheck = viewModel::check,
        onDownload = viewModel::download,
        onCancelDownload = viewModel::cancelDownload,
        onInstall = viewModel::install,
    )
}

@Composable
private fun UpdateDialog(
    state: UpdateState,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    val context = LocalContext.current
    val release = state.release
    val canDownload = release?.apk != null
    val progress = if (state.total > 0) {
        (state.downloaded.toFloat() / state.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检查更新") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                release?.let {
                    Text(
                        text = "版本 ${it.version}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    it.apk?.let { apk ->
                        Text(
                            text = Formatter.formatShortFileSize(context, apk.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when (state.phase) {
                    UpdatePhase.IDLE, UpdatePhase.CHECKING -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("正在检查更新…")
                    }
                    UpdatePhase.CURRENT -> {
                        Text(
                            if (state.noRelease) {
                                "暂未找到正式发布版本。当前版本 ${BuildConfig.VERSION_NAME}。"
                            } else {
                                "当前已是最新版本 ${BuildConfig.VERSION_NAME}。"
                            },
                        )
                    }
                    UpdatePhase.AVAILABLE -> {
                        Text(release?.notes?.ifBlank { "暂无更新说明。" } ?: "暂无更新说明。")
                        if (!canDownload) {
                            Text(
                                text = "该版本未提供可下载的 APK，可前往 GitHub Releases 查看。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    UpdatePhase.DOWNLOADING -> {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            if (state.total > 0) {
                                "正在下载 ${Formatter.formatShortFileSize(context, state.downloaded)} / " +
                                    Formatter.formatShortFileSize(context, state.total)
                            } else {
                                "正在下载 ${Formatter.formatShortFileSize(context, state.downloaded)}"
                            },
                        )
                    }
                    UpdatePhase.VERIFYING -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("正在校验安装包…")
                    }
                    UpdatePhase.READY -> Text("下载完成并已校验通过，可以安装。")
                    UpdatePhase.ERROR -> Unit
                }
                state.error?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall.takeIf { state.phase == UpdatePhase.ERROR }
                            ?: MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                UpdatePhase.AVAILABLE -> if (canDownload) {
                    Button(onClick = onDownload) { Text("下载并安装") }
                } else {
                    TextButton(onClick = { openUrl(context, release?.pageUrl ?: AppLinks.RELEASES) }) {
                        Text("打开发布页")
                    }
                }
                UpdatePhase.DOWNLOADING -> TextButton(onClick = onCancelDownload) { Text("取消下载") }
                UpdatePhase.READY -> Button(onClick = onInstall) { Text("安装") }
                UpdatePhase.ERROR -> TextButton(
                    onClick = { if (canDownload) onDownload() else onCheck() },
                ) {
                    Text(if (canDownload) "重试下载" else "重试")
                }
                UpdatePhase.CURRENT, UpdatePhase.IDLE -> TextButton(onClick = onDismiss) { Text("关闭") }
                UpdatePhase.CHECKING, UpdatePhase.VERIFYING -> Unit
            }
        },
        dismissButton = {
            if (state.phase != UpdatePhase.CURRENT) {
                Row {
                    TextButton(onClick = {
                        openUrl(context, release?.pageUrl ?: AppLinks.RELEASES)
                    }) { Text("打开发布页") }
                    TextButton(onClick = onDismiss) { Text("稍后") }
                }
            }
        },
    )
}
