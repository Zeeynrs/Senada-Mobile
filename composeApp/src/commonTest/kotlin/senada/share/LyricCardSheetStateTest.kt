package senada.share

import kotlin.test.Test
import kotlin.test.assertEquals
import senada.lyrics.LyricLine
import senada.lyrics.LyricsDocument
import senada.model.Track

class LyricCardSheetStateTest {
    private val track = Track("a", "Selepas Hujan", listOf("Senada"), source = "ytmusic")

    private val syncedSpec = lyricCardSpec(
        track,
        LyricsDocument.Synced(listOf(LyricLine(10_000, "line 0", endMs = 14_000))),
        startSelection(0),
    )!!

    private val plainSpec = lyricCardSpec(track, LyricsDocument.Plain(listOf("a", "b")), startSelection(0))!!

    @Test
    fun syncedLyricsWithEncoderOfferImageAndVideo() {
        assertEquals(listOf(CardFormat.Image, CardFormat.Video), availableFormats(syncedSpec, videoSupported = true))
    }

    @Test
    fun plainLyricsOfferOnlyImage() {
        assertEquals(listOf(CardFormat.Image), availableFormats(plainSpec, videoSupported = true))
    }

    @Test
    fun syncedLyricsWithoutEncoderOfferOnlyImage() {
        assertEquals(listOf(CardFormat.Image), availableFormats(syncedSpec, videoSupported = false))
    }
}
