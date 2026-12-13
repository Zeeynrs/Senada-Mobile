package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import senada.app.PlaylistCover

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
}
