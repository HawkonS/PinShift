package tech.hawkon.pinshift.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import tech.hawkon.pinshift.core.model.GeoPoint

data class DeviceLocationFix(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val provider: String,
)

/**
 * Reads the device's own location for the map's "定位到我的位置" action.
 *
 * Android's test providers replace the normal providers while a simulation is
 * running. Callers therefore use the simulation point directly while running
 * and only ask this helper for a real fix when no simulation is active.
 */
object DeviceLocation {
    private const val DEFAULT_TIMEOUT_MS = 8_000L
    private const val MAX_LAST_KNOWN_AGE_MS = 5 * 60 * 1_000L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(
        context: Context,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): DeviceLocationFix? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = enabledProviders(manager)
        if (providers.isNotEmpty()) {
            val fresh = withTimeoutOrNull(timeoutMs) {
                awaitFirstFix(context, manager, providers)
            }
            if (fresh != null) return fresh
        }
        return freshestLastKnown(manager, providers)
    }

    private fun enabledProviders(manager: LocationManager): List<String> {
        val available = runCatching { manager.allProviders }.getOrDefault(emptyList())
        val ordered = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }
        return ordered.filter { provider ->
            provider in available &&
                runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitFirstFix(
        context: Context,
        manager: LocationManager,
        providers: List<String>,
    ): DeviceLocationFix? = suspendCancellableCoroutine { continuation ->
        val signals = Collections.synchronizedList(mutableListOf<CancellationSignal>())
        val finished = AtomicBoolean(false)
        val pending = AtomicInteger(providers.size)
        val executor = ContextCompat.getMainExecutor(context)

        fun finish(fix: DeviceLocationFix?) {
            if (!finished.compareAndSet(false, true)) return
            synchronized(signals) {
                signals.forEach { signal -> runCatching { signal.cancel() } }
            }
            if (continuation.isActive) continuation.resume(fix)
        }

        for (provider in providers) {
            if (finished.get()) break
            val signal = CancellationSignal()
            signals += signal
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    signal,
                    executor,
                ) { location ->
                    if (location != null) {
                        finish(location.toFix())
                    } else if (pending.decrementAndGet() == 0) {
                        finish(null)
                    }
                }
            } catch (_: Throwable) {
                if (pending.decrementAndGet() == 0) finish(null)
            }
        }
        continuation.invokeOnCancellation {
            finished.set(true)
            synchronized(signals) {
                signals.forEach { signal -> runCatching { signal.cancel() } }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun freshestLastKnown(
        manager: LocationManager,
        providers: List<String>,
    ): DeviceLocationFix? {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val fresh = providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.filter { location ->
            val ageMs = location.ageMillis(nowNanos)
            ageMs in 0..MAX_LAST_KNOWN_AGE_MS
        }
        val latest = fresh.minByOrNull { it.ageMillis(nowNanos) } ?: return null
        return latest.toFix()
    }

    private fun Location.ageMillis(nowNanos: Long): Long {
        if (elapsedRealtimeNanos <= 0L) return Long.MAX_VALUE
        return ((nowNanos - elapsedRealtimeNanos) / 1_000_000L).coerceAtLeast(0L)
    }

    private fun Location.toFix(): DeviceLocationFix =
        DeviceLocationFix(
            point = GeoPoint(latitude, longitude),
            accuracyMeters = accuracy.coerceAtLeast(0f),
            provider = provider.orEmpty(),
        )
}
