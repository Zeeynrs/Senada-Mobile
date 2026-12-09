package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import senada.catalog.HomeFeed
import senada.catalog.MoodChip

class SearchMoodsTest {
    @Test
    fun searchMoodsEmptyWithoutFeed() {
        assertEquals(emptyList(), searchMoodChips(HomeShelvesUiState()))
        assertEquals(emptyList(), searchMoodChips(HomeShelvesUiState(deferredByDataSaver = true)))
    }

    @Test
    fun searchMoodsDropBlankChips() {
        val valid1 = MoodChip("Santai", "FEmusic_moods_and_genres_category", "params_chill")
        val valid2 = MoodChip("Fokus", "FEmusic_moods_and_genres_category", null)
        val feed = HomeFeed(
            shelves = emptyList(),
            moods = listOf(
                valid1,
                MoodChip("   ", "FEmusic_moods_and_genres_category", "p1"),
                MoodChip("Energi", "   ", "p2"),
                valid2,
            ),
        )

        assertEquals(listOf(valid1, valid2), searchMoodChips(HomeShelvesUiState(feed = feed)))
    }
}
