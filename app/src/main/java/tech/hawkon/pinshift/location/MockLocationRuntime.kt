package tech.hawkon.pinshift.location

import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.geo.GeoMath
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.data.AppStore
import tech.hawkon.pinshift.system.DeviceDiagnostics
import kotlin.math.atan2
import kotlin.math.sqrt

data class JoystickVector(val east: Float, val north: Float) {
    val magnitude: Float get() = sqrt(east * east + north * north)

    companion object {
        val ZERO = JoystickVector(0f, 0f)
    }
}

data class MockState(
    val running: Boolean = false,
    val point: GeoPoint? = null,
    val placeName: String = "",
    val activePresetId: String? = null,
    val startedAtEpochMs: Long = 0L,
    val lastUpdateEpochMs: Long = 0L,
    val error: String? = null,
    val warnings: List<String> = emptyList(),
    val errorRevision: Long = 0L,
)

/**
 * Owns the simulated-location session. The foreground service exists to keep
 * the process alive and to show a stop action; this runtime does the actual
 * stepping so the UI and the floating panel share one source of truth.
 */
class MockLocationRuntime(
    private val app: PinShiftApplication,
    private val store: AppStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = MockLocationEngine(app)

    private val _state = MutableStateFlow(MockState())
    val state: StateFlow<MockState> = _state.asStateFlow()

    private val _joystick = MutableStateFlow(JoystickVector.ZERO)
    val joystick: StateFlow<JoystickVector> = _joystick.asStateFlow()

    private val _joystickLocked = MutableStateFlow(false)
    val joystickLocked: StateFlow<Boolean> = _joystickLocked.asStateFlow()

    private val _startAttempts = MutableStateFlow(0L)
    val startAttempts: StateFlow<Long> = _startAttempts.asStateFlow()

    private var loopJob: Job? = null
    private var lastCleanupErrorMessage: String? = null

    private var _currentSessionId = 0L
    val currentSessionId: Long get() = _currentSessionId

    val isRunning: Boolean get() = _state.value.running

    fun startOrMoveTo(point: GeoPoint, placeName: String) {
        if (_state.value.running) {
            moveTo(point, placeName)
        } else {
            start(point, placeName)
        }
    }

    fun start(point: GeoPoint, placeName: String) {
        _startAttempts.update { it + 1 }
        if (!point.isValid) {
            reportError("位置无效，请先选择一个位置。")
            return
        }
        if (!DeviceDiagnostics.hasFineLocation(app)) {
            reportError("缺少精确位置权限，无法启动位置模拟。")
            return
        }
        if (!DeviceDiagnostics.isMockLocationAllowed(app)) {
            reportError("尚未授权模拟位置。请在开发者选项中选择「移点」为模拟位置信息应用。")
            return
        }
        if (_state.value.running) return

        val cleanName = placeName.trim().ifEmpty { "未命名位置" }
        store.setMockProviderCleanupPending(true)
        try {
            engine.start()
        } catch (error: Throwable) {
            val failures = cleanupEngine()
            val message = buildString {
                append(error.message ?: "无法启动模拟位置服务。")
                if (failures.isNotEmpty()) append("\n").append(cleanupFailureMessage(failures))
            }
            reportError(message)
            return
        }

        val previous = _state.value
        val activePresetId = previous.activePresetId
        _joystick.value = JoystickVector.ZERO
        _joystickLocked.value = false
        _currentSessionId += 1
        _state.value = MockState(
            running = true,
            point = point,
            placeName = cleanName,
            activePresetId = activePresetId,
            startedAtEpochMs = System.currentTimeMillis(),
            lastUpdateEpochMs = System.currentTimeMillis(),
            warnings = engine.warnings,
            errorRevision = previous.errorRevision,
        )

        val intent = Intent(app, MockLocationService::class.java)
            .setAction(MockLocationService.ACTION_START)
        try {
            ContextCompat.startForegroundService(app, intent)
        } catch (error: Throwable) {
            val failures = cleanupEngine()
            val message = buildString {
                append("无法启动前台定位服务：")
                append(error.message ?: error.javaClass.simpleName)
                if (failures.isNotEmpty()) append("\n").append(cleanupFailureMessage(failures))
            }
            _state.value = MockState(
                activePresetId = activePresetId,
                warnings = failures,
                error = message,
                errorRevision = previous.errorRevision + 1,
            )
            if (failures.isNotEmpty()) lastCleanupErrorMessage = message
            return
        }
        store.selection.value?.let { store.recordSimulatedPlace(it) }
        startLoop()
    }

    fun moveTo(point: GeoPoint, placeName: String) {
        if (!_state.value.running || !point.isValid) return
        val cleanName = placeName.trim().ifEmpty { "未命名位置" }
        _state.update { it.copy(point = point, placeName = cleanName) }
        store.selection.value?.let { store.recordSimulatedPlace(it) }
    }

    fun setActivePreset(presetId: String) {
        _state.update { it.copy(activePresetId = presetId) }
    }

    fun setJoystick(east: Float, north: Float) {
        _joystick.value = JoystickVector(
            east = east.coerceIn(-1f, 1f),
            north = north.coerceIn(-1f, 1f),
        )
    }

    /** Keeps the current direction after the finger is lifted. */
    fun lockJoystick() {
        _joystickLocked.value = true
    }

    fun releaseJoystick() {
        _joystick.value = JoystickVector.ZERO
        _joystickLocked.value = false
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        _joystick.value = JoystickVector.ZERO
        _joystickLocked.value = false
        val previous = _state.value
        val failures = cleanupEngine()
        val message = if (failures.isEmpty()) null else cleanupFailureMessage(failures)
        lastCleanupErrorMessage = message
        _state.value = MockState(
            activePresetId = previous.activePresetId,
            warnings = failures,
            error = message,
            errorRevision = if (message == null) previous.errorRevision else previous.errorRevision + 1,
        )
        try {
            app.stopService(Intent(app, MockLocationService::class.java))
        } catch (_: Throwable) {
            // Service may already be gone.
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun notifyStartCancelled() {
        reportError("所选位置已变更，已取消开始。")
    }

    /**
     * Removes any mock providers left behind by a previous process. Safe to
     * call on Application startup before any session exists.
     */
    fun cleanupPendingProvidersOnStartup() {
        if (isRunning) return
        val pending = store.isMockProviderCleanupPending()
        if (!pending && !DeviceDiagnostics.isMockLocationAllowed(app)) return
        cleanupPendingProviders()
    }

    /** Called when the app returns to the foreground after permissions were granted. */
    fun retryPendingProviderCleanup() {
        if (isRunning || !store.isMockProviderCleanupPending()) return
        cleanupPendingProviders()
    }

    private fun cleanupPendingProviders() {
        if (isRunning) return
        val failures = if (!DeviceDiagnostics.isMockLocationAllowed(app)) {
            listOf("未获得模拟位置授权，无法清理系统测试位置源。")
        } else {
            try {
                engine.cleanupStaleProviders()
            } catch (error: Throwable) {
                listOf(error.message ?: error.javaClass.simpleName)
            }
        }
        if (failures.isEmpty()) {
            store.setMockProviderCleanupPending(false)
            if (lastCleanupErrorMessage != null) {
                val cleanupError = lastCleanupErrorMessage
                lastCleanupErrorMessage = null
                _state.update {
                    if (it.error == cleanupError) {
                        it.copy(error = null, warnings = emptyList())
                    } else {
                        it.copy(warnings = emptyList())
                    }
                }
            } else {
                _state.update { it.copy(warnings = emptyList()) }
            }
        } else {
            store.setMockProviderCleanupPending(true)
            val message = cleanupFailureMessage(failures, startup = true)
            lastCleanupErrorMessage = message
            _state.update {
                it.copy(
                    error = message,
                    warnings = failures,
                    errorRevision = it.errorRevision + 1,
                )
            }
        }
    }

    private fun reportError(message: String) {
        _state.update { it.copy(error = message, errorRevision = it.errorRevision + 1) }
    }

    private fun cleanupEngine(): List<String> {
        val failures = try {
            engine.stop()
        } catch (error: Throwable) {
            listOf("清理测试位置源失败：${error.message ?: error.javaClass.simpleName}")
        }
        store.setMockProviderCleanupPending(failures.isNotEmpty())
        return failures
    }

    private fun cleanupFailureMessage(failures: List<String>, startup: Boolean = false): String {
        val lead = if (startup) {
            "上次模拟可能未正常结束，系统测试位置源尚未清理。"
        } else {
            "模拟位置已停止，但系统测试位置源未能完全恢复。"
        }
        return buildString {
            append(lead)
            append("请重新在开发者选项中选择「移点」为模拟位置信息应用，然后返回应用重试。")
            failures.firstOrNull()?.let { append("（").append(it).append("）") }
        }
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var lastTick = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(TICK_MS)
                val now = SystemClock.elapsedRealtime()
                val dt = ((now - lastTick).coerceIn(1L, 1500L)) / 1000.0
                lastTick = now

                if (!DeviceDiagnostics.isMockLocationAllowed(app)) {
                    failAfterEngineError(
                        MockLocationException("模拟位置授权已撤销，请在开发者选项中重新选择「移点」。"),
                    )
                    break
                }
                if (!DeviceDiagnostics.hasFineLocation(app)) {
                    failAfterEngineError(MockLocationException("精确位置权限已被撤销。"))
                    break
                }

                val current = _state.value
                val currentPoint = current.point ?: continue
                val vector = _joystick.value
                val moving = vector.magnitude > 0.01f
                val settings = store.settings.value
                val activePreset = settings.speedPresets.firstOrNull {
                    it.id == current.activePresetId
                } ?: settings.speedPresets.firstOrNull()
                val speed = activePreset?.speedMps ?: 1.2
                val effectiveSpeed = if (moving) {
                    speed * minOf(vector.magnitude, 1f).toDouble()
                } else {
                    0.0
                }
                val nextPoint = if (moving) {
                    GeoMath.advance(
                        currentPoint,
                        eastFraction = vector.east.toDouble(),
                        northFraction = vector.north.toDouble(),
                        speedMps = speed,
                        dtSeconds = dt,
                    )
                } else {
                    currentPoint
                }
                val bearing = if (moving) bearingFor(vector) else 0.0
                try {
                    engine.push(
                        point = nextPoint,
                        altitudeMeters = settings.altitudeMeters,
                        speedMps = effectiveSpeed,
                        bearingDegrees = bearing,
                    )
                    _state.update {
                        it.copy(
                            point = nextPoint,
                            lastUpdateEpochMs = System.currentTimeMillis(),
                            warnings = engine.warnings,
                        )
                    }
                } catch (error: Throwable) {
                    failAfterEngineError(error)
                    break
                }
            }
        }
    }

    private fun failAfterEngineError(error: Throwable) {
        val previous = _state.value
        loopJob?.cancel()
        loopJob = null
        _joystick.value = JoystickVector.ZERO
        _joystickLocked.value = false
        val failures = cleanupEngine()
        val message = buildString {
            append("模拟位置已停止：")
            append(error.message ?: error.javaClass.simpleName)
            if (failures.isNotEmpty()) append("\n").append(cleanupFailureMessage(failures))
        }
        if (failures.isNotEmpty()) lastCleanupErrorMessage = message
        _state.value = MockState(
            activePresetId = previous.activePresetId,
            warnings = failures,
            error = message,
            errorRevision = previous.errorRevision + 1,
        )
        try {
            app.stopService(Intent(app, MockLocationService::class.java))
        } catch (_: Throwable) {
            // Service may already be gone.
        }
    }

    private fun bearingFor(vector: JoystickVector): Double =
        (Math.toDegrees(atan2(vector.east.toDouble(), vector.north.toDouble())) + 360.0) % 360.0

    private companion object {
        const val TICK_MS = 200L
    }
}
