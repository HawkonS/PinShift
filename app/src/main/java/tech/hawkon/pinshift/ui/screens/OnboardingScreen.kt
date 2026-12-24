package tech.hawkon.pinshift.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.map.MapRegistry
import tech.hawkon.pinshift.system.DeviceDiagnostics
import tech.hawkon.pinshift.ui.components.MapProviderCard
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.util.AppLinks
import tech.hawkon.pinshift.util.openUrl

@Composable
fun OnboardingScreen(
    app: PinShiftApplication,
    onBack: (() -> Unit)? = null,
    onFinished: () -> Unit = {},
) {
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var agreed by rememberSaveable { mutableStateOf(settings.consentAccepted) }
    var showMapSetup by rememberSaveable { mutableStateOf(false) }
    var legalOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = legalOpen || showMapSetup || onBack != null) {
        when {
            legalOpen -> legalOpen = false
            showMapSetup -> showMapSetup = false
            else -> onBack?.invoke()
        }
    }

    if (legalOpen) {
        LegalScreen(onBack = { legalOpen = false })
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (showMapSetup) {
            MapSetupStep(
                initialProviderId = settings.mapProviderId,
                initialAk = settings.baiduAk,
                onBack = { showMapSetup = false },
                onSave = { providerId, akValue ->
                    val updated = app.store.updateSettings {
                        it.copy(
                            mapProviderId = providerId,
                            baiduAk = akValue.trim(),
                        )
                    }
                    if (updated.mapProviderId == MapProviderIds.BAIDU &&
                        updated.baiduAk.isNotBlank() &&
                        updated.consentAccepted
                    ) {
                        BaiduMapRuntime.initializeIfPossible(context.applicationContext, updated)
                    }
                    showMapSetup = false
                },
            )
        } else {
            SetupStep(
                agreed = agreed,
                onAgreedChange = { agreed = it },
                onOpenLegal = { legalOpen = true },
                mapProviderId = settings.mapProviderId,
                baiduAk = settings.baiduAk,
                onOpenMap = { showMapSetup = true },
                onBack = onBack,
                onFinish = {
                    if (!agreed) return@SetupStep
                    val updated = app.store.updateSettings {
                        it.copy(
                            consentAccepted = true,
                            onboardingComplete = true,
                            mapProviderId = if (
                                it.mapProviderId == MapProviderIds.BAIDU &&
                                it.baiduAk.isBlank()
                            ) {
                                MapProviderIds.COORDINATES
                            } else {
                                it.mapProviderId
                            },
                        )
                    }
                    if (updated.mapProviderId == MapProviderIds.BAIDU &&
                        updated.baiduAk.isNotBlank()
                    ) {
                        BaiduMapRuntime.initializeIfPossible(context.applicationContext, updated)
                    }
                    onFinished()
                },
            )
        }
    }
}

@Composable
private fun SetupStep(
    agreed: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    onOpenLegal: () -> Unit,
    mapProviderId: String,
    baiduAk: String,
    onOpenMap: () -> Unit,
    onBack: (() -> Unit)?,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasLocation = remember(refreshTick) { DeviceDiagnostics.hasFineLocation(context) }
    val hasMock = remember(refreshTick) { DeviceDiagnostics.isMockLocationAllowed(context) }
    val hasOverlay = remember(refreshTick) { DeviceDiagnostics.canDrawOverlays(context) }
    val notificationsEnabled = remember(refreshTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    // Location + mock-app authorisation are what a simulation actually needs.
    // Overlay and notifications are optional and can be granted later.
    val requiredReady = hasLocation && hasMock

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshTick++ }

    fun requestLocation() {
        locationLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    fun quickSetup() {
        when {
            !hasLocation -> requestLocation()
            !hasMock -> DeviceDiagnostics.openDeveloperOptions(context)
            else -> onFinish()
        }
    }

    val mapStatus = when {
        mapProviderId == MapProviderIds.COORDINATES -> "坐标模式"
        baiduAk.isNotBlank() -> "已配置"
        else -> "未配置"
    }
    val mapReady = mapStatus != "未配置"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        if (onBack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                    )
                }
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val minContentHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minContentHeight)
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "开始使用移点",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (requiredReady && agreed) {
                        "必要权限已就绪，进入工作台即可开始使用"
                    } else {
                        "完成必要设置并勾选同意协议后即可开始使用"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                )
            }
            Spacer(Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f),
                ),
            ) {
                Column {
                    PermissionRow(
                        title = "位置权限",
                        detail = "用于读取系统位置并写入模拟位置",
                        stateText = if (hasLocation) "已开启" else "未开启",
                        ready = hasLocation,
                        onClick = ::requestLocation,
                    )
                    PermissionDivider()
                    PermissionRow(
                        title = "模拟位置信息应用",
                        detail = "用于向其他应用提供模拟位置",
                        stateText = if (hasMock) "已设置" else "未设置",
                        ready = hasMock,
                        onClick = { DeviceDiagnostics.openDeveloperOptions(context) },
                    )
                    PermissionDivider()
                    PermissionRow(
                        title = "悬浮窗",
                        detail = "用于在其他应用上层显示悬浮摇杆",
                        stateText = if (hasOverlay) "已开启" else "未开启",
                        ready = hasOverlay,
                        onClick = { DeviceDiagnostics.openOverlaySettings(context) },
                    )
                    PermissionDivider()
                    PermissionRow(
                        title = "通知权限",
                        detail = "用于显示运行通知和快捷停止按钮",
                        stateText = if (notificationsEnabled) "已开启" else "未开启",
                        ready = notificationsEnabled,
                        onClick = { DeviceDiagnostics.openNotificationSettings(context) },
                    )
                    PermissionDivider()
                    PermissionRow(
                        title = "地图服务",
                        detail = when {
                            mapProviderId == MapProviderIds.COORDINATES -> "当前使用坐标模式，无需 AK 或网络"
                            baiduAk.isNotBlank() -> "已配置百度地图 AK"
                            else -> "可选，百度地图需自行申请 AK"
                        },
                        stateText = mapStatus,
                        ready = mapReady,
                        onClick = onOpenMap,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            AgreementLine(
                agreed = agreed,
                onToggle = { onAgreedChange(!agreed) },
                onOpenLegal = onOpenLegal,
            )
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { context.findActivity()?.finishAndRemoveTask() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 54.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("退出")
                }
                Button(
                    onClick = { if (requiredReady) onFinish() else quickSetup() },
                    enabled = agreed,
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = 54.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(
                        when {
                            !agreed -> "同意并继续"
                            requiredReady -> "进入工作台"
                            !hasLocation -> "开启定位权限"
                            else -> "设置模拟位置"
                        },
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun AgreementLine(
    agreed: Boolean,
    onToggle: () -> Unit,
    onOpenLegal: () -> Unit,
) {
    val smallStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = 12.sp,
        lineHeight = 18.sp,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clickable(role = Role.Checkbox, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (agreed) Icons.Outlined.CheckCircle
                else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (agreed) "已同意" else "未同意",
                tint = if (agreed) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = "同意",
            modifier = Modifier
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            style = smallStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "《用户协议》",
            modifier = Modifier
                .clickable(onClick = onOpenLegal)
                .padding(vertical = 6.dp),
            style = smallStyle,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun PermissionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    stateText: String,
    ready: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stateText,
                style = MaterialTheme.typography.labelMedium,
                color = if (ready) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary,
            )
            Icon(
                imageVector = if (ready) Icons.Outlined.Check else Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (ready) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun MapSetupStep(
    initialProviderId: String,
    initialAk: String,
    onBack: () -> Unit,
    onSave: (providerId: String, ak: String) -> Unit,
) {
    val context = LocalContext.current
    var providerId by rememberSaveable { mutableStateOf(initialProviderId) }
    var ak by rememberSaveable { mutableStateOf(initialAk) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        PinShiftTopBar(title = "地图服务", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "选择地图来源",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            MapRegistry.all.forEach { plugin ->
                MapProviderCard(
                    plugin = plugin,
                    selected = providerId == plugin.id,
                    onClick = { providerId = plugin.id },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (providerId == MapProviderIds.BAIDU) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "百度地图 AK（访问密钥）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = ak,
                    onValueChange = { ak = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("百度地图 AK（可稍后填写）") },
                    placeholder = { Text("粘贴百度开放平台生成的 AK") },
                    supportingText = {
                        Text("可稍后在地图设置中填写；AK 只保存在本机。")
                    },
                )
                TextButton(onClick = { openUrl(context, AppLinks.BAIDU_MAP_ANDROID_GUIDE) }) {
                    Text("如何申请 AK？打开开发指南", fontWeight = FontWeight.Medium)
                }
            } else {
                Text(
                    text = "坐标模式无需 AK 或网络，之后可在地图设置中切换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("稍后设置")
            }
            Button(
                onClick = { onSave(providerId, ak) },
                modifier = Modifier
                    .weight(1.5f)
                    .heightIn(min = 54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("保存")
            }
        }
    }
}
