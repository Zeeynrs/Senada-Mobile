package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import senada.app.PlaylistCover
import senada.library.PlaylistSummary

class LibraryShelvesTest {
    @Test
    fun primaryArtworkUrlMatchesCoverKind() {
        assertNull(PlaylistCover.Placeholder.primaryArtworkUrl())
        assertEquals(
            "https://art.example/single.jpg",
            PlaylistCover.Single("https://art.example/single.jpg").primaryArtworkUrl(),
        )
        assertEquals(
            "https://art.example/1.jpg",
            PlaylistCover.Mosaic(
                listOf(
                    "https://art.example/1.jpg",
                    "https://art.example/2.jpg",
                    "https://art.example/3.jpg",
                    "https://art.example/4.jpg",
                ),
            ).primaryArtworkUrl(),
        )
    }

    @Test
    fun playlistShelfItemsCapsAtTwelveAndResolvesCovers() {
        val playlists = (1..15).map { index ->
            PlaylistSummary(
                id = "pl-$index",
                name = "Mix $index",
                description = "",
                createdAtMs = index.toLong(),
                trackCount = index,
            )
        }
        val covers = mapOf(
            "pl-1" to listOf("https://art.example/1.jpg"),
            "pl-2" to listOf(
                "https://art.example/a.jpg",
                "https://art.example/b.jpg",
                "https://art.example/c.jpg",
                "https://art.example/d.jpg",
            ),
            "pl-15" to listOf("https://art.example/unused.jpg"),
        )

        val shelf = playlistShelfItems(playlists, covers)

        assertEquals(LIBRARY_SHELF_LIMIT, shelf.items.size)
        assertEquals((1..12).map { "pl-$it" }, shelf.items.map { it.playlist.id })
        assertEquals(PlaylistCover.Single("https://art.example/1.jpg"), shelf.items[0].cover)
        assertEquals(
            PlaylistCover.Mosaic(
                listOf(
                    "https://art.example/a.jpg",
                    "https://art.example/b.jpg",
                    "https://art.example/c.jpg",
                    "https://art.example/d.jpg",
                ),
            ),
            shelf.items[1].cover,
        )
        assertEquals(PlaylistCover.Placeholder, shelf.items[2].cover)
    }
}
