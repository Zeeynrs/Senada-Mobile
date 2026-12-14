package senada.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import senada.app.coverPreviewTracks
import senada.model.Track

class CoverPreviewTest {
    private fun track(id: String) = Track(id = id, title = "Song $id", artists = listOf("Artist"), source = "demo")

    @Test
    fun coverPreviewTakesThreeDistinct() {
        val history = listOf("a", "b", "a", "c", "d").map(::track)
        assertEquals(listOf("a", "b", "c"), coverPreviewTracks(history).map { it.id })
    }

    @Test
    fun coverPreviewEmptyHistory() {
        assertEquals(emptyList(), coverPreviewTracks(emptyList()))
    }
}
