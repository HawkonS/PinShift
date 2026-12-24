package tech.hawkon.pinshift.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.map.BaiduMapPlugin
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.map.MapAvailability
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.ui.components.BottomActionBar
import tech.hawkon.pinshift.ui.components.InfoBanner
import tech.hawkon.pinshift.ui.components.InfoValueRow
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.ui.components.SectionCard
import tech.hawkon.pinshift.util.AppLinks
import tech.hawkon.pinshift.util.openUrl
import tech.hawkon.pinshift.util.restartApp

/**
 * Baidu Maps credential settings. Choosing between Baidu Maps and coordinate
 * mode lives in the segmented switch on the map page itself.
 */
@Composable
fun MapSettingsScreen(
    app: PinShiftApplication,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val availability = BaiduMapPlugin.availability(settings)
    val sha1 = remember(context) { DeviceDiagnostics.signingSha1(context) ?: "获取失败" }
    var akDialogVisible by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val hasAk = settings.baiduAk.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PinShiftTopBar(title = "地图设置", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (BaiduMapRuntime.hasKeyMismatch(settings)) {
                InfoBanner(
                    text = "AK 已保存，但当前进程仍在使用旧 AK。重启应用后新 AK 生效。",
                    actionLabel = "立即重启",
                    onAction = { restartApp(context) },
                )
            }

            Text(
                text = "百度地图 AK",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            if (hasAk) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当前 AK：${maskAk(settings.baiduAk)}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            app.store.updateSettings { it.copy(baiduAk = "") }
                        },
                    ) {
                        Text("清除 AK")
                    }
                }
            } else {
                Text(
                    text = "尚未填写 AK。填写后即可加载百度地图和搜索地点。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (availability is MapAvailability.Unavailable && !availability.unconfigured) {
                Text(
                    text = availability.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            SectionCard(title = "申请 AK 所需信息") {
                InfoValueRow(label = "应用包名", value = context.packageName)
                Spacer(Modifier.height(8.dp))
                InfoValueRow(label = "签名 SHA1", value = sha1)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            copyCredentialInfo(context, sha1)
                            copied = true
                        },
                    ) {
                        Text(if (copied) "已复制" else "复制全部信息", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { openUrl(context, AppLinks.BAIDU_MAP_ANDROID_GUIDE) },
                    ) {
                        Text("开发指南", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "填写说明",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "• 在百度地图开放平台申请 AK，并绑定上方的应用包名和签名 SHA1。\n" +
                        "• AK 只保存在本机；本项目不提供公共 AK，也不代管地图请求。\n" +
                        "• 使用百度地图服务时，请遵守百度地图开放平台的服务条款与隐私政策。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BottomActionBar(
            label = if (hasAk) "修改百度地图 AK" else "填写百度地图 AK",
            icon = Icons.Outlined.Key,
            onClick = { akDialogVisible = true },
        )
    }

    if (akDialogVisible) {
        var input by remember { mutableStateOf(settings.baiduAk) }
        AlertDialog(
            onDismissRequest = { akDialogVisible = false },
            title = {
                Text(
                    text = if (hasAk) "修改百度地图 AK" else "填写百度地图 AK",
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("百度地图 AK") },
                        placeholder = { Text("粘贴百度地图开放平台生成的 AK") },
                        supportingText = {
                            Text("AK 绑定包名与签名 SHA1，仅保存在本机。")
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val updated = app.store.updateSettings { it.copy(baiduAk = input.trim()) }
                    BaiduMapRuntime.initializeIfPossible(context.applicationContext, updated)
                    akDialogVisible = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { akDialogVisible = false }) { Text("取消") }
            },
        )
    }
}

private fun copyCredentialInfo(context: Context, sha1: String) {
    val text = "应用包名：${context.packageName}\n签名 SHA1：$sha1"
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("PinShift 申请信息", text))
}

private fun maskAk(ak: String): String =
    if (ak.length <= 8) "••••••••" else "${ak.take(4)}••••${ak.takeLast(4)}"
