package senada.app.shell

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import senada.app.tabs.LibraryFilter
import senada.catalog.dailymix.DailyMix

class DetailPageChromeTest {
    @Test
    fun detailPageKindCoversEveryPage() {
        val album = CatalogRoute.Album(id = "a", title = "T")
        val dailyMix = CatalogRoute.DailyMix(
            DailyMix(
                date = LocalDate(2026, 12, 13),
                titleNumber = 1,
                artists = listOf("Nadira"),
                artworkUrl = null,
                tracks = emptyList(),
            ),
        )
        val mood = CatalogRoute.Mood(id = "m", title = "Chill")

        assertEquals(DetailPageKind.Catalog, detailPageKind(AppDestination.Home, album, null, LibraryFilter.All))
        assertEquals(
            DetailPageKind.Catalog,
            detailPageKind(AppDestination.Library, CatalogRoute.Artist(id = "x", name = "N"), "pl", LibraryFilter.Favorites),
        )
        assertEquals(
            DetailPageKind.Catalog,
            detailPageKind(AppDestination.Search, CatalogRoute.Playlist(id = "p", title = "P"), null, LibraryFilter.All),
        )
        assertEquals(DetailPageKind.Catalog, detailPageKind(AppDestination.Home, dailyMix, null, LibraryFilter.All))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Search, mood, null, LibraryFilter.All))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Library, mood, "pl", LibraryFilter.Favorites))
        assertEquals(
            DetailPageKind.LibraryPlaylist,
            detailPageKind(AppDestination.Library, null, "pl", LibraryFilter.Playlists),
        )
        assertEquals(
            DetailPageKind.Favorites,
            detailPageKind(AppDestination.Library, null, null, LibraryFilter.Favorites),
        )
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Library, null, null, LibraryFilter.All))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Home, null, null, LibraryFilter.Favorites))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Profile, null, "pl", LibraryFilter.All))

        assertTrue(DetailPageKind.Catalog.edgeToEdge)
        assertTrue(DetailPageKind.LibraryPlaylist.edgeToEdge)
        assertFalse(DetailPageKind.Favorites.edgeToEdge)
        assertFalse(DetailPageKind.None.edgeToEdge)
    }
}
