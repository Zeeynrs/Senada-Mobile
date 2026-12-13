package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryRulesTest {
    @Test
    fun primaryChipsAreAllPlaylistsArtists() {
        assertEquals(
            listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists),
            primaryChips(),
        )
    }

    @Test
    fun shortcutPagesAreTheFourShortcuts() {
        assertFalse(LibraryFilter.All.isShortcutPage())
        assertFalse(LibraryFilter.Playlists.isShortcutPage())
        assertFalse(LibraryFilter.Artists.isShortcutPage())
        assertTrue(LibraryFilter.Favorites.isShortcutPage())
        assertTrue(LibraryFilter.Offline.isShortcutPage())
        assertTrue(LibraryFilter.History.isShortcutPage())
        assertTrue(LibraryFilter.Imported.isShortcutPage())
    }

    @Test
    fun visibleChipsStayThreeOnPrimaryViews() {
        val expected = listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists)
        assertEquals(expected, visibleChips(LibraryFilter.All))
        assertEquals(expected, visibleChips(LibraryFilter.Playlists))
        assertEquals(expected, visibleChips(LibraryFilter.Artists))
    }

    @Test
    fun visibleChipsAddShortcutPage() {
        assertEquals(
            listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists, LibraryFilter.Favorites),
            visibleChips(LibraryFilter.Favorites),
        )
        assertEquals(
            listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists, LibraryFilter.Offline),
            visibleChips(LibraryFilter.Offline),
        )
        assertEquals(
            listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists, LibraryFilter.History),
            visibleChips(LibraryFilter.History),
        )
        assertEquals(
            listOf(LibraryFilter.All, LibraryFilter.Playlists, LibraryFilter.Artists, LibraryFilter.Imported),
            visibleChips(LibraryFilter.Imported),
        )
    }

    @Test
    fun backGoesToAllFromEveryOtherView() {
        for (filter in LibraryFilter.entries) {
            if (filter == LibraryFilter.All) continue
            assertEquals(LibraryFilter.All, libraryBackTarget(filter), "back target for $filter")
        }
    }

    @Test
    fun backIsNullOnAll() {
        assertNull(libraryBackTarget(LibraryFilter.All))
    }

    @Test
    fun shelfItemsCapsAtTwelve() {
        val items = (1..20).toList()
        assertEquals((1..12).toList(), shelfItems(items))
    }

    @Test
    fun shelfItemsKeepsShortListAndEmptyEmpty() {
        assertEquals(listOf(1, 2, 3), shelfItems(listOf(1, 2, 3)))
        assertEquals(emptyList<Int>(), shelfItems(emptyList()))
    }
}
