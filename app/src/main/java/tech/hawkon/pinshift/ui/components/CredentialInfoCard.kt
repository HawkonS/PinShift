package tech.hawkon.pinshift.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.util.AppLinks
import tech.hawkon.pinshift.util.openUrl

/**
 * Shows the values a developer needs when registering an Android SDK key with
 * Baidu Maps. Values are read from the installed package; no network is used.
 */
@Composable
fun CredentialInfoCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sha1 = remember(context) { DeviceDiagnostics.signingSha1(context) ?: "获取失败" }
    var copied by remember { mutableStateOf(false) }

    SectionCard(
        modifier = modifier,
        title = "开放平台申请信息",
        subtitle = "在百度地图开放平台创建 Android SDK 应用时填写以下信息。",
    ) {
        InfoValueRow(label = "PackageName", value = context.packageName)
        Spacer(Modifier.height(8.dp))
        InfoValueRow(label = "当前签名 SHA1", value = sha1)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "请为该应用开启地图展示、地点检索等所需服务。调试版与发布版签名不同，需要分别登记对应的 SHA1；凭证只保存在本机。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    val text = "PackageName：${context.packageName}\nSHA1：$sha1"
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("PinShift 申请信息", text))
                    copied = true
                },
            ) {
                Text(if (copied) "已复制" else "复制全部信息", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { openUrl(context, AppLinks.BAIDU_MAP_ANDROID_GUIDE) }) {
                Text("百度地图 Android 指南", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun InfoValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
