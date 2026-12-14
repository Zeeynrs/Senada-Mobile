package senada.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.lyrics.LyricsAppearance
import senada.lyrics.lyricsPreviewSummary

class LyricsPreviewTest {
    @Test
    fun lyricsSummaryNamesSizeFontAlignment() = runTest {
        AppStrings.ensureLoadedAsync()
        val appearance = LyricsAppearance()
        val language = AppLanguage.Indonesian
        val expected = "Pratinjau: ukuran ${appearance.size.label(language)}, " +
            "${appearance.font.label(language)}, rata ${appearance.alignment.label(language).lowercase()}"
        assertEquals(expected, lyricsPreviewSummary(appearance, language))
    }
}
