package tech.hawkon.pinshift.overlay

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import tech.hawkon.pinshift.location.JoystickVector

private const val LOCK_HOLD_MILLIS = 300L

/**
 * A small self-drawn virtual stick. The pad reports axes in -1..1 where
 * positive north means "up on screen"; it does not know about speed or mode.
 *
 * Drag to a direction and hold the finger still for about 0.3 s: the knob's
 * ring fills, the direction locks and survives lifting the finger (and
 * collapsing the panel). Tiny finger jitter does not restart the hold timer.
 * Touching the pad again always clears the old lock and starts a fresh drag:
 * release before the 0.3 s hold recenters it, or rest again to re-lock.
 * Double-tapping the pad is a shortcut to clear the lock and recenter.
 */
@Composable
fun JoystickPad(
    enabled: Boolean,
    locked: Boolean,
    vector: JoystickVector,
    onVectorChange: (east: Float, north: Float) -> Unit,
    onLock: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palettePrimary = MaterialTheme.colorScheme.primary
    val paletteContainer = MaterialTheme.colorScheme.surfaceContainerHigh
    val paletteOutline = MaterialTheme.colorScheme.outlineVariant
    val paletteOnPrimary = MaterialTheme.colorScheme.onPrimary
    var knob by remember { mutableStateOf(Offset.Zero) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var lastTapUpMillis by remember { mutableLongStateOf(0L) }
    var lastTapPosition by remember { mutableStateOf(Offset.Zero) }
    val lockedState = rememberUpdatedState(locked)
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(enabled) {
        if (!enabled) {
            knob = Offset.Zero
            holdProgress = 0f
        }
    }

    DisposableEffect(enabled) {
        onDispose {
            // A locked direction must survive collapsing the panel. Only a
            // transient drag is cancelled when the pad leaves composition.
            if (!lockedState.value) onRelease()
        }
    }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val doubleTapTimeoutMillis = viewConfiguration.doubleTapTimeoutMillis
                    val doubleTapSlop = 28.dp.toPx()
                    val lockThreshold = 4.dp.toPx()
                    val jitterSlop = 2.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val now = SystemClock.uptimeMillis()
                        val isDoubleTap = lastTapUpMillis != 0L &&
                            now - lastTapUpMillis <= doubleTapTimeoutMillis &&
                            (down.position - lastTapPosition).getDistance() <= doubleTapSlop
                        if (isDoubleTap) {
                            lastTapUpMillis = 0L
                            knob = Offset.Zero
                            holdProgress = 0f
                            onRelease()
                            var event = awaitPointerEvent()
                            while (event.changes.any { it.pressed }) {
                                event.changes.forEach { it.consume() }
                                event = awaitPointerEvent()
                            }
                            return@awaitEachGesture
                        }

                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = (minOf(size.width, size.height) / 2f - 30.dp.toPx())
                            .coerceAtLeast(1f)
                        fun update(position: Offset) {
                            var delta = position - center
                            val distance = delta.getDistance()
                            if (distance > maxRadius) delta *= maxRadius / distance
                            knob = delta
                            onVectorChange(
                                (delta.x / maxRadius).coerceIn(-1f, 1f),
                                (-delta.y / maxRadius).coerceIn(-1f, 1f),
                            )
                        }

                        // A fresh touch leaves any previous lock. The user can
                        // then drag and rest again to re-lock, or release
                        // before the hold completes to snap back to center.
                        if (lockedState.value) onRelease()
                        update(down.position)
                        var pointerPosition = down.position
                        var lockedNow = false
                        var lockedDuringGesture = false
                        var holdAnchor = down.position
                        var lastStillAt = now
                        holdProgress = 0f
                        while (true) {
                            val currentNow = SystemClock.uptimeMillis()
                            if (!lockedNow) {
                                val idle = currentNow - lastStillAt
                                val canLock = knob.getDistance() > lockThreshold
                                holdProgress = if (canLock) {
                                    (idle.toFloat() / LOCK_HOLD_MILLIS).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                if (idle >= LOCK_HOLD_MILLIS && canLock) {
                                    lockedNow = true
                                    lockedDuringGesture = true
                                    holdProgress = 1f
                                    onLock()
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                            val wait = if (lockedNow) {
                                Long.MAX_VALUE
                            } else {
                                (LOCK_HOLD_MILLIS - (currentNow - lastStillAt)).coerceAtLeast(1L)
                            }
                            val event = if (lockedNow) {
                                awaitPointerEvent()
                            } else {
                                withTimeoutOrNull(wait) { awaitPointerEvent() }
                            }
                            if (event == null) {
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            pointerPosition = change.position
                            if (!change.pressed) break
                            if (change.positionChanged()) {
                                update(change.position)
                                // Only meaningful displacement restarts the hold
                                // timer. Real touchscreens keep delivering tiny
                                // move events while a finger is resting still.
                                if ((change.position - holdAnchor).getDistance() > jitterSlop) {
                                    holdAnchor = change.position
                                    lastStillAt = SystemClock.uptimeMillis()
                                    if (!lockedNow) holdProgress = 0f
                                }
                                change.consume()
                            }
                        }

                        val moved = (pointerPosition - down.position).getDistance() >
                            viewConfiguration.touchSlop
                        if (!lockedNow) {
                            knob = Offset.Zero
                            holdProgress = 0f
                            onRelease()
                        } else {
                            holdProgress = 1f
                        }
                        // Only short, stationary taps count toward double-tap.
                        if (!lockedDuringGesture && !moved) {
                            lastTapUpMillis = SystemClock.uptimeMillis()
                            lastTapPosition = pointerPosition
                        }
                }
                }
                .semantics {
                    contentDescription = "虚拟摇杆"
                    stateDescription = when {
                        !enabled -> "模拟尚未运行"
                        locked -> "方向已锁定"
                        else -> "拖动选择方向，停住约 0.3 秒即可锁定"
                    }
                    if (enabled) {
                        customActions = listOf(
                            CustomAccessibilityAction("向北移动") {
                                onVectorChange(0f, 1f)
                                onLock()
                                true
                            },
                            CustomAccessibilityAction("向南移动") {
                                onVectorChange(0f, -1f)
                                onLock()
                                true
                            },
                            CustomAccessibilityAction("向东移动") {
                                onVectorChange(1f, 0f)
                                onLock()
                                true
                            },
                            CustomAccessibilityAction("向西移动") {
                                onVectorChange(-1f, 0f)
                                onLock()
                                true
                            },
                            CustomAccessibilityAction("停止移动") {
                                onRelease()
                                true
                            },
                        )
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = minOf(size.width, size.height) / 2f - 4.dp.toPx()
            val knobRadius = minOf(size.width, size.height) * 0.17f
            val travel = (minOf(size.width, size.height) / 2f - 30.dp.toPx())
                .coerceAtLeast(1f)
            val displayedKnob = if (locked) {
                Offset(vector.east * travel, -vector.north * travel)
            } else {
                knob
            }
            val knobCenter = Offset(center.x + displayedKnob.x, center.y + displayedKnob.y)

            drawCircle(color = paletteContainer, radius = outerRadius, center = center)
            drawCircle(
                color = paletteOutline,
                radius = outerRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawCircle(
                color = paletteOutline.copy(alpha = 0.55f),
                radius = outerRadius * 0.45f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Subtle direction ticks.
            val tick = 6.dp.toPx()
            val inner = outerRadius * 0.74f
            drawLine(paletteOutline, Offset(center.x, center.y - inner - tick), Offset(center.x, center.y - inner), strokeWidth = 2.dp.toPx())
            drawLine(paletteOutline, Offset(center.x, center.y + inner), Offset(center.x, center.y + inner + tick), strokeWidth = 2.dp.toPx())
            drawLine(paletteOutline, Offset(center.x - inner - tick, center.y), Offset(center.x - inner, center.y), strokeWidth = 2.dp.toPx())
            drawLine(paletteOutline, Offset(center.x + inner, center.y), Offset(center.x + inner + tick, center.y), strokeWidth = 2.dp.toPx())

            if (locked && enabled) {
                // A quiet halo tells the user the direction is now pinned.
                drawCircle(
                    color = palettePrimary.copy(alpha = 0.22f),
                    radius = knobRadius + 4.dp.toPx(),
                    center = knobCenter,
                )
            } else if (enabled && holdProgress > 0.01f) {
                // Fill a thin ring while the finger rests; once it completes,
                // the direction locks and the halo above takes over.
                val ringRadius = knobRadius + 3.dp.toPx()
                drawArc(
                    color = palettePrimary.copy(alpha = 0.8f),
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(knobCenter.x - ringRadius, knobCenter.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            drawCircle(
                color = if (enabled) palettePrimary else paletteOutline,
                radius = knobRadius,
                center = knobCenter,
            )
            drawCircle(
                color = paletteOnPrimary.copy(alpha = 0.75f),
                radius = knobRadius * 0.28f,
                center = knobCenter,
            )
        }
    }
}
