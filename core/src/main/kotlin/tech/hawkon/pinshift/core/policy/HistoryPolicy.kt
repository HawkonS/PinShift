package tech.hawkon.pinshift.core.policy

import tech.hawkon.pinshift.core.model.HistoryData
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.core.model.SearchEntry

/** Pure history rules shared by persistence and tests. */
object HistoryPolicy {
    const val MAX_PLACES = 100
    const val MAX_SEARCHES = 30
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val placeOrder = compareByDescending<Place> { it.favorite }
        .thenByDescending { it.createdAtEpochMs }
    private val searchOrder = compareByDescending<SearchEntry> { it.favorite }
        .thenByDescending { it.usedAtEpochMs }

    fun normalize(
        data: HistoryData,
        nowEpochMs: Long,
        retentionDays: Int,
        maxPlaces: Int = MAX_PLACES,
        maxSearches: Int = MAX_SEARCHES,
    ): HistoryData {
        val cutoff = nowEpochMs - retentionDays.coerceAtLeast(1) * DAY_MS
        val places = retainPlaces(data.places, cutoff, maxPlaces)
        val searches = retainSearches(data.searches, cutoff, maxSearches)
        return HistoryData(places = places, searches = searches)
    }

    fun upsertPlace(data: HistoryData, place: Place, maxPlaces: Int = MAX_PLACES): HistoryData {
        // Re-selecting a favorite must not silently clear its favorite flag.
        val storedPlace = if (data.places.firstOrNull { it.id == place.id }?.favorite == true) {
            place.copy(favorite = true)
        } else {
            place
        }
        return data.copy(
            places = retainPlaces(
                listOf(storedPlace) + data.places.filterNot { it.id == place.id },
                cutoff = null,
                maxOrdinary = maxPlaces,
            ),
        )
    }

    /**
     * Adds [place] after it has actually been simulated, timestamped with the
     * simulation time. An existing entry keeps its stored snapshot, so a
     * transient random-offset selection cannot overwrite the saved point.
     */
    fun recordSimulatedPlace(
        data: HistoryData,
        place: Place,
        nowEpochMs: Long,
        maxPlaces: Int = MAX_PLACES,
    ): HistoryData {
        if (data.places.any { it.id == place.id }) return data
        return upsertPlace(
            data,
            place.copy(createdAtEpochMs = nowEpochMs),
            maxPlaces,
        )
    }

    fun addSearch(
        data: HistoryData,
        keyword: String,
        nowEpochMs: Long,
        maxSearches: Int = MAX_SEARCHES,
    ): HistoryData {
        val normalized = keyword.trim()
        if (normalized.isEmpty()) return data
        val favorite = data.searches.firstOrNull {
            it.keyword.equals(normalized, ignoreCase = true)
        }?.favorite == true
        val entry = SearchEntry(normalized, nowEpochMs, favorite = favorite)
        return data.copy(
            searches = retainSearches(
                listOf(entry) + data.searches.filterNot {
                    it.keyword.equals(normalized, ignoreCase = true)
                },
                cutoff = null,
                maxOrdinary = maxSearches,
            ),
        )
    }

    fun removePlace(data: HistoryData, id: String): HistoryData =
        data.copy(places = data.places.filterNot { it.id == id })

    fun removeSearch(data: HistoryData, keyword: String): HistoryData =
        data.copy(searches = data.searches.filterNot { it.keyword == keyword })

    fun setPlaceFavorite(data: HistoryData, id: String, favorite: Boolean): HistoryData =
        data.copy(
            places = data.places
                .map { if (it.id == id) it.copy(favorite = favorite) else it }
                .sortedWith(placeOrder),
        )

    fun setSearchFavorite(data: HistoryData, keyword: String, favorite: Boolean): HistoryData =
        data.copy(
            searches = data.searches
                .map { if (it.keyword == keyword) it.copy(favorite = favorite) else it }
                .sortedWith(searchOrder),
        )

    fun clearPlaces(data: HistoryData): HistoryData =
        data.copy(places = data.places.filter { it.favorite })

    fun clearSearches(data: HistoryData): HistoryData =
        data.copy(searches = data.searches.filter { it.favorite })

    /**
     * Favorites are kept until manually removed or un-favorited: neither the
     * retention window nor the ordinary-entry cap may drop them. Only the
     * non-favorite entries are trimmed.
     */
    private fun retainPlaces(
        places: List<Place>,
        cutoff: Long?,
        maxOrdinary: Int,
    ): List<Place> {
        val ordered = places.sortedWith(placeOrder).distinctBy { it.id }
        val favorites = ordered.filter { it.favorite }
        val ordinary = ordered.asSequence()
            .filter { place ->
                !place.favorite && (cutoff == null || place.createdAtEpochMs >= cutoff)
            }
            .take(maxOrdinary.coerceAtLeast(0))
            .toList()
        return favorites + ordinary
    }

    private fun retainSearches(
        searches: List<SearchEntry>,
        cutoff: Long?,
        maxOrdinary: Int,
    ): List<SearchEntry> {
        val ordered = searches.sortedWith(searchOrder).distinctBy { it.keyword.lowercase() }
        val favorites = ordered.filter { it.favorite }
        val ordinary = ordered.asSequence()
            .filter { entry ->
                !entry.favorite && (cutoff == null || entry.usedAtEpochMs >= cutoff)
            }
            .take(maxOrdinary.coerceAtLeast(0))
            .toList()
        return favorites + ordinary
    }
}
