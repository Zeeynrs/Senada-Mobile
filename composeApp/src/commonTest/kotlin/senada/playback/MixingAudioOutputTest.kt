package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class MixingAudioOutputTest {
    private val first = FakeAudioOutput()
    private val second = FakeAudioOutput()

    @Test
    fun aPreloadedSongStartsWithoutReloading() = runTest {
        val mixer = MixingAudioOutput(first, second, backgroundScope)
        mixer.play("a", restart = true, gain = 0.8f)
        mixer.preload("b", cacheKey = "kb", gain = 0.5f)
        assertEquals(0f, second.volume)
        assertEquals(SampleAudioStatus.Paused, second.status)

        mixer.play("b", restart = true, gain = 0.5f)

        // Jalur kedua dilanjutkan, bukan dimuat ulang, dan jalur pertama berhenti.
        assertEquals(listOf(true, false), second.restarts)
        assertEquals(SampleAudioStatus.Paused, first.status)
        assertEquals(0.5f, second.volume)
        assertEquals(SampleAudioStatus.Playing, mixer.status)
    }

    @Test
    fun crossfadeRaisesTheNewSongWhileTheOldOneFadesOut() = runTest {
        val mixer = MixingAudioOutput(first, second, backgroundScope, stepMs = 100)
        var events = 0
        mixer.onEvent = { events++ }
        mixer.play("a", restart = true)

        mixer.handoff("b", cacheKey = null, gain = 1f, fadeMs = 1_000)
        assertTrue(second.volume < 0.05f)
        assertTrue(first.volume > 0.95f)

        advanceTimeBy(501)
        runCurrent()
        assertTrue(second.volume in 0.6f..0.8f, "volume baru ${second.volume}")
        assertTrue(first.volume in 0.6f..0.8f, "volume lama ${first.volume}")

        advanceTimeBy(600)
        runCurrent()
        assertEquals(1f, second.volume)
        assertEquals(SampleAudioStatus.Paused, first.status)

        // Hanya jalur yang berbunyi yang meneruskan event.
        first.emitEvent()
        assertEquals(0, events)
        second.emitEvent()
        assertEquals(1, events)
    }

    @Test
    fun pausingDuringACrossfadeStopsTheOldSong() = runTest {
        val mixer = MixingAudioOutput(first, second, backgroundScope)
        mixer.play("a", restart = true)
        mixer.handoff("b", cacheKey = null, gain = 1f, fadeMs = 4_000)

        mixer.pause()

        assertEquals(SampleAudioStatus.Paused, first.status)
        assertEquals(SampleAudioStatus.Paused, second.status)
        assertEquals(0f, first.volume)
    }

    @Test
    fun masterVolumeScalesBothLanes() = runTest {
        val mixer = MixingAudioOutput(first, second, backgroundScope)
        mixer.play("a", restart = true, gain = 0.5f)

        mixer.volume = 0.5f

        assertEquals(0.25f, first.volume)
        assertEquals(0.5f, mixer.volume)
    }
}
