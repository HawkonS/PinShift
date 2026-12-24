@file:Suppress("DEPRECATION")

package tech.hawkon.pinshift.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.system.DeviceDiagnostics

class MockLocationException(message: String) : Exception(message)

/**
 * Thin wrapper around Android's test-provider API. No accessibility service,
 * root or shell access is involved: the user grants mock-location access in
 * Developer options, which is the standard Android testing mechanism.
 */
class MockLocationEngine(private val context: Context) {
    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)
    private val activeProviders = mutableListOf<ProviderSpec>()
    private val providerErrors = mutableMapOf<String, String>()
    var warnings: List<String> = emptyList()
        private set

    @SuppressLint("WrongConstant")
    fun start() {
        if (activeProviders.isNotEmpty()) {
            val failures = stop()
            if (failures.isNotEmpty()) {
                throw MockLocationException(
                    "仍有未清理的模拟位置源：${failures.joinToString("；")}",
                )
            }
        }
        val target = manager ?: throw MockLocationException("系统定位服务不可用")
        providerErrors.clear()
        for (spec in providerSpecs()) {
            // A killed process can leave its test providers behind. Clear them before
            // installing the new session so a later launch does not inherit stale data.
            try {
                target.removeTestProvider(spec.name)
            } catch (_: Throwable) {
                // Not a test provider (or already gone): nothing stale to remove.
            }
            try {
                target.addTestProvider(
                    spec.name,
                    spec.requiresNetwork,
                    spec.requiresSatellite,
                    spec.requiresCell,
                    spec.hasMonetaryCost,
                    spec.supportsAltitude,
                    spec.supportsSpeed,
                    spec.supportsBearing,
                    spec.powerRequirement,
                    spec.accuracy,
                )
                target.setTestProviderEnabled(spec.name, true)
                activeProviders += spec
            } catch (error: Throwable) {
                try {
                    target.removeTestProvider(spec.name)
                } catch (_: Throwable) {
                    // The provider may never have been installed.
                }
                providerErrors[spec.name] = describeError(spec.name, error)
            }
        }
        if (activeProviders.isEmpty()) {
            throw MockLocationException(
                "无法创建模拟位置源，请确认已在开发者选项中选择「移点」。" +
                    providerErrors.values.joinToString("；"),
            )
        }
        publishWarnings()
    }

    fun push(
        point: GeoPoint,
        altitudeMeters: Double,
        speedMps: Double,
        bearingDegrees: Double,
    ) {
        val target = manager ?: throw MockLocationException("系统定位服务不可用")
        var delivered = 0
        var lastError: Throwable? = null
        for (spec in activeProviders) {
            try {
                val location = Location(spec.name).apply {
                    latitude = point.latitude
                    longitude = point.longitude
                    altitude = altitudeMeters
                    accuracy = spec.locationAccuracyMeters
                    speed = speedMps.toFloat().coerceAtLeast(0f)
                    bearing = bearingDegrees.toFloat().coerceIn(0f, 360f)
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    verticalAccuracyMeters = 3.0f
                    speedAccuracyMetersPerSecond = 0.5f
                    bearingAccuracyDegrees = 5.0f
                    if (spec.name == LocationManager.GPS_PROVIDER) {
                        extras = Bundle().apply { putInt("satellites", 7) }
                    }
                }
                target.setTestProviderLocation(spec.name, location)
                delivered += 1
                providerErrors.remove(spec.name)
            } catch (error: Throwable) {
                lastError = error
                providerErrors[spec.name] = describePushError(spec.name, error)
            }
        }
        publishWarnings()
        if (delivered == 0) {
            throw MockLocationException(
                "向模拟位置源写入位置失败：${lastError?.message ?: lastError?.javaClass?.simpleName ?: "未知错误"}",
            )
        }
    }

    fun stop(): List<String> {
        if (activeProviders.isEmpty()) {
            providerErrors.clear()
            warnings = emptyList()
            return emptyList()
        }
        val target = manager
        if (target == null) {
            val failures = listOf("系统定位服务不可用，无法移除测试位置源。")
            providerErrors.clear()
            failures.forEachIndexed { index, failure -> providerErrors["stop-$index"] = failure }
            warnings = failures
            return failures
        }
        if (!DeviceDiagnostics.isMockLocationAllowed(context)) {
            val failures = listOf("未获得模拟位置授权，无法移除系统测试位置源。")
            providerErrors.clear()
            failures.forEachIndexed { index, failure -> providerErrors["stop-$index"] = failure }
            warnings = failures
            return failures
        }
        val failures = mutableListOf<String>()
        for (spec in activeProviders.toList().asReversed()) {
            try {
                target.setTestProviderEnabled(spec.name, false)
            } catch (_: Throwable) {
                // Best effort: the provider may already have been torn down.
            }
            var removed = false
            try {
                target.removeTestProvider(spec.name)
                removed = true
            } catch (_: IllegalArgumentException) {
                // The provider is already not a test provider.
                removed = true
            } catch (_: SecurityException) {
                failures += "无法移除 ${spec.name}：缺少模拟位置授权"
            } catch (error: Throwable) {
                failures += "无法移除 ${spec.name}：${error.message ?: error.javaClass.simpleName}"
            }
            if (removed) {
                activeProviders.remove(spec)
            }
        }
        providerErrors.clear()
        failures.forEachIndexed { index, failure -> providerErrors["stop-$index"] = failure }
        warnings = failures
        return failures
    }

    /**
     * Best-effort removal of test providers that may have survived a killed
     * process. Providers that are not test providers are left untouched.
     */
    fun cleanupStaleProviders(): List<String> {
        if (activeProviders.isNotEmpty()) return stop()
        val target = manager ?: return listOf("系统定位服务不可用，无法清理测试位置源。")
        if (!DeviceDiagnostics.isMockLocationAllowed(context)) {
            return listOf("未获得模拟位置授权，无法清理系统测试位置源。")
        }
        val failures = mutableListOf<String>()
        for (spec in providerSpecs()) {
            try {
                target.removeTestProvider(spec.name)
            } catch (_: IllegalArgumentException) {
                // Not a test provider; nothing to clean.
            } catch (_: SecurityException) {
                failures += "无法清理 ${spec.name}：缺少模拟位置授权"
            } catch (error: Throwable) {
                failures += "无法清理 ${spec.name}：${error.message ?: error.javaClass.simpleName}"
            }
        }
        providerErrors.clear()
        failures.forEachIndexed { index, failure -> providerErrors["cleanup-$index"] = failure }
        warnings = failures
        return failures
    }

    private fun publishWarnings() {
        warnings = providerErrors.values.toList()
    }

    private fun describeError(provider: String, error: Throwable): String =
        "$provider: ${error.message ?: error.javaClass.simpleName}"

    private fun describePushError(provider: String, error: Throwable): String =
        "向 $provider 写入模拟位置失败：${error.message ?: error.javaClass.simpleName}"

    @Suppress("DEPRECATION")
    private fun providerSpecs(): List<ProviderSpec> = buildList {
        add(
            ProviderSpec(
                name = LocationManager.GPS_PROVIDER,
                requiresNetwork = false,
                requiresSatellite = true,
                requiresCell = false,
                hasMonetaryCost = false,
                supportsAltitude = true,
                supportsSpeed = true,
                supportsBearing = true,
                powerRequirement = Criteria.POWER_HIGH,
                accuracy = Criteria.ACCURACY_FINE,
                locationAccuracyMeters = 1.0f,
            ),
        )
        add(
            ProviderSpec(
                name = LocationManager.NETWORK_PROVIDER,
                requiresNetwork = true,
                requiresSatellite = false,
                requiresCell = true,
                hasMonetaryCost = true,
                supportsAltitude = true,
                supportsSpeed = true,
                supportsBearing = true,
                powerRequirement = Criteria.POWER_LOW,
                accuracy = Criteria.ACCURACY_COARSE,
                locationAccuracyMeters = 2.0f,
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                ProviderSpec(
                    name = LocationManager.FUSED_PROVIDER,
                    requiresNetwork = false,
                    requiresSatellite = false,
                    requiresCell = false,
                    hasMonetaryCost = false,
                    supportsAltitude = true,
                    supportsSpeed = true,
                    supportsBearing = true,
                    powerRequirement = Criteria.POWER_LOW,
                    accuracy = Criteria.ACCURACY_FINE,
                    locationAccuracyMeters = 3.0f,
                ),
            )
        }
    }

    private data class ProviderSpec(
        val name: String,
        val requiresNetwork: Boolean,
        val requiresSatellite: Boolean,
        val requiresCell: Boolean,
        val hasMonetaryCost: Boolean,
        val supportsAltitude: Boolean,
        val supportsSpeed: Boolean,
        val supportsBearing: Boolean,
        val powerRequirement: Int,
        val accuracy: Int,
        val locationAccuracyMeters: Float,
    )
}
