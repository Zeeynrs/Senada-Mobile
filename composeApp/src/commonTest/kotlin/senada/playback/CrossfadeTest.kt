package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.audio.AudioEffects
import senada.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class CrossfadeTest {
    private val output = FakeAudioOutput().apply {
        supportsCrossfade = true
        durationMs = 60_000L
    }
    private val first = Track("demo:track:hujan", "Selepas Hujan", listOf("Senada"), source = "demo")
    private val second = Track("demo:track:pagi", "Sebelum Pagi", listOf("Senada"), source = "demo")

    private fun TestScope.controller(fadeMs: Long = 6_000L) =
        PlaybackController(output, backgroundScope, crossfadeMs = { fadeMs }) { entry ->
            SampleAudioSelection(entry.track.title, SampleAudioSource.Local, "file:///${entry.id}.m4a", entry.id)
        }

    private fun TestScope.playTwo(playback: PlaybackController) {
        playback.addAll(listOf(first, second))
        playback.resume()
        runCurrent()
    }

    /** Memajukan jam dan posisi pemutar bersama-sama, seperti audio yang benar-benar berjalan. */
    private fun TestScope.listen(ms: Long) {
        output.positionMs += ms
        advanceTimeBy(ms)
        runCurrent()
    }

    private val PlaybackController.currentTitle get() = state.value.currentEntry?.track?.title

    @Test
    fun theNextSongStartsFadingInBeforeTheCurrentOneEnds() = runTest {
        val playback = controller()
        playTwo(playback)

        listen(53_000L)
        assertTrue(output.crossfades.isEmpty())
        assertEquals(first.title, playback.currentTitle)

        listen(1_000L)
        assertEquals(listOf(6_000L), output.crossfades.map { it.second })
        assertEquals("file:///2.m4a", output.crossfades.single().first.uri)
        assertEquals(second.title, playback.currentTitle)
        assertEquals(SampleAudioStatus.Playing, playback.state.value.audio.status)
    }

    @Test
    fun aSeekReschedulesTheFadeFromTheNewPosition() = runTest {
        val playback = controller()
        playTwo(playback)

        listen(10_000L)
        playback.seekTo(50_000L)
        runCurrent()
        listen(3_000L)
        assertTrue(output.crossfades.isEmpty())

        listen(1_000L)
        assertEquals(1, output.crossfades.size)
    }

    @Test
    fun shortSongsUseAShorterFade() = runTest {
        output.durationMs = 9_000L
        val playback = controller(fadeMs = 12_000L)
        playTwo(playback)

        listen(6_000L)
        assertEquals(listOf(3_000L), output.crossfades.map { it.second })
    }

    @Test
    fun songsChangeWithoutFadingWhenCrossfadeIsOff() = runTest {
        val playback = controller(fadeMs = 0L)
        playTwo(playback)

        listen(59_000L)
        assertTrue(output.crossfades.isEmpty())
        assertEquals(first.title, playback.currentTitle)
    }

    @Test
    fun outputsWithoutCrossfadeKeepTheNormalTransition() = runTest {
        output.supportsCrossfade = false
        val playback = controller()
        playTwo(playback)

        listen(59_000L)
        assertTrue(output.crossfades.isEmpty())
        assertEquals(first.title, playback.currentTitle)
    }

    @Test
    fun repeatOneStopAfterSongAndTheLastSongDoNotFade() = runTest {
        val playback = controller()
        playTwo(playback)

        playback.setRepeatMode(RepeatMode.One)
        listen(59_000L)
        assertTrue(output.crossfades.isEmpty())

        playback.setRepeatMode(RepeatMode.Off)
        playback.seekTo(0L)
        output.positionMs = 0L
        playback.stopAfterCurrentTrack()
        listen(59_000L)
        assertTrue(output.crossfades.isEmpty())

        playback.cancelSleepTimer()
        playback.next()
        runCurrent()
        output.positionMs = 0L
        listen(59_000L)
        assertTrue(output.crossfades.isEmpty())
        assertEquals(second.title, playback.currentTitle)
    }

    @Test
    fun pausingCancelsThePendingFade() = runTest {
        val playback = controller()
        playTwo(playback)

        listen(50_000L)
        playback.pause()
        listen(9_000L)
        assertTrue(output.crossfades.isEmpty())
        assertEquals(first.title, playback.currentTitle)
    }

    @Test
    fun loudnessGainChangesOnlyAfterTheFadingSongHandedOver() = runTest {
        val effects = MutableStateFlow(AudioEffects(loudnessMatch = true))
        val normalized = LoudnessMatchingOutput(output, effects, backgroundScope)
        val loud = SampleAudioSelection("Keras", SampleAudioSource.YouTubeMusic, "https://audio/loud", loudnessDb = 6f)
        val player = SampleAudioPlayer(normalized)

        player.play(SampleAudioSelection("Pelan", SampleAudioSource.YouTubeMusic, "https://audio/quiet"))
        player.crossfadeTo(loud, fadeMs = 4_000L)

        assertEquals(listOf(1f), output.volumesAtCrossfade)
        assertEquals(0.50119f, output.volume, absoluteTolerance = 0.00001f)
        assertEquals(loud, player.state.selection)
    }
}
