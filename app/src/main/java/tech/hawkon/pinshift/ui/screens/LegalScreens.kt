package tech.hawkon.pinshift.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.hawkon.pinshift.ui.components.PinShiftTopBar

private data class LegalSection(val heading: String, val body: String)

@Composable
fun LegalScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        PinShiftTopBar(title = "用户协议", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                SelectionContainer {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                        userAgreementSections.forEachIndexed { index, section ->
                            if (index > 0) {
                                Spacer(Modifier.height(18.dp))
                            }
                            Text(
                                text = section.heading,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = section.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = "更新日期：2026 年 12 月 23 日",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

private val userAgreementSections = listOf(
    LegalSection(
        "适用范围",
        "移点是一款在 Android 设备本地运行的模拟位置与定位诊断工具，面向开发、测试、学习和获得授权的使用场景。请在您拥有或已获授权的设备、账号和测试环境中使用；模拟位置能否被其他应用接受取决于系统和第三方应用。",
    ),
    LegalSection(
        "使用规范",
        "请勿将本软件用于欺骗、作弊、侵犯他人隐私、规避安全机制或其他违法违规用途。不得在未经授权的设备、账号或环境中使用；未成年人应在监护人同意和指导下使用。用户应自行确认使用行为符合所在地法律法规、平台规则及第三方条款。",
    ),
    LegalSection(
        "权限与隐私",
        "实现功能需要定位权限、模拟位置授权、悬浮窗权限、通知权限和网络；安装未知应用权限仅在应用内更新时由系统询问。位置、搜索记录和设置仅保存在应用私有存储，不设账号或自建服务器，不含广告或统计 SDK，系统备份已关闭；历史按有效期自动清理，也可手动删除或清空（收藏除外），卸载会删除本地数据。",
    ),
    LegalSection(
        "第三方服务",
        "启用百度地图并填写自己的 AK 后，百度地图 Android SDK 会为地图展示、地点搜索和逆地理编码处理设备信息、网络状态及位置相关请求，适用百度地图开放平台的隐私政策与服务条款；坐标模式不加载在线地图。主动检查或下载更新时会访问 GitHub，适用 GitHub 的服务条款。除上述请求外，移点不会向第三方出售或共享您的数据。",
    ),
    LegalSection(
        "开源许可",
        "移点依据 GNU Affero General Public License v3.0 only（AGPL-3.0-only）发布。您可以获取、使用、修改和分发源代码；分发修改版本时须遵守该许可证的相应义务。第三方组件仍受各自许可证约束，详见仓库中的第三方说明。",
    ),
    LegalSection(
        "责任说明",
        "本软件按现状提供，不承诺适用于任何特定用途、始终可用、准确或兼容所有设备，也不提供绕过系统或第三方应用限制的能力。在法律允许范围内，作者与贡献者不对因使用或无法使用本软件造成的直接或间接损失承担责任。",
    ),
    LegalSection(
        "协议同意与更新",
        "在首次启动时点选同意并继续使用，即表示您已阅读并同意本协议；如不同意，请停止使用并卸载本软件。本协议可能随功能或法律要求更新，更新后的文本将在应用内展示；如有疑问，可通过代码仓库的 Issue 页面联系。",
    ),
)
