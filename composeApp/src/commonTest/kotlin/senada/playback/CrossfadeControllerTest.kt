package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.model.Track

/** Controller dengan dua jalur audio: muat lebih awal dan crossfade menjelang akhir lagu. */
@OptIn(ExperimentalCoroutinesApi::class)
class CrossfadeControllerTest {
    private val first = FakeAudioOutput()
    private val second = FakeAudioOutput()
    private fun track(name: String) = Track("yt:track:$name", name, listOf("Senada"), 200_000, source = "ytmusic")

    private fun kotlinx.coroutines.test.TestScope.controller(crossfadeSeconds: Int): PlaybackController {
        val mixer = MixingAudioOutput(first, second, backgroundScope)
        return PlaybackController(
            mixer,
            backgroundScope,
            initialSettings = PlaybackSettings(crossfadeSeconds = crossfadeSeconds),
        ) { entry ->
            SampleAudioSelection(entry.track.title, SampleAudioSource.YouTubeMusic, "https://audio/${entry.id}", entry.id)
        }
    }

    @Test
    fun theNextSongIsPreloadedAndStartsWithoutReloading() = runTest {
        val playback = controller(crossfadeSeconds = 0)
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()
        first.durationMs = 200_000
        first.positionMs = 190_000
        first.emitEvent()
        runCurrent()

        assertEquals("https://audio/2", second.loads.single().first)

        first.status = SampleAudioStatus.Ended
        first.emitEvent()
        runCurrent()

        assertEquals("b", playback.state.value.currentEntry?.track?.title)
        assertEquals(listOf(true, false), second.restarts)
    }

    @Test
    fun crossfadeStartsTheNextSongBeforeTheEnd() = runTest {
        val playback = controller(crossfadeSeconds = 6)
        listOf("a", "b").forEach { playback.add(track(it)) }
        playback.resume()
        runCurrent()
        first.durationMs = 200_000
        first.positionMs = 150_000
        first.emitEvent()
        runCurrent()

        // Pemutar terus maju; pantauan memeriksa lagi saat sisa waktunya mendekati crossfade.
        first.positionMs = 195_000
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals("b", playback.state.value.currentEntry?.track?.title)
        assertEquals(SampleAudioStatus.Playing, second.status)
        advanceTimeBy(7_000)
        runCurrent()
        assertEquals(SampleAudioStatus.Paused, first.status)
    }
}
