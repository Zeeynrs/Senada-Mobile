package senada.catalog.external

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import senada.catalog.PlaylistImportException

class SongListParserTest {
    @Test
    fun readsPlainLinesInTheSelectedOrderAndIgnoresBlankLines() {
        val tracks = parseSongList("\uFEFFTulus - Hati-Hati di Jalan\r\n\r\nHindia - Evaluasi - Live")
        assertEquals(listOf("Hati-Hati di Jalan", "Evaluasi - Live"), tracks.map { it.title })
        assertEquals(listOf("Tulus", "Hindia"), tracks.flatMap { it.artists })

        val reversed = parseSongList("Come Together - The Beatles", SongListOrder.TitleFirst)
        assertEquals("Come Together", reversed.single().title)
        assertEquals(listOf("The Beatles"), reversed.single().artists)
    }

    @Test
    fun readsExportifyWithBomQuotedCommasAndEscapedQuotes() {
        val track = parseSongList(
            "\uFEFFTrack URI,Track Name,Album Name,Artist Name(s),Track Duration (ms)\r\n" +
                "spotify:track:123,\"Hello, \"\"World\"\"\",\"First, Second\",\"One;Two\",210123\r\n\r\n",
        ).single()
        assertEquals("Hello, \"World\"", track.title)
        assertEquals("First, Second", track.album)
        assertEquals(listOf("One", "Two"), track.artists)
        assertEquals(210_123L, track.durationMs)
    }

    @Test
    fun readsTuneMyMusicHeadersInAnyOrder() {
        val track = parseSongList("Album,Artist,Track name,Duration\nAbbey Road,The Beatles,Come Together,4:19").single()
        assertEquals("Come Together", track.title)
        assertEquals("Abbey Road", track.album)
        assertEquals(listOf("The Beatles"), track.artists)
        assertEquals(259_000L, track.durationMs)
    }

    @Test
    fun readsCsvHeaderWithQuotesAndSemicolonSeparators() {
        val track = parseSongList("\uFEFF\n\"Artist Name\";\"Track Name\";Album\n\"Earth, Wind & Fire\";September;Album").single()
        assertEquals("September", track.title)
        assertEquals(listOf("Earth, Wind & Fire"), track.artists)
    }

    @Test
    fun readsSoundiizSecondsAndQuotedMultilineFields() {
        val track = parseSongList(
            "title,artist,album,isrc,platform,trackId,duration,addedDate,addedBy,url\n" +
                "\"Come Together\",\"The Beatles\",\"Abbey\nRoad\",,applemusic,123,259.5,,,",
        ).single()
        assertEquals("Come Together", track.title)
        assertEquals("Abbey\nRoad", track.album)
        assertEquals(listOf("The Beatles"), track.artists)
        assertEquals(259_500L, track.durationMs)
    }

    @Test
    fun rejectsEmptyAndMalformedLists() {
        for (text in listOf("\uFEFF\r\n ", "Title,Artist\n\"unfinished,Artist", "Title,Artist\n,Artist")) {
            assertFailsWith<PlaylistImportException> { parseSongList(text) }
        }
    }
}
