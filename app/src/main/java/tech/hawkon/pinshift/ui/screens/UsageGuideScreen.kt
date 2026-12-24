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
import tech.hawkon.pinshift.BuildConfig
import tech.hawkon.pinshift.ui.components.PinShiftTopBar

private data class GuideSection(val heading: String, val body: String)

@Composable
fun UsageGuideScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        PinShiftTopBar(title = "使用说明", onBack = onBack)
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
                        guideSections.forEachIndexed { index, section ->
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
                            text = "版本 ${BuildConfig.VERSION_NAME} · AGPL-3.0-only",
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

private val guideSections = listOf(
    GuideSection(
        "权限与准备",
        "首次启动请阅读并同意《用户协议》。模拟位置需要精确位置权限，并在系统“开发者选项 → 选择模拟位置信息应用”中选择“移点”；悬浮窗权限用于显示控制面板，Android 13 及以上需要通知权限。权限可随时在系统设置中调整。",
    ),
    GuideSection(
        "选择位置",
        "地图页顶部可在“百度地图”和“坐标模式”之间切换。百度地图模式需要先填写自己的 AK，地图设置里会显示申请 AK 所需的包名与签名 SHA1；保存后可搜索地点、点击地图选点；点右下角准星会定位到设备真实位置（准星不会自动选点），模拟运行时则回到模拟点。坐标模式不加载在线地图，可通过“输入坐标”输入 BD09 或 WGS-84 坐标，也可以从历史记录选择位置。",
    ),
    GuideSection(
        "开始与停止",
        "选好位置后，点底栏的蓝色播放键开始模拟，按钮会变成停止键；主页面、悬浮窗或通知栏都可以停止。从主页面开始时会尝试自动打开悬浮窗（需要悬浮窗权限）。底栏的浮窗图标可以随时显示或隐藏控制面板，与是否正在模拟无关。锁屏或关闭屏幕时会停止模拟。",
    ),
    GuideSection(
        "浮窗控制",
        "收起时显示开始/停止圆钮和加号，点加号展开。展开后顶部是开始/停止大圆钮，以及退出、返回、收起三个小圆钮：退出隐藏浮窗（不停止模拟），返回把移点切回前台，收起回到收起态。拖动浮窗顶部空白处可以移动位置，收起后会回到展开前的位置。在浮窗里点开始会先显示 3、2、1 倒计时，倒计时中再点一次可取消；点退出或隐藏浮窗也会取消倒计时。",
    ),
    GuideSection(
        "摇杆与速度",
        "模拟运行后，转盘可用。拖动摇杆选方向，保持约 0.3 秒即可锁定；锁定后松手、收起或隐藏浮窗仍会按该方向移动。再次触摸或拖动会解除锁定：没有重新锁定就松手会回中并停止移动，重新停住约 0.3 秒则按新方向锁定；双击转盘可直接回中。点速度胶囊，转盘区域会原地切换成可滚动的速度列表，选一项回到转盘；内置步行、跑步、骑行，也可在“设置 → 摇杆速度”新增、编辑和删除档位。",
    ),
    GuideSection(
        "历史记录",
        "地图页底部进入“历史”，可在位置历史和搜索历史之间切换。点位置记录会回到地图并选中该位置；点搜索词会回到地图搜索。列表分批加载，继续上滑会加载更多；搜索框下方固定显示总数与清空入口，清空不用滑到底。星标可收藏记录，收藏会永久保留，不受清空、保留天数或数量上限影响；单条记录可删除，保留天数在历史页右下角调整。",
    ),
    GuideSection(
        "隐私与更新",
        "位置、搜索记录、AK 与各项设置只保存在本机，卸载应用会删除；位置和搜索历史会在设置的有效期后自动清理。设置页还可以调整海拔、位置偏移、外观和摇杆速度；“设置 → 诊断”可查看权限与位置事件，“设置 → 版本信息”用于主动检查并下载更新。",
    ),
)
