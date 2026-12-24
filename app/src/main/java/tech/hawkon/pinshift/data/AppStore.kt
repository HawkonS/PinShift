package tech.hawkon.pinshift.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.HistoryData
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.core.policy.HistoryPolicy
import tech.hawkon.pinshift.core.policy.SettingsPolicy
import java.io.File
import java.util.UUID

/**
 * Small, local-only state store. Settings live in SharedPreferences so the
 * Application can read them synchronously before creating any map objects.
 * History and the current selection are JSON files in app-private storage.
 * No data leaves the device except requests made by the selected map provider.
 */
class AppStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val historyFile = File(appContext.filesDir, "history.json")
    private val selectionFile = File(appContext.filesDir, "selection.json")

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(readHistory())
    val history: StateFlow<HistoryData> = _history.asStateFlow()

    private val _selection = MutableStateFlow(readSelection())
    val selection: StateFlow<Place?> = _selection.asStateFlow()

    init {
        // Apply the retention policy once on startup so expired records do
        // not reappear after an upgrade or a device clock jump.
        val normalized = HistoryPolicy.normalize(
            data = _history.value,
            nowEpochMs = System.currentTimeMillis(),
            retentionDays = _settings.value.historyRetentionDays,
        )
        if (normalized != _history.value) {
            _history.value = normalized
            persistHistory()
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        val updated = SettingsPolicy.normalize(transform(_settings.value))
        _settings.value = updated
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(updated)).apply()
        return updated
    }

    fun acceptConsent() {
        updateSettings { it.copy(consentAccepted = true) }
    }

    fun completeOnboarding() {
        updateSettings { it.copy(onboardingComplete = true) }
    }

    /**
     * Makes [place] the current selection. Choosing a point does not add it
     * to location history; that happens only when a simulation starts or
     * moves to it.
     */
    fun choosePlace(place: Place) {
        _selection.value = place
        persistSelection()
    }

    /** Creates and selects an unsaved map point, later refined by reverse geocoding. */
    fun chooseMapPoint(point: tech.hawkon.pinshift.core.model.GeoPoint, name: String = "地图选点"): Place {
        val place = Place(
            id = UUID.randomUUID().toString(),
            name = name,
            address = "",
            point = point,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        choosePlace(place)
        return place
    }

    /** Updates the display name/address of a place without changing its id or time. */
    fun renamePlace(id: String, name: String, address: String) {
        val cleanName = name.trim().ifEmpty { "地图选点" }
        val cleanAddress = address.trim()
        val current = _selection.value
        if (current != null && current.id == id) {
            val updated = current.copy(name = cleanName, address = cleanAddress)
            _selection.value = updated
            persistSelection()
        }
        val history = _history.value
        if (history.places.any { it.id == id }) {
            val updated = history.copy(
                places = history.places.map {
                    if (it.id == id) it.copy(name = cleanName, address = cleanAddress) else it
                },
            )
            _history.value = updated
            persistHistory()
        }
    }

    fun clearSelection() {
        _selection.value = null
        selectionFile.delete()
    }

    /**
     * Remembers that a simulation installed system test providers, so a clean
     * removal can still be attempted after an unexpected process death.
     */
    fun setMockProviderCleanupPending(pending: Boolean) {
        prefs.edit { putBoolean(KEY_MOCK_CLEANUP_PENDING, pending) }
    }

    fun isMockProviderCleanupPending(): Boolean =
        prefs.getBoolean(KEY_MOCK_CLEANUP_PENDING, false)

    /** Selects a location for simulation without adding or changing a history row. */
    fun setSelection(place: Place) {
        _selection.value = place
        persistSelection()
    }

    /**
     * Records [place] after a simulation actually starts or moves to it.
     * Existing entries are not overwritten, so a transient random-offset
     * target never replaces the saved history coordinate.
     */
    fun recordSimulatedPlace(place: Place) {
        val now = System.currentTimeMillis()
        val updated = HistoryPolicy.normalize(
            HistoryPolicy.recordSimulatedPlace(
                _history.value,
                place,
                now,
            ),
            now,
            _settings.value.historyRetentionDays,
        )
        if (updated != _history.value) {
            _history.value = updated
            persistHistory()
        }
    }

    /** Re-applies the current retention policy immediately after it is changed. */
    fun pruneHistory() {
        val normalized = HistoryPolicy.normalize(
            _history.value,
            System.currentTimeMillis(),
            _settings.value.historyRetentionDays,
        )
        if (normalized != _history.value) {
            _history.value = normalized
            persistHistory()
        }
    }

    fun addSearch(keyword: String) {
        val now = System.currentTimeMillis()
        val updated = HistoryPolicy.normalize(
            HistoryPolicy.addSearch(_history.value, keyword, now),
            now,
            _settings.value.historyRetentionDays,
        )
        _history.value = updated
        persistHistory()
    }

    fun removePlace(id: String) {
        _history.value = HistoryPolicy.removePlace(_history.value, id)
        persistHistory()
        if (_selection.value?.id == id) clearSelection()
    }

    fun removeSearch(keyword: String) {
        _history.value = HistoryPolicy.removeSearch(_history.value, keyword)
        persistHistory()
    }

    fun setPlaceFavorite(id: String, favorite: Boolean) {
        _history.value = HistoryPolicy.setPlaceFavorite(_history.value, id, favorite)
        persistHistory()
    }

    fun setSearchFavorite(keyword: String, favorite: Boolean) {
        _history.value = HistoryPolicy.setSearchFavorite(_history.value, keyword, favorite)
        persistHistory()
    }

    fun clearPlaces() {
        _history.value = HistoryPolicy.clearPlaces(_history.value)
        persistHistory()
        val selected = _selection.value
        if (selected != null && _history.value.places.none { it.id == selected.id }) {
            clearSelection()
        }
    }

    fun clearSearches() {
        _history.value = HistoryPolicy.clearSearches(_history.value)
        persistHistory()
    }

    private fun readSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return try {
            SettingsPolicy.normalize(json.decodeFromString<AppSettings>(raw))
        } catch (_: Throwable) {
            AppSettings()
        }
    }

    private fun readHistory(): HistoryData {
        if (!historyFile.exists()) return HistoryData()
        return try {
            json.decodeFromString<HistoryData>(historyFile.readText())
        } catch (_: Throwable) {
            HistoryData()
        }
    }

    private fun readSelection(): Place? {
        if (!selectionFile.exists()) return null
        return try {
            json.decodeFromString<Place>(selectionFile.readText())
        } catch (_: Throwable) {
            null
        }
    }

    private fun persistHistory() {
        writeAtomically(historyFile, json.encodeToString(_history.value))
    }

    private fun persistSelection() {
        val current = _selection.value
        if (current == null) {
            selectionFile.delete()
        } else {
            writeAtomically(selectionFile, json.encodeToString(current))
        }
    }

    private fun writeAtomically(target: File, content: String) {
        try {
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(content)
            if (!temp.renameTo(target)) {
                target.writeText(content)
                temp.delete()
            }
        } catch (_: Throwable) {
            // Losing a history write must not crash the app. The next change
            // retries, and the in-memory state remains authoritative.
        }
    }

    private companion object {
        const val PREFS_NAME = "pinshift_settings"
        const val KEY_SETTINGS = "settings_json"
        const val KEY_MOCK_CLEANUP_PENDING = "mock_provider_cleanup_pending"
    }
}
