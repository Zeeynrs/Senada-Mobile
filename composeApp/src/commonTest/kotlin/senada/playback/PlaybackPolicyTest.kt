package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.catalog.CatalogException
import senada.local.LocalAudioException
import senada.model.Track

/** Lompatan lagu yang tidak tersedia, coba lagi, radio otomatis, normalisasi, dan kecepatan. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackPolicyTest {
    private val output = FakeAudioOutput()
    private fun track(name: String) = Track("yt:track:$name", name, listOf("Senada"), 200_000, source = "ytmusic")

    private fun selection(entry: QueueItem, gain: Float = 1f) = SampleAudioSelection(
        entry.track.title, SampleAudioSource.YouTubeMusic, "https://audio/${entry.id}", entry.id, gain = gain,
    )

    private val PlaybackController.selectedTitle get() = state.value.currentEntry?.track?.title

    @Test
    fun unavailableSongsAreSkippedWithANotice() = runTest {
        val playback = PlaybackController(output, backgroundScope) { entry ->
            if (entry.track.title == "b") throw CatalogException(CatalogException.Kind.Unavailable, "gone")
            selection(entry)
        }
        listOf("a", "b", "c").forEach { playback.add(track(it)) }
        playback.playEntry(playback.state.value.queue.entries[1].id)
        runCurrent()

        assertEquals("c", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
        assertEquals("“b” dilewati karena tidak tersedia.", playback.state.value.notice)
    }

    @Test
    fun missingLocalFilesAreSkippedToo() = runTest {
        val playback = PlaybackController(output, backgroundScope) { entry ->
            if (entry.track.title == "a") throw LocalAudioException("hilang")
            selection(entry)
        }
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()

        assertEquals("b", playback.selectedTitle)
    }

    @Test
    fun networkFailuresStayOnTheSongAndCanBeRetried() = runTest {
        var online = false
        val playback = PlaybackController(output, backgroundScope) { entry ->
            if (!online) throw CatalogException(CatalogException.Kind.Network, "offline")
            selection(entry)
        }
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()

        assertEquals("a", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Failed, playback.state.value.audio.status)
        assertEquals(CatalogException(CatalogException.Kind.Network, "").userMessage, playback.state.value.problem)

        online = true
        playback.retry()
        runCurrent()
        assertEquals("a", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
        assertNull(playback.state.value.problem)
    }

    @Test
    fun skippingStopsAfterThreeUnavailableSongsInARow() = runTest {
        val playback = PlaybackController(output, backgroundScope) { entry ->
            if (entry.track.title != "f") throw CatalogException(CatalogException.Kind.Unavailable, "gone")
            selection(entry)
        }
        listOf("a", "b", "c", "d", "e", "f").forEach { playback.add(track(it)) }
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
    fun loudnessGainFollowsTheSetting() = runTest {
        val playback = PlaybackController(output, backgroundScope) { entry -> selection(entry, gain = 0.5f) }
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()
        assertEquals(0.5f, output.loads.last().third)

        playback.updateSettings { it.copy(normalizeVolume = false) }
        playback.next()
        runCurrent()
        assertEquals(1f, output.loads.last().third)
    }

    @Test
    fun speedAndSilenceSkippingReachTheOutput() = runTest {
        val changes = mutableListOf<PlaybackSettings>()
        val playback = PlaybackController(
            output,
            backgroundScope,
            initialSettings = PlaybackSettings(speed = 1.25f),
        ) { entry -> selection(entry) }
        playback.onSettingsChanged = { changes += it }
        assertEquals(1.25f, output.appliedSpeed)

        playback.updateSettings { it.copy(speed = 1.5f, skipSilence = true) }

        assertEquals(1.5f, output.appliedSpeed)
        assertEquals(true, output.silenceSkipped)
        assertEquals(listOf(PlaybackSettings(speed = 1.5f, skipSilence = true)), changes)
    }
}
