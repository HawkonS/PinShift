package tech.hawkon.pinshift.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.core.model.SpeedPreset
import tech.hawkon.pinshift.core.model.SpeedPresetIds
import tech.hawkon.pinshift.core.model.defaultSpeedPresets

class SettingsPolicyTest {
    @Test
    fun `defaults are valid`() {
        val default = AppSettings()
        assertEquals(default, SettingsPolicy.normalize(default))
        assertEquals(listOf("步行", "跑步", "骑行"), default.speedPresets.map { it.name })
        assertEquals(listOf(1.2, 3.6, 10.0), default.speedPresets.map { it.speedMps })
        assertTrue(default.speedPresets.all { it.builtIn })
        assertEquals(defaultSpeedPresets(), default.speedPresets)
    }

    @Test
    fun `out of range numbers are repaired`() {
        val broken = AppSettings(
            speedPresets = listOf(
                SpeedPreset(SpeedPresetIds.WALK, "步行", -1.0, true),
                SpeedPreset(SpeedPresetIds.RUN, "跑步", Double.NaN, true),
                SpeedPreset(SpeedPresetIds.BIKE, "骑行", 500.0, true),
            ),
            altitudeMeters = 99999.0,
            latitudeOffsetMeters = -5.0,
            longitudeOffsetMeters = 100000.0,
            historyRetentionDays = 0,
        )
        val normalized = SettingsPolicy.normalize(broken)
        assertEquals(SettingsPolicy.MIN_SPEED_MPS, normalized.speedPresets[0].speedMps, 0.0)
        assertEquals(3.6, normalized.speedPresets[1].speedMps, 0.0)
        assertEquals(SettingsPolicy.MAX_SPEED_MPS, normalized.speedPresets[2].speedMps, 0.0)
        assertEquals(SettingsPolicy.MAX_ALTITUDE_METERS, normalized.altitudeMeters, 0.0)
        assertEquals(0.0, normalized.latitudeOffsetMeters, 0.0)
        assertEquals(SettingsPolicy.MAX_OFFSET_METERS, normalized.longitudeOffsetMeters, 0.0)
        assertEquals(7, normalized.historyRetentionDays)
    }

    @Test
    fun `ak and provider id are trimmed and blank provider falls back`() {
        val settings = SettingsPolicy.normalize(
            AppSettings(baiduAk = "  abc  ", mapProviderId = "   "),
        )
        assertEquals("abc", settings.baiduAk)
        assertEquals(MapProviderIds.BAIDU, settings.mapProviderId)
    }

    @Test
    fun `overlay transparency is finite and capped`() {
        assertEquals(0.8f, SettingsPolicy.normalize(AppSettings(overlayTransparency = 2f)).overlayTransparency, 0f)
        assertEquals(0f, SettingsPolicy.normalize(AppSettings(overlayTransparency = -1f)).overlayTransparency, 0f)
        assertEquals(0f, SettingsPolicy.normalize(AppSettings(overlayTransparency = Float.NaN)).overlayTransparency, 0f)
        assertEquals(0.4f, SettingsPolicy.normalize(AppSettings(overlayTransparency = 0.4f)).overlayTransparency, 0f)
    }

    @Test
    fun `speed presets keep custom entries and fall back to built-ins when empty`() {
        val custom = SpeedPreset("custom-1", "  快走  ", 2.5, false)
        val normalized = SettingsPolicy.normalize(
            AppSettings(speedPresets = listOf(custom)),
        )
        assertEquals(listOf(SpeedPreset("custom-1", "快走", 2.5, false)), normalized.speedPresets)
        assertEquals(defaultSpeedPresets(), SettingsPolicy.normalize(AppSettings(speedPresets = emptyList())).speedPresets)
    }

    @Test
    fun `speed presets are unique and limited`() {
        val presets = (0 until SettingsPolicy.MAX_SPEED_PRESETS + 5).map {
            SpeedPreset("id-$it", "档位 $it", 1.0 + it, false)
        } +
            SpeedPreset("id-0", "重复", 9.0, false) +
            SpeedPreset("", "无 id", 5.0, false) +
            SpeedPreset("blank-name", "   ", 5.0, false)
        val normalized = SettingsPolicy.normalize(AppSettings(speedPresets = presets))
        assertEquals(SettingsPolicy.MAX_SPEED_PRESETS, normalized.speedPresets.size)
        assertEquals("id-0", normalized.speedPresets.first().id)
        assertEquals(1.0, normalized.speedPresets.first().speedMps, 0.0)
    }
}
