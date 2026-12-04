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
    fun theLastSongPullsInSimilarSongsFromRadio() = runTest {
        val seeds = mutableListOf<String>()
        val playback = PlaybackController(
            output,
            backgroundScope,
            radioFor = { seed ->
                seeds += seed.title
                listOf(seed, track("r1"), track("r2"))
            },
        ) { entry -> selection(entry) }
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()
        assertTrue(seeds.isEmpty())

        playback.next()
        runCurrent()
        assertEquals(listOf("b"), seeds)
        assertEquals(listOf("a", "b", "r1", "r2"), playback.state.value.queue.entries.map { it.track.title })

        // Lagu benih yang sama tidak meminta radio lagi.
        playback.previous()
        playback.next()
        runCurrent()
        assertEquals(listOf("b"), seeds)
    }

    @Test
    fun radioThatArrivesAfterTheQueueEndedContinuesPlaying() = runTest {
        val radio = CompletableDeferred<List<Track>>()
        val playback = PlaybackController(output, backgroundScope, radioFor = { radio.await() }) { entry -> selection(entry) }
        playback.add(track("a"))
        playback.resume()
        runCurrent()
        assertTrue(playback.state.value.extendingQueue)

        output.status = SampleAudioStatus.Ended
        output.emitEvent()
        runCurrent()
        radio.complete(listOf(track("r1")))
        runCurrent()

        assertEquals("r1", playback.selectedTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
    }

    @Test
    fun autoplayCanBeTurnedOff() = runTest {
        var asked = false
        val playback = PlaybackController(
            output,
            backgroundScope,
            initialSettings = PlaybackSettings(autoplay = false),
            radioFor = { asked = true; emptyList() },
        ) { entry -> selection(entry) }
        playback.add(track("a"))
        playback.resume()
        runCurrent()

        assertEquals(false, asked)
    }

    @Test
    fun startRadioPlaysTheSeedThenAppendsSimilarSongsInOrder() = runTest {
        val playback = PlaybackController(
            output,
            backgroundScope,
            radioFor = { seed -> listOf(seed, track("r1"), track("r2")) },
        ) { entry -> selection(entry) }
        playback.add(track("lama"))
        playback.setShuffleEnabled(true)

        playback.startRadio(track("benih"))
        runCurrent()

        assertEquals("benih", playback.selectedTitle)
        assertEquals(false, playback.state.value.queue.shuffleEnabled)
        assertEquals(listOf("lama", "benih", "r1", "r2"), playback.state.value.queue.playOrder.map { it.track.title })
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
