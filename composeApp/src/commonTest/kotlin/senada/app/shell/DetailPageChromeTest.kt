package senada.app.shell

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import senada.app.AppLanguage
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
            detailPageKind(AppDestination.Library, null, "pl", LibraryFilter.Playlists, playlistLoaded = true),
        )
        assertEquals(
            DetailPageKind.None,
            detailPageKind(AppDestination.Library, null, "pl", LibraryFilter.Playlists, playlistLoaded = false),
        )
        assertEquals(
            DetailPageKind.None,
            detailPageKind(AppDestination.Library, null, "pl", LibraryFilter.Favorites, playlistLoaded = false),
        )
        assertEquals(
            DetailPageKind.Favorites,
            detailPageKind(AppDestination.Library, null, null, LibraryFilter.Favorites, playlistLoaded = false),
        )
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Library, null, null, LibraryFilter.All))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Home, null, null, LibraryFilter.Favorites))
        assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Profile, null, "pl", LibraryFilter.All))

        assertTrue(DetailPageKind.Catalog.edgeToEdge)
        assertTrue(DetailPageKind.LibraryPlaylist.edgeToEdge)
        assertFalse(DetailPageKind.Favorites.edgeToEdge)
        assertFalse(DetailPageKind.None.edgeToEdge)
    }

    @Test
    fun heroAnchorResetClearsStaleTitleBottomAndTitle() {
        val anchor = DetailHeroAnchor()
        anchor.titleBottomPx = 920
        anchor.title = "Loaded Artist Name"
        anchor.reset()
        assertEquals(0, anchor.titleBottomPx)
        assertEquals(null, anchor.title)
    }

    @Test
    fun detailBarTitlePrefersPublishedHeroTitleOverRouteLabel() {
        val route = CatalogRoute.Artist(id = "uc1", name = "Short Route")
        assertEquals(
            "Loaded Full Artist Name",
            detailBarTitle(
                kind = DetailPageKind.Catalog,
                catalogRoute = route,
                openedPlaylist = null,
                playlists = emptyList(),
                openedPlaylistId = null,
                language = AppLanguage.English,
                heroTitle = "Loaded Full Artist Name",
            ),
        )
        assertEquals(
            "Short Route",
            detailBarTitle(
                kind = DetailPageKind.Catalog,
                catalogRoute = route,
                openedPlaylist = null,
                playlists = emptyList(),
                openedPlaylistId = null,
                language = AppLanguage.English,
                heroTitle = "  ",
            ),
        )
        assertEquals(
            "",
            detailBarTitle(
                kind = DetailPageKind.Favorites,
                catalogRoute = null,
                openedPlaylist = null,
                playlists = emptyList(),
                openedPlaylistId = null,
                language = AppLanguage.English,
                heroTitle = "Favorites",
            ),
        )
    }

    @Test
    fun titleBarScrimHoldsAlphaThroughBarAndFadesOverNext24Dp() {
        assertEquals(80.dp, detailTitleBarScrimHeight(0.dp))
        assertEquals(120.dp, detailTitleBarScrimHeight(40.dp))
        assertEquals(80.dp, detailTitleBarScrimHeight((-10).dp))

        val zeroInset = detailTitleBarScrimStops(0.dp)
        assertEquals(3, zeroInset.size)
        assertEquals(0f, zeroInset[0].first, 0.001f)
        assertEquals(0.92f, zeroInset[0].second, 0.001f)
        assertEquals(56f / 80f, zeroInset[1].first, 0.001f)
        assertEquals(0.92f, zeroInset[1].second, 0.001f)
        assertEquals(1f, zeroInset[2].first, 0.001f)
        assertEquals(0f, zeroInset[2].second, 0.001f)

        val tallInset = detailTitleBarScrimStops(40.dp)
        assertEquals(96f / 120f, tallInset[1].first, 0.001f)
        assertEquals(0.92f, tallInset[1].second, 0.001f)
        assertEquals(0f, tallInset[2].second, 0.001f)
    }
}
