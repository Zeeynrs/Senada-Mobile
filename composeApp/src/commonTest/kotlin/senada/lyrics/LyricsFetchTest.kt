package senada.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import senada.model.Track

class LyricsFetchTest {
    private val track = Track("demo:track:hujan", "Selepas Hujan", listOf("Senada"), source = "demo")
    private val downloaded = LyricsDocument.Plain(listOf("Downloaded lyrics"))
    private val online = LyricsDocument.Plain(listOf("Online lyrics"))

    @Test
    fun automaticChoicePrefersTheDownload() = runTest {
        val result = fetchTrackLyrics(
            track, fetch = { _, _ -> error("The network should not be used") },
            offlineLyrics = { downloaded }, sourceId = null,
        )

        assertEquals(downloaded, result)
    }

    @Test
    fun automaticChoiceFallsBackToTheNetwork() = runTest {
        val result = fetchTrackLyrics(
            track, fetch = { song, sourceId ->
                assertEquals(track, song)
                assertNull(sourceId)
                online
            }, offlineLyrics = { null }, sourceId = null,
        )

        assertEquals(online, result)
    }

    @Test
    fun aPinnedSourceIsFetchedOnline() = runTest {
        val result = fetchTrackLyrics(
            track, fetch = { _, sourceId ->
                assertEquals(LRCLIB_SOURCE_ID, sourceId)
                online
            }, offlineLyrics = { error("The download should only be used as a fallback") }, sourceId = LRCLIB_SOURCE_ID,
        )

        assertEquals(online, result)
    }

    @Test
    fun aPinnedSourceFallsBackToTheDownloadOnError() = runTest {
        val result = fetchTrackLyrics(
            track, fetch = { _, _ -> throw LyricsException("Offline") },
            offlineLyrics = { downloaded }, sourceId = LRCLIB_SOURCE_ID,
        )

        assertEquals(downloaded, result)
    }

    @Test
    fun aPinnedSourceErrorWithoutDownloadIsRethrown() = runTest {
        assertFailsWith<LyricsException> {
            fetchTrackLyrics(
                track, fetch = { _, _ -> throw LyricsException("Offline") },
                offlineLyrics = { null }, sourceId = LRCLIB_SOURCE_ID,
            )
        }
    }
}
