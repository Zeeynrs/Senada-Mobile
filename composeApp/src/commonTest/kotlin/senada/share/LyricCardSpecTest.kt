package senada.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import senada.lyrics.LyricLine
import senada.lyrics.LyricsDocument
import senada.lyrics.lyricSeekPositionMs
import senada.model.Track

class LyricCardSpecTest {
    private val track = Track("a", "Selepas Hujan", listOf("Senada", "Teman"), artworkUrl = "https://x/a.jpg", source = "ytmusic")

    /** Dokumen sinkron dari pasangan `startMs to endMs?`, berteks "line N" dan tanpa waktu per kata. */
    private fun synced(vararg lines: Pair<Int, Int?>) = LyricsDocument.Synced(
        lines.mapIndexed { index, (start, end) -> LyricLine(start.toLong(), "line $index", endMs = end?.toLong()) },
    )

    @Test
    fun tapExtendsToContiguousRange() {
        assertEquals(LineSelection(5, 5, 7), startSelection(5).tap(7))
        assertEquals(LineSelection(5, 3, 5), startSelection(5).tap(3))
    }

    @Test
    fun tapBeyondFourKeepsTappedLineAndThreeTowardAnchor() {
        assertEquals(LineSelection(2, 6, 9), startSelection(2).tap(9))
        assertEquals(LineSelection(9, 2, 5), startSelection(9).tap(2))
    }

    @Test
    fun tapOnEdgeShrinksAndOnLastLineCloses() {
        assertEquals(LineSelection(5, 5, 6), LineSelection(5, 5, 7).tap(7))
        assertEquals(LineSelection(5, 6, 7), LineSelection(5, 5, 7).tap(5))
        assertNull(startSelection(5).tap(5))
    }

    @Test
    fun selectionSizeAndContains() {
        val selection = LineSelection(3, 3, 6)
        assertEquals(4, selection.size)
        assertTrue(4 in selection)
        assertFalse(7 in selection)
        assertFalse(2 in selection)
    }

    @Test
    fun clipPadsAndCapsAtFifteenSeconds() {
        // baris 10s–14s, 14s–30s: dipilih keduanya
        val spec = lyricCardSpec(track, synced(10_000 to 14_000, 14_000 to 30_000), LineSelection(0, 0, 1))!!
        assertEquals(9_500L, spec.clipStartMs)
        assertEquals(24_500L, spec.clipEndMs)
        assertEquals(MAX_CLIP_MS, spec.durationMs)
    }

    @Test
    fun clipPadsBothEndsWhenShort() {
        val spec = lyricCardSpec(track, synced(10_000 to 14_000, 14_000 to 18_000), LineSelection(0, 0, 1))!!
        assertEquals(9_500L, spec.clipStartMs)
        assertEquals(18_500L, spec.clipEndMs)
        assertEquals(9_000L, spec.durationMs)
    }

    @Test
    fun lastLineWithoutEndUsesFallback() {
        val spec = lyricCardSpec(track, synced(10_000 to null), LineSelection(0, 0, 0))!!
        assertEquals(15_000L, spec.lines.single().endMs)
        assertEquals(15_500L, spec.clipEndMs) // 10_000 + 5_000 + 500
    }

    @Test
    fun lineEndingAtOrBeforeItsStartUsesFallback() {
        val spec = lyricCardSpec(track, synced(10_000 to 10_000), LineSelection(0, 0, 0))!!
        assertEquals(15_000L, spec.lines.single().endMs)
    }

    @Test
    fun lineWithoutEndUsesNextLineStart() {
        val spec = lyricCardSpec(track, synced(10_000 to null, 12_500 to null), LineSelection(0, 0, 0))!!
        assertEquals(12_500L, spec.lines.single().endMs)
        assertEquals(13_000L, spec.clipEndMs)
    }

    @Test
    fun clipStartNeverNegative() {
        val spec = lyricCardSpec(track, synced(200 to 3_000), LineSelection(0, 0, 0))!!
        assertEquals(0L, spec.clipStartMs)
        assertEquals(3_500L, spec.clipEndMs)
    }

    @Test
    fun contextLinesAreNeighbours() {
        val document = synced(0 to 1_000, 1_000 to 2_000, 2_000 to 3_000, 3_000 to 4_000)
        val middle = lyricCardSpec(track, document, LineSelection(1, 1, 2))!!
        assertEquals("line 0", middle.before)
        assertEquals(listOf("line 1", "line 2"), middle.lines.map { it.text })
        assertEquals("line 3", middle.after)

        val edges = lyricCardSpec(track, document, LineSelection(0, 0, 3))!!
        assertNull(edges.before)
        assertNull(edges.after)
    }

    @Test
    fun trackDetailsAreCopied() {
        val spec = lyricCardSpec(track, synced(0 to 1_000), LineSelection(0, 0, 0))!!
        assertEquals("Selepas Hujan", spec.title)
        assertEquals("Senada, Teman", spec.artists)
        assertEquals("https://x/a.jpg", spec.artworkUrl)
    }

    @Test
    fun syncedLinesHaveTimingAndVideo() {
        val spec = lyricCardSpec(track, synced(10_000 to 14_000), LineSelection(0, 0, 0))!!
        assertTrue(spec.videoAvailable)
        val timing = assertNotNull(spec.lines.single().timing)
        // Tanpa waktu per kata, baris menyala per baris.
        assertTrue(timing.isEstimated)
    }

    @Test
    fun plainLyricsHaveNoVideoAndNoTiming() {
        val spec = lyricCardSpec(track, LyricsDocument.Plain(listOf("a", "b")), LineSelection(0, 0, 1))!!
        assertFalse(spec.videoAvailable)
        assertTrue(spec.lines.all { it.timing == null })
        assertEquals(listOf("a", "b"), spec.lines.map { it.text })
        assertEquals(0L, spec.clipStartMs)
        assertEquals(0L, spec.clipEndMs)
        assertEquals(0L, spec.imageTimeMs())
    }

    @Test
    fun instrumentalAndUnavailableGiveNull() {
        assertNull(lyricCardSpec(track, LyricsDocument.Instrumental, LineSelection(0, 0, 0)))
        assertNull(lyricCardSpec(track, LyricsDocument.Unavailable, LineSelection(0, 0, 0)))
    }

    @Test
    fun selectionOutsideDocumentGivesNull() {
        val document = synced(0 to 1_000, 1_000 to 2_000)
        assertNull(lyricCardSpec(track, document, LineSelection(1, 1, 2)))
        assertNull(lyricCardSpec(track, document, LineSelection(0, -1, 0)))
    }

    @Test
    fun audioRangeAppliesLyricsOffset() {
        val spec = lyricCardSpec(track, synced(10_000 to 14_000), LineSelection(0, 0, 0))!!
        assertEquals(lyricSeekPositionMs(9_500, 300)..lyricSeekPositionMs(14_500, 300), spec.audioRange(300))
        // Offset positif menampilkan lirik lebih awal, jadi audionya diambil lebih awal juga.
        assertEquals(9_500L - 300 - 250..14_500L - 300 - 250, spec.audioRange(300))
        assertEquals(9_500L + 400 - 250..14_500L + 400 - 250, spec.audioRange(-400))
    }

    @Test
    fun imageTimeIsMiddleOfLastSelectedLine() {
        val spec = lyricCardSpec(track, synced(10_000 to 14_000, 14_000 to 18_000), LineSelection(0, 0, 1))!!
        assertEquals(16_000L, spec.imageTimeMs())
    }
}
