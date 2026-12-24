package tech.hawkon.pinshift.overlay

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowInsets
import androidx.core.graphics.Insets
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.data.AppStore
import tech.hawkon.pinshift.location.MockLocationRuntime
import tech.hawkon.pinshift.system.DeviceDiagnostics
import kotlin.math.roundToInt

/**
 * Hosts the floating control panel in a system overlay window. The window is
 * added directly to WindowManager (no Activity) so it can stay visible while
 * another app is in front, including while PinShift is in the background.
 */
class FloatingOverlayController(
    private val app: PinShiftApplication,
    private val runtime: MockLocationRuntime,
    private val store: AppStore,
) {
    private val windowManager = app.getSystemService(WindowManager::class.java)
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()
    val uiState = OverlayUiState()
    private val countdownScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var owner: OverlayLifecycleOwner? = null
    private var composeView: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var positionBeforeExpand: Pair<Int, Int>? = null
    private var restoreCollapsedPosition = false
    private var dragRemainderX = 0f
    private var dragRemainderY = 0f

    fun toggle(): Boolean {
        return if (_visible.value) {
            hide()
            false
        } else {
            show()
        }
    }

    fun show(): Boolean {
        if (_visible.value) return true
        if (!DeviceDiagnostics.canDrawOverlays(app)) return false
        val manager = windowManager ?: return false
        return try {
            cancelOverlayCountdown()
            uiState.expanded = false
            uiState.speedPickerOpen = false
            val lifecycleOwner = OverlayLifecycleOwner()
            owner = lifecycleOwner
            val view = buildOverlayView(lifecycleOwner)
            composeView = view
            val screen = screenBounds()
            // Leave a small right margin for the collapsed 112dp two-button bar.
            val initialX = (screen.width() - dp(132)).coerceAtLeast(0)
            val initialY = (screen.height() / 3).coerceAtLeast(0)
            val layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                // Do not lower the window alpha: Android treats that as an
                // obscured overlay for touch filtering. Opacity is applied
                // inside the Compose content instead.
                alpha = 1f
                x = initialX
                y = initialY
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setFitInsetsTypes(0)
                }
            }
            params = layoutParams
            addClampListener(view, layoutParams)
            manager.addView(view, layoutParams)
            _visible.value = true
            view.post { clampAndUpdate(view) }
            true
        } catch (error: Throwable) {
            Log.w(TAG, "Unable to add overlay window", error)
            cleanup()
            false
        }
    }

    private fun buildOverlayView(lifecycleOwner: OverlayLifecycleOwner): ComposeView =
        ComposeView(app).apply {
            setBackgroundColor(Color.TRANSPARENT)
            // Keep this ComposeView attached for the lifetime of the window.
            // Expanding, switching speeds and toggling transparency only
            // update Compose state; the window is never re-added mid-use.
            // Re-adding a translucent window can flash before its first new
            // frame, so the overlay stays attached.
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                OverlayContent(
                    controller = this@FloatingOverlayController,
                    runtime = runtime,
                    store = store,
                )
            }
        }

    private fun addClampListener(view: View, layoutParams: WindowManager.LayoutParams) {
        view.addOnLayoutChangeListener { changedView, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                clampAndUpdate(changedView)
                if (restoreCollapsedPosition) {
                    restoreCollapsedPosition = false
                    val saved = positionBeforeExpand
                    positionBeforeExpand = null
                    if (saved != null) {
                        layoutParams.x = saved.first
                        layoutParams.y = saved.second
                        clampAndUpdate(changedView)
                    }
                }
            }
        }
    }

    fun hide() {
        cancelOverlayCountdown()
        try {
            composeView?.let { windowManager?.removeViewImmediate(it) }
        } catch (_: Throwable) {
            // Window may already be gone.
        }
        cleanup()
        _visible.value = false
    }

    /** Starts a cancellable 3-2-1 countdown for the floating window's play button. */
    fun startOverlayCountdown() {
        if (runtime.isRunning || uiState.countdownSeconds != null) return
        val place = store.selection.value ?: return
        uiState.countdownJob?.cancel()
        uiState.countdownJob = countdownScope.launch {
            val job = coroutineContext[Job]
            try {
                for (second in 3 downTo 1) {
                    uiState.countdownSeconds = second
                    delay(1_000L)
                }
                if (!runtime.isRunning) {
                    val selected = store.selection.value
                    if (selected?.id == place.id) {
                        runtime.startOrMoveTo(selected.point, selected.name)
                    } else {
                        runtime.notifyStartCancelled()
                    }
                }
            } finally {
                if (uiState.countdownJob === job) {
                    uiState.countdownJob = null
                    uiState.countdownSeconds = null
                }
            }
        }
    }

    /** Cancels a pending overlay start without touching a running simulation. */
    fun cancelOverlayCountdown() {
        uiState.countdownJob?.cancel()
        uiState.countdownJob = null
        uiState.countdownSeconds = null
    }

    fun dragBy(dx: Float, dy: Float) {
        val layoutParams = params ?: return
        dragRemainderX += dx
        dragRemainderY += dy
        val stepX = dragRemainderX.roundToInt()
        val stepY = dragRemainderY.roundToInt()
        dragRemainderX -= stepX
        dragRemainderY -= stepY
        if (stepX == 0 && stepY == 0) return
        layoutParams.x += stepX
        layoutParams.y += stepY
        clampAndUpdate(composeView)
    }

    fun capturePositionBeforeExpand() {
        val layoutParams = params ?: return
        positionBeforeExpand = layoutParams.x to layoutParams.y
    }

    fun restorePositionAfterCollapse() {
        restoreCollapsedPosition = positionBeforeExpand != null
    }

    fun onConfigurationChanged() {
        val view = composeView ?: return
        view.postDelayed({ clampAndUpdate(view) }, 120L)
    }

    fun destroy() {
        hide()
        countdownScope.cancel()
    }

    private fun cleanup() {
        val lifecycleOwner = owner
        val view = composeView
        owner = null
        composeView = null
        params = null
        positionBeforeExpand = null
        restoreCollapsedPosition = false
        dragRemainderX = 0f
        dragRemainderY = 0f
        try {
            view?.disposeComposition()
        } catch (_: Throwable) {
            // Composition may already be disposed with the window.
        }
        try {
            lifecycleOwner?.destroy()
        } catch (_: Throwable) {
            // Best effort.
        }
    }

    private fun clampAndUpdate(view: View?) {
        val target = view ?: return
        val layoutParams = params ?: return
        val screen = screenBounds()
        val width = target.width.takeIf { it > 0 } ?: target.measuredWidth
        val height = target.height.takeIf { it > 0 } ?: target.measuredHeight
        if (width <= 0 || height <= 0) return
        val insets: Insets = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val platformInsets = windowManager?.currentWindowMetrics?.windowInsets?.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            if (platformInsets != null) {
                Insets.of(
                    platformInsets.left,
                    platformInsets.top,
                    platformInsets.right,
                    platformInsets.bottom,
                )
            } else {
                Insets.NONE
            }
        } else {
            @Suppress("DEPRECATION")
            view.rootWindowInsets?.let {
                Insets.of(
                    it.systemWindowInsetLeft,
                    it.systemWindowInsetTop,
                    it.systemWindowInsetRight,
                    it.systemWindowInsetBottom,
                )
            } ?: Insets.NONE
        }
        val left = insets.left
        val top = insets.top
        val right = (screen.width() - insets.right).coerceAtLeast(left)
        val bottom = (screen.height() - insets.bottom).coerceAtLeast(top)
        val newX = layoutParams.x.coerceIn(left, (right - width).coerceAtLeast(left))
        val newY = layoutParams.y.coerceIn(top, (bottom - height).coerceAtLeast(top))
        if (newX != layoutParams.x || newY != layoutParams.y) {
            layoutParams.x = newX
            layoutParams.y = newY
        }
        try {
            if (target.isAttachedToWindow) {
                windowManager?.updateViewLayout(target, layoutParams)
            }
        } catch (_: Throwable) {
            // The view may be in the middle of being removed.
        }
    }

    private fun screenBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager?.currentWindowMetrics?.bounds ?: Rect(0, 0, app.resources.displayMetrics.widthPixels, app.resources.displayMetrics.heightPixels)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager?.defaultDisplay?.getRealMetrics(metrics)
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun dp(value: Int): Int = (value * app.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val TAG = "PinShift/Overlay"
    }

}
