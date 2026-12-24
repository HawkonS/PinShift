package tech.hawkon.pinshift.overlay

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import tech.hawkon.pinshift.MainActivity
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.core.model.SpeedPreset
import tech.hawkon.pinshift.data.AppStore
import tech.hawkon.pinshift.location.MockLocationRuntime
import tech.hawkon.pinshift.location.MockState
import tech.hawkon.pinshift.ui.theme.PinShiftTheme

private val COLLAPSED_WIDTH = 112.dp
private val EXPANDED_WIDTH = 208.dp

// Neutral surfaces use a light palette so the dial and option chips stay
// readable at the same transparency. The accent colours are taken from the
// current PinShift theme below, so primary/start stays blue.
private val OverlayNeutralColors = lightColorScheme(
    primary = Color(0xFF1F8DD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EBFA),
    onPrimaryContainer = Color(0xFF06314F),
    secondaryContainer = Color(0xFFEDF3EF),
    onSecondaryContainer = Color(0xFF30483C),
    surface = Color(0xFFFCFEFD),
    onSurface = Color(0xFF23352E),
    onSurfaceVariant = Color(0xFF687A72),
    surfaceContainer = Color(0xFFF4F8F6),
    surfaceContainerHigh = Color(0xFFEDF3EF),
    surfaceContainerLow = Color(0xFFF9FCFA),
    outlineVariant = Color(0xFF94A79E),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

/** UI-only state owned by the controller and updated without rebuilding the window. */
class OverlayUiState {
    var expanded by mutableStateOf(false)
    var speedPickerOpen by mutableStateOf(false)
    var countdownSeconds: Int? by mutableStateOf(null)
    internal var countdownJob: Job? = null
}

@Composable
fun OverlayContent(
    controller: FloatingOverlayController,
    runtime: MockLocationRuntime,
    store: AppStore,
) {
    val settings by store.settings.collectAsState()
    val overlayAlpha = (1f - settings.overlayTransparency).coerceIn(0.2f, 1f)
    PinShiftTheme(preference = settings.theme) {
        val appColors = MaterialTheme.colorScheme
        val overlayColors = OverlayNeutralColors.copy(
            primary = appColors.primary,
            onPrimary = appColors.onPrimary,
            primaryContainer = appColors.primaryContainer,
            onPrimaryContainer = appColors.onPrimaryContainer,
            secondaryContainer = appColors.secondaryContainer,
            onSecondaryContainer = appColors.onSecondaryContainer,
        )
        MaterialTheme(colorScheme = overlayColors) {
            val state by runtime.state.collectAsState()
            val startAttempt by runtime.startAttempts.collectAsState()
            val selection by store.selection.collectAsState()
            val uiState = controller.uiState
            val expanded = uiState.expanded

            // A failed start is only visible if the compact controller opens up.
            LaunchedEffect(state.error, state.errorRevision) {
                if (state.error != null && !uiState.expanded) {
                    controller.capturePositionBeforeExpand()
                    uiState.expanded = true
                }
            }
            LaunchedEffect(startAttempt) {
                if (startAttempt > 0) controller.cancelOverlayCountdown()
            }

            OverlayControl(
                controller = controller,
                runtime = runtime,
                settings = settings,
                selection = selection,
                state = state,
                expanded = expanded,
                overlayAlpha = overlayAlpha,
                onExpandedChange = { newExpanded ->
                    if (newExpanded != uiState.expanded) {
                        if (newExpanded) {
                            controller.capturePositionBeforeExpand()
                        } else {
                            controller.restorePositionAfterCollapse()
                        }
                        uiState.expanded = newExpanded
                    }
                },
            )
        }
    }
}

/**
 * Collapsed: a play/stop circle and a plus circle inside a compact,
 * translucent rounded floating pill.
 * Expanded: a start/stop circle and three small round actions in the header,
 * followed only by the joystick and speed presets. The panel stays compact.
 */
@Composable
private fun OverlayControl(
    controller: FloatingOverlayController,
    runtime: MockLocationRuntime,
    settings: AppSettings,
    selection: Place?,
    state: MockState,
    expanded: Boolean,
    overlayAlpha: Float,
    onExpandedChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val running = state.running
    val countdownSeconds = controller.uiState.countdownSeconds
    val canRun = running || selection != null || countdownSeconds != null

    Surface(
        modifier = Modifier.width(if (expanded) EXPANDED_WIDTH else COLLAPSED_WIDTH),
        shape = RoundedCornerShape(24.dp),
        // The window alpha stays 1: the capsule background gets the user's
        // opacity, and its content gets the same opacity as a separate layer
        // on top. Applying one alpha to the whole overlay changes the
        // compositing and causes translucent flashes.
        color = MaterialTheme.colorScheme.surface.copy(alpha = overlayAlpha),
    ) {
        Column(modifier = Modifier.padding(8.dp).alpha(overlayAlpha)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            controller.dragBy(dragAmount.x, dragAmount.y)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RunControlButton(
                    running = running,
                    countdownSeconds = countdownSeconds,
                    enabled = canRun,
                    onClick = {
                        when {
                            controller.uiState.countdownSeconds != null -> controller.cancelOverlayCountdown()
                            running -> runtime.stop()
                            selection != null -> {
                                runtime.clearError()
                                controller.startOverlayCountdown()
                            }
                        }
                        if (runtime.state.value.error != null) {
                            onExpandedChange(true)
                        }
                    },
                )
                if (expanded) {
                    Spacer(Modifier.weight(1f))
                    OverlayActionButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "退出",
                    ) { controller.hide() }
                    OverlayActionButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                    ) { openMainApp(context) }
                    OverlayActionButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "收起",
                    ) { onExpandedChange(false) }
                } else {
                    Spacer(Modifier.weight(1f))
                    ExpandControlButton(onClick = { onExpandedChange(true) })
                }
            }

            if (expanded) {
                if (state.error != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.error.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(
                            onClick = { runtime.clearError() },
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(
                                text = "清除",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                OverlayJoystick(
                    controller = controller,
                    runtime = runtime,
                    settings = settings,
                    state = state,
                )
            }
        }
    }
}

@Composable
private fun RunControlButton(
    running: Boolean,
    countdownSeconds: Int?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
        running -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        running -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (countdownSeconds != null) {
                    Modifier.semantics {
                        contentDescription = "取消开始，剩余 $countdownSeconds 秒"
                        liveRegion = LiveRegionMode.Polite
                    }
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = container,
            contentColor = content,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (countdownSeconds != null) {
                    Text(
                        text = countdownSeconds.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 20.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = content,
                    )
                } else {
                    Icon(
                        imageVector = if (running) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                        contentDescription = if (running) "停止模拟" else "开始模拟",
                        modifier = Modifier.size(if (running) 21.dp else 35.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandControlButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = OverlayNeutralColors.secondaryContainer,
            contentColor = OverlayNeutralColors.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "展开",
                    modifier = Modifier.size(27.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = OverlayNeutralColors.secondaryContainer,
            contentColor = OverlayNeutralColors.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayJoystick(
    controller: FloatingOverlayController,
    runtime: MockLocationRuntime,
    settings: AppSettings,
    state: MockState,
) {
    val activePreset = settings.speedPresets.firstOrNull { it.id == state.activePresetId }
        ?: settings.speedPresets.firstOrNull()
    val locked by runtime.joystickLocked.collectAsState()
    val vector by runtime.joystick.collectAsState()
    val uiState = controller.uiState
    val speedPickerOpen = uiState.speedPickerOpen

    Column(modifier = Modifier.fillMaxWidth()) {
        // The joystick area doubles as the preset picker so opening the list
        // never makes the floating card taller.
        if (speedPickerOpen) {
            SpeedPickerList(
                presets = settings.speedPresets,
                activePresetId = activePreset?.id,
                onPick = { presetId ->
                    runtime.setActivePreset(presetId)
                    uiState.speedPickerOpen = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp),
            )
        } else {
            JoystickPad(
                enabled = state.running,
                locked = locked,
                vector = vector,
                onVectorChange = { east, north -> runtime.setJoystick(east, north) },
                onLock = { runtime.lockJoystick() },
                onRelease = { runtime.releaseJoystick() },
                modifier = Modifier
                    .size(128.dp)
                    .align(Alignment.CenterHorizontally),
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            SpeedSelectorPill(
                name = activePreset?.name ?: "未设置",
                expanded = speedPickerOpen,
                onClick = { uiState.speedPickerOpen = !speedPickerOpen },
            )
        }
    }
}

/**
 * One compact control shows the active preset. It opens a scrollable list in
 * the joystick's 128dp area, keeping the card the same size no matter how
 * many custom presets exist.
 */
@Composable
private fun SpeedSelectorPill(
    name: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val container = if (expanded) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (expanded) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
        border = BorderStroke(
            1.dp,
            if (expanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "速度",
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.72f),
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起速度列表" else "选择速度",
                tint = content,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SpeedPickerList(
    presets: List<SpeedPreset>,
    activePresetId: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activePresetId) {
        val activeIndex = presets.indexOfFirst { it.id == activePresetId }
        if (activeIndex > 0) listState.scrollToItem(activeIndex)
    }
    Surface(
        modifier = modifier.clip(RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(presets, key = { it.id }) { preset ->
                val selected = preset.id == activePresetId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .clickable { onPick(preset.id) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "当前速度",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun openMainApp(context: Context) {
    try {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    } catch (_: Throwable) {
        // Nothing else to do from an overlay.
    }
}
