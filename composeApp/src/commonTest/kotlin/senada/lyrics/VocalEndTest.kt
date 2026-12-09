package senada.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VocalEndTest {
    private fun word(start: Long, duration: Long) = LyricWord(start, duration, "la")

    @Test
    fun wordTimingWinsWhenItEndsLaterThanTheLine() {
        val line = LyricLine(
            10_000L, "la la", words = listOf(word(10_000L, 500L), word(10_600L, 900L)), endMs = 11_000L,
        )
        assertEquals(11_500L, vocalEndMs(LyricsDocument.Synced(listOf(line)), 0))
    }

    @Test
    fun lineEndIsUsedWithoutWords() {
        val line = LyricLine(10_000L, "la", endMs = 11_000L)
        assertEquals(11_000L, vocalEndMs(LyricsDocument.Synced(listOf(line)), 0))
    }

    @Test
    fun aLineWithoutAnEndIsEstimated() {
        val line = LyricLine(50_000L, "la")
        assertEquals(56_000L, vocalEndMs(LyricsDocument.Synced(listOf(line)), 0))
    }

    @Test
    fun backingVocalsThatEndLaterCount() {
        val background = LyricLine(10_500L, "oh", endMs = 13_000L)
        val line = LyricLine(10_000L, "la", endMs = 11_000L, background = background)
        assertEquals(13_000L, vocalEndMs(LyricsDocument.Synced(listOf(line)), 0))
    }

    @Test
    fun trailingBlankLinesAreIgnored() {
        val lines = listOf(LyricLine(10_000L, "la", endMs = 11_000L), LyricLine(12_000L, "  "))
        assertEquals(11_000L, vocalEndMs(LyricsDocument.Synced(lines), 0))
    }

    @Test
    fun theLyricsOffsetShiftsTheEndLikeTheLyricsScreen() {
        val document = LyricsDocument.Synced(listOf(LyricLine(10_000L, "la", endMs = 11_000L)))
        assertEquals(10_500L, vocalEndMs(document, 500))
        assertEquals(11_500L, vocalEndMs(document, -500))
    }

    @Test
    fun documentsWithoutTimingHaveNoEnd() {
        assertNull(vocalEndMs(LyricsDocument.Plain(listOf("la")), 0))
        assertNull(vocalEndMs(LyricsDocument.Instrumental, 0))
        assertNull(vocalEndMs(LyricsDocument.Unavailable, 0))
        assertNull(vocalEndMs(LyricsDocument.Synced(emptyList()), 0))
    }
}
