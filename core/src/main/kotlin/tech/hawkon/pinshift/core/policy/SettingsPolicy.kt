package tech.hawkon.pinshift.core.policy

import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.SpeedPreset
import tech.hawkon.pinshift.core.model.SpeedPresetIds
import tech.hawkon.pinshift.core.model.defaultSpeedPresets

/** Keeps persisted settings finite and inside the ranges offered by the UI. */
object SettingsPolicy {
    const val MIN_SPEED_MPS = 0.1
    const val MAX_SPEED_MPS = 100.0
    const val MIN_ALTITUDE_METERS = -1000.0
    const val MAX_ALTITUDE_METERS = 10000.0
    const val MAX_OFFSET_METERS = 1000.0
    const val MIN_RETENTION_DAYS = 1
    const val MAX_RETENTION_DAYS = 365
    const val MAX_OVERLAY_TRANSPARENCY = 0.8f
    const val MAX_SPEED_PRESETS = 50

    fun normalize(settings: AppSettings): AppSettings = settings.copy(
        mapProviderId = settings.mapProviderId.trim().ifEmpty { MapProviderIds.BAIDU },
        baiduAk = settings.baiduAk.trim(),
        speedPresets = normalizeSpeedPresets(settings.speedPresets),
        altitudeMeters = clamp(
            settings.altitudeMeters,
            MIN_ALTITUDE_METERS,
            MAX_ALTITUDE_METERS,
            55.0,
        ),
        latitudeOffsetMeters = clamp(
            settings.latitudeOffsetMeters,
            0.0,
            MAX_OFFSET_METERS,
            10.0,
        ),
        longitudeOffsetMeters = clamp(
            settings.longitudeOffsetMeters,
            0.0,
            MAX_OFFSET_METERS,
            10.0,
        ),
        historyRetentionDays = clampInt(
            settings.historyRetentionDays,
            MIN_RETENTION_DAYS,
            MAX_RETENTION_DAYS,
            7,
        ),
        overlayTransparency = if (settings.overlayTransparency.isFinite()) {
            settings.overlayTransparency.coerceIn(0f, MAX_OVERLAY_TRANSPARENCY)
        } else {
            0f
        },
    )

    private fun clamp(value: Double, min: Double, max: Double, fallback: Double): Double =
        if (!value.isFinite()) fallback else value.coerceIn(min, max)

    private fun clampInt(value: Int, min: Int, max: Int, fallback: Int): Int =
        if (value in min..max) value else fallback

    private fun normalizeSpeedPresets(presets: List<SpeedPreset>): List<SpeedPreset> {
        val normalized = presets
            .asSequence()
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_SPEED_PRESETS)
            .map { preset ->
                preset.copy(
                    name = preset.name.trim(),
                    speedMps = clamp(
                        preset.speedMps,
                        MIN_SPEED_MPS,
                        MAX_SPEED_MPS,
                        fallbackSpeed(preset.id),
                    ),
                )
            }
            .toList()
        return normalized.ifEmpty { defaultSpeedPresets() }
    }

    private fun fallbackSpeed(id: String): Double = when (id) {
        SpeedPresetIds.WALK -> 1.2
        SpeedPresetIds.RUN -> 3.6
        SpeedPresetIds.BIKE -> 10.0
        else -> 1.0
    }
}
