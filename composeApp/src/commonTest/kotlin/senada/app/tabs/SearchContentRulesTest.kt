package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchContentRulesTest {
    @Test
    fun emptyUnfocusedIsBrowse() {
        assertEquals(
            SearchContent.Browse,
            searchContent(query = "", focused = false, hasHistory = true),
        )
        assertEquals(
            SearchContent.Browse,
            searchContent(query = "", focused = false, hasHistory = false),
        )
    }

    @Test
    fun focusedWithHistoryIsHistory() {
        assertEquals(
            SearchContent.History,
            searchContent(query = "", focused = true, hasHistory = true),
        )
    }

    @Test
    fun focusedWithoutHistoryShowsBrowse() {
        assertEquals(
            SearchContent.Browse,
            searchContent(query = "", focused = true, hasHistory = false),
        )
    }

    @Test
    fun textIsResults() {
        assertEquals(
            SearchContent.Results,
            searchContent(query = "tulus", focused = true, hasHistory = true),
        )
        assertEquals(
            SearchContent.Results,
            searchContent(query = "tulus", focused = false, hasHistory = false),
        )
    }

    @Test
    fun blankQueryIsNotResults() {
        assertEquals(
            SearchContent.History,
            searchContent(query = "   ", focused = true, hasHistory = true),
        )
        assertEquals(
            SearchContent.Browse,
            searchContent(query = "   ", focused = true, hasHistory = false),
        )
        assertEquals(
            SearchContent.Browse,
            searchContent(query = "   ", focused = false, hasHistory = true),
        )
    }

    @Test
    fun lyricsFilterWithEmptyFieldShowsLyricsPrompt() {
        assertEquals(
            SearchContent.LyricsPrompt,
            searchContent(query = "", focused = false, hasHistory = false, filter = SearchFilter.Lyrics),
        )
        assertEquals(
            SearchContent.LyricsPrompt,
            searchContent(query = "", focused = false, hasHistory = true, filter = SearchFilter.Lyrics),
        )
        assertEquals(
            SearchContent.LyricsPrompt,
            searchContent(query = "", focused = true, hasHistory = true, filter = SearchFilter.Lyrics),
        )
        assertEquals(
            SearchContent.LyricsPrompt,
            searchContent(query = "   ", focused = true, hasHistory = true, filter = SearchFilter.Lyrics),
        )
        assertEquals(
            SearchContent.Results,
            searchContent(query = "hati-hati di jalan", focused = true, hasHistory = true, filter = SearchFilter.Lyrics),
        )
        assertEquals(
            SearchContent.Results,
            searchContent(query = "hati-hati di jalan", focused = false, hasHistory = false, filter = SearchFilter.Lyrics),
        )
    }

    @Test
    fun moodsCapAtEightUntilExpanded() {
        val twelve = (1..12).map { "Mood $it" }
        assertEquals(8, visibleMoods(twelve, expanded = false).size)
        assertEquals(twelve.take(8), visibleMoods(twelve, expanded = false))
        assertEquals(12, visibleMoods(twelve, expanded = true).size)
        assertEquals(twelve, visibleMoods(twelve, expanded = true))

        val five = (1..5).map { "Mood $it" }
        assertEquals(5, visibleMoods(five, expanded = false).size)
        assertEquals(five, visibleMoods(five, expanded = false))
    }

    @Test
    fun moodColourIsStableAndInRange() {
        assertEquals(0, moodPaletteIndex(""))
        val chillIndex = moodPaletteIndex("Santai")
        assertTrue(chillIndex in 0..5)
        assertEquals(chillIndex, moodPaletteIndex("Santai"))

        val indices = (1..200).map { i -> moodPaletteIndex("Mood & Genre #$i") }
        assertTrue(indices.all { it in 0..5 }, "All mood palette indices must be in 0..5")
        // Sanity check that different names don't collapse to a single bucket.
        assertTrue(indices.toSet().size > 1)
    }
}
