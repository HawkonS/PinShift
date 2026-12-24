package tech.hawkon.pinshift.core.model

import kotlinx.serialization.Serializable

/** A WGS-84 coordinate pair used by Android's location providers. */
@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    val isValid: Boolean
        get() = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/** Coordinate systems a user can see or type in the app. */
enum class CoordinateSystem {
    /** The coordinate system used by Android's Location objects and most GPS tools. */
    WGS84,

    /** The coordinate system rendered by Baidu Maps. */
    BD09,
}

@Serializable
enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
data class SpeedPreset(
    val id: String,
    val name: String,
    val speedMps: Double,
    val builtIn: Boolean = false,
)

object SpeedPresetIds {
    const val WALK = "walk"
    const val RUN = "run"
    const val BIKE = "bike"
}

fun defaultSpeedPresets(): List<SpeedPreset> = listOf(
    SpeedPreset(id = SpeedPresetIds.WALK, name = "步行", speedMps = 1.2, builtIn = true),
    SpeedPreset(id = SpeedPresetIds.RUN, name = "跑步", speedMps = 3.6, builtIn = true),
    SpeedPreset(id = SpeedPresetIds.BIKE, name = "骑行", speedMps = 10.0, builtIn = true),
)

object MapProviderIds {
    const val BAIDU = "baidu"
    const val COORDINATES = "coordinates"
}

/**
 * A location chosen by the user. Coordinates are stored in WGS-84 because that
 * is the system of truth for the simulated Android location; map adapters
 * convert at their boundary.
 */
@Serializable
data class Place(
    val id: String,
    val name: String,
    val address: String = "",
    val point: GeoPoint,
    val createdAtEpochMs: Long,
    val favorite: Boolean = false,
)

@Serializable
data class SearchEntry(
    val keyword: String,
    val usedAtEpochMs: Long,
    val favorite: Boolean = false,
)

@Serializable
data class HistoryData(
    val places: List<Place> = emptyList(),
    val searches: List<SearchEntry> = emptyList(),
)

@Serializable
data class AppSettings(
    val consentAccepted: Boolean = false,
    val onboardingComplete: Boolean = false,
    val mapProviderId: String = MapProviderIds.BAIDU,
    val baiduAk: String = "",
    val speedPresets: List<SpeedPreset> = defaultSpeedPresets(),
    val altitudeMeters: Double = 55.0,
    val randomOffsetEnabled: Boolean = false,
    val latitudeOffsetMeters: Double = 10.0,
    val longitudeOffsetMeters: Double = 10.0,
    val historyRetentionDays: Int = 7,
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val overlayTransparency: Float = 0f,
    val notificationPrompted: Boolean = false,
)
