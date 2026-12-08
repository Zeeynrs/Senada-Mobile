package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.app.UiText
import senada.catalog.CatalogException
import senada.local.LocalAudioException
import senada.model.Track
import senada.resources.Res
import senada.resources.player_skipped_unavailable

/** Lagu yang tidak tersedia dilewati; masalah jaringan menunggu pengguna menekan Coba lagi. */
@OptIn(ExperimentalCoroutinesApi::class)
class SkipUnavailableTest {
    private val output = FakeAudioOutput()

    private fun track(name: String) = Track("yt:track:$name", name, listOf("Senada"), 200_000, source = "ytmusic")

    private fun selection(entry: QueueItem) =
        SampleAudioSelection(entry.track.title, SampleAudioSource.YouTubeMusic, "https://audio/${entry.id}", entry.id)

    private fun TestScope.controller(skip: Boolean = true, fail: (QueueItem) -> Exception?) =
        PlaybackController(output, backgroundScope, skipUnavailable = { skip }) { entry ->
            fail(entry)?.let { throw it }
            selection(entry)
        }

    private fun PlaybackController.addAll(vararg names: String) = names.forEach { add(track(it)) }

    private val PlaybackController.selectedTitle get() = state.value.currentEntry?.track?.title

    private fun unavailable() = CatalogException(CatalogException.Kind.Unavailable, "gone")

    @Test
    fun unavailableSongsAreSkippedWithANotice() = runTest {
        val playback = controller { if (it.track.title == "b") unavailable() else null }
        playback.addAll("a", "b", "c")
        playback.playEntry(playback.state.value.queue.entries[1].id)
        runCurrent()

        assertEquals("c", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
        assertEquals(UiText.Resource(Res.string.player_skipped_unavailable, "b"), playback.state.value.noticeText)
    }

    @Test
    fun missingImportedFilesAreSkippedToo() = runTest {
        val playback = controller { if (it.track.title == "a") LocalAudioException("hilang") else null }
        playback.addAll("a", "b")
        playback.resume()
        runCurrent()

        assertEquals("b", playback.selectedTitle)
    }

    @Test
    fun skippingCanBeTurnedOff() = runTest {
        val playback = controller(skip = false) { if (it.track.title == "a") unavailable() else null }
        playback.addAll("a", "b")
        playback.resume()
        runCurrent()

        assertEquals("a", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Failed, playback.state.value.audio.status)
    }

    @Test
    fun networkFailuresStayOnTheSongUntilRetried() = runTest {
        var online = false
        val playback = controller { if (online) null else CatalogException(CatalogException.Kind.Network, "offline") }
        playback.addAll("a", "b")
        playback.resume()
        runCurrent()

        assertEquals("a", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Failed, playback.state.value.audio.status)
        assertEquals(CatalogException(CatalogException.Kind.Network, "").uiText, playback.state.value.problemText)

        online = true
        playback.retry()
        runCurrent()

        assertEquals("a", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
        assertNull(playback.state.value.problemText)
    }

    @Test
    fun skippingStopsAfterThreeUnavailableSongsInARow() = runTest {
        val playback = controller { if (it.track.title != "f") unavailable() else null }
        playback.addAll("a", "b", "c", "d", "e", "f")
        playback.resume()
        runCurrent()

        // a, b dan c dilewati; d gagal dan antrean berhenti di sana.
        assertEquals("d", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Failed, playback.state.value.audio.status)

        // Pilihan pengguna memulihkan anggaran lompatan.
        playback.next()
        runCurrent()
        assertEquals("f", playback.selectedTitle)
    }

    @Test
    fun theLastSongIsNotSkippedPastTheEnd() = runTest {
        val playback = controller { if (it.track.title == "b") unavailable() else null }
        playback.addAll("a", "b")
        playback.playEntry(playback.state.value.queue.entries[1].id)
        runCurrent()

        assertEquals("b", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Failed, playback.state.value.audio.status)
    }
}
