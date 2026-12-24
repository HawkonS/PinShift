package tech.hawkon.pinshift.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.hawkon.pinshift.core.model.GeoPoint
import tech.hawkon.pinshift.core.model.HistoryData
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.core.model.SearchEntry

class HistoryPolicyTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val origin = GeoPoint(39.9042, 116.4074)

    private fun place(id: String, ageDays: Long, favorite: Boolean = false) = Place(
        id = id,
        name = "Place $id",
        point = origin,
        createdAtEpochMs = now - ageDays * day,
        favorite = favorite,
    )

    @Test
    fun `normalize drops entries older than retention window`() {
        val data = HistoryData(
            places = listOf(place("new", 1), place("edge", 7), place("old", 8)),
            searches = listOf(
                SearchEntry("fresh", now - day),
                SearchEntry("stale", now - 30 * day),
            ),
        )
        val normalized = HistoryPolicy.normalize(data, now, retentionDays = 7)
        assertEquals(listOf("new", "edge"), normalized.places.map { it.id })
        assertEquals(listOf("fresh"), normalized.searches.map { it.keyword })
    }

    @Test
    fun `normalize sorts newest first and limits counts`() {
        val places = (0..5).map { place("p$it", it.toLong()) }
        val searches = (0..5).map { SearchEntry("s$it", now - it * 1000L) }
        val normalized = HistoryPolicy.normalize(
            HistoryData(places = places.shuffled(), searches = searches.shuffled()),
            now,
            retentionDays = 7,
            maxPlaces = 3,
            maxSearches = 2,
        )
        assertEquals(listOf("p0", "p1", "p2"), normalized.places.map { it.id })
        assertEquals(listOf("s0", "s1"), normalized.searches.map { it.keyword })
    }

    @Test
    fun `upsert replaces the same id and moves it to the front`() {
        val first = place("a", 2)
        val second = place("b", 1)
        val data = HistoryPolicy.upsertPlace(HistoryData(places = listOf(first, second)), first.copy(name = "Renamed", createdAtEpochMs = now))
        assertEquals(listOf("a", "b"), data.places.map { it.id })
        assertEquals("Renamed", data.places.first().name)
        assertEquals(2, data.places.size)
        assertTrue(HistoryPolicy.upsertPlace(data, place("c", 0), maxPlaces = 2).places.size == 2)
    }

    @Test
    fun `recording a simulated place adds it with the simulation timestamp`() {
        val selected = place("selected", ageDays = 3)
        val updated = HistoryPolicy.recordSimulatedPlace(HistoryData(), selected, now)

        assertEquals(listOf("selected"), updated.places.map { it.id })
        assertEquals(now, updated.places.single().createdAtEpochMs)
    }

    @Test
    fun `recording an existing history place keeps its saved snapshot`() {
        val saved = place("saved", ageDays = 2, favorite = true)
        val data = HistoryData(places = listOf(saved))
        val offsetSelection = saved.copy(
            point = GeoPoint(saved.point.latitude + 0.001, saved.point.longitude + 0.001),
            favorite = false,
        )

        assertEquals(data, HistoryPolicy.recordSimulatedPlace(data, offsetSelection, now))
    }

    @Test
    fun `favorites are pinned above newer ordinary records`() {
        val data = HistoryData(
            places = listOf(
                place("new", 0),
                place("old", 2),
                place("favorite", 3, favorite = true),
            ),
            searches = listOf(
                SearchEntry("new", now),
                SearchEntry("old", now - 2 * day),
                SearchEntry("favorite", now - 3 * day, favorite = true),
            ),
        )
        val normalized = HistoryPolicy.normalize(data, now, retentionDays = 7)
        assertEquals(listOf("favorite", "new", "old"), normalized.places.map { it.id })
        assertEquals(listOf("favorite", "new", "old"), normalized.searches.map { it.keyword })
    }

    @Test
    fun `favorites never expire and are not dropped by count limits`() {
        val data = HistoryData(
            places = listOf(
                place("new", 0),
                place("old", 3),
                place("favorite-newer", 30, favorite = true),
                place("favorite-old", 365, favorite = true),
            ),
            searches = listOf(
                SearchEntry("new", now),
                SearchEntry("old", now - 3 * day),
                SearchEntry("favorite-newer", now - 30 * day, favorite = true),
                SearchEntry("favorite-old", now - 365 * day, favorite = true),
            ),
        )
        val normalized = HistoryPolicy.normalize(
            data,
            now,
            retentionDays = 7,
            maxPlaces = 1,
            maxSearches = 1,
        )

        assertEquals(
            listOf("favorite-newer", "favorite-old", "new"),
            normalized.places.map { it.id },
        )
        assertEquals(
            listOf("favorite-newer", "favorite-old", "new"),
            normalized.searches.map { it.keyword },
        )
    }

    @Test
    fun `upsert and addSearch keep favorites beyond the ordinary entry limits`() {
        val data = HistoryData(
            places = listOf(
                place("favorite-a", 100, favorite = true),
                place("favorite-b", 200, favorite = true),
                place("ordinary", 1),
            ),
            searches = listOf(
                SearchEntry("favorite-a", now - 100 * day, favorite = true),
                SearchEntry("favorite-b", now - 200 * day, favorite = true),
                SearchEntry("ordinary", now - day),
            ),
        )

        val updated = HistoryPolicy.upsertPlace(data, place("new", 0), maxPlaces = 1)
        assertEquals(
            listOf("favorite-a", "favorite-b", "new"),
            updated.places.map { it.id },
        )

        val searched = HistoryPolicy.addSearch(updated, "new", now, maxSearches = 1)
        assertEquals(
            listOf("favorite-a", "favorite-b", "new"),
            searched.searches.map { it.keyword },
        )
    }

    @Test
    fun `toggling favorite pins and unpins by original timestamp`() {
        val data = HistoryData(
            places = listOf(place("new", 0), place("old", 2)),
            searches = listOf(
                SearchEntry("new", now),
                SearchEntry("old", now - 2 * day),
            ),
        )

        val pinnedPlaces = HistoryPolicy.setPlaceFavorite(data, "old", true)
        assertEquals(listOf("old", "new"), pinnedPlaces.places.map { it.id })
        assertTrue(pinnedPlaces.places.first().favorite)
        assertEquals(
            listOf("new", "old"),
            HistoryPolicy.setPlaceFavorite(pinnedPlaces, "old", false).places.map { it.id },
        )

        val pinnedSearches = HistoryPolicy.setSearchFavorite(data, "old", true)
        assertEquals(listOf("old", "new"), pinnedSearches.searches.map { it.keyword })
        assertTrue(pinnedSearches.searches.first().favorite)
        assertEquals(
            listOf("new", "old"),
            HistoryPolicy.setSearchFavorite(pinnedSearches, "old", false).searches.map { it.keyword },
        )
    }

    @Test
    fun `upsert and addSearch do not drop an existing favorite flag`() {
        val favoritePlace = place("a", 0, favorite = true)
        val data = HistoryData(
            places = listOf(favoritePlace),
            searches = listOf(SearchEntry("Beijing", now - 1000, favorite = true)),
        )

        val updated = HistoryPolicy.upsertPlace(
            data,
            favoritePlace.copy(name = "Renamed", createdAtEpochMs = now, favorite = false),
        )
        assertTrue(updated.places.single().favorite)
        assertEquals("Renamed", updated.places.single().name)

        val searched = HistoryPolicy.addSearch(updated, "beijing", now)
        assertTrue(searched.searches.single().favorite)
        assertEquals("beijing", searched.searches.single().keyword)
    }

    @Test
    fun `search history deduplicates ignoring case and ignores blank input`() {
        var data = HistoryPolicy.addSearch(HistoryData(), "  Beijing ", now - 1000)
        data = HistoryPolicy.addSearch(data, "beijing", now)
        assertEquals(1, data.searches.size)
        assertEquals("beijing", data.searches.first().keyword)
        assertEquals(now, data.searches.first().usedAtEpochMs)
        assertEquals(data, HistoryPolicy.addSearch(data, "   ", now))
    }

    @Test
    fun `remove and clear operations only touch their own lists`() {
        val data = HistoryData(
            places = listOf(place("a", 0), place("b", 1, favorite = true)),
            searches = listOf(
                SearchEntry("x", now, favorite = true),
                SearchEntry("y", now - 1),
            ),
        )
        assertEquals(listOf("b"), HistoryPolicy.removePlace(data, "a").places.map { it.id })
        assertEquals(listOf("y"), HistoryPolicy.removeSearch(data, "x").searches.map { it.keyword })
        val clearedPlaces = HistoryPolicy.clearPlaces(data)
        assertEquals(listOf("b"), clearedPlaces.places.map { it.id })
        assertTrue(clearedPlaces.places.single().favorite)
        assertEquals(2, clearedPlaces.searches.size)
        val clearedSearches = HistoryPolicy.clearSearches(data)
        assertEquals(listOf("x"), clearedSearches.searches.map { it.keyword })
        assertTrue(clearedSearches.searches.single().favorite)
        assertEquals(2, clearedSearches.places.size)
    }
}
