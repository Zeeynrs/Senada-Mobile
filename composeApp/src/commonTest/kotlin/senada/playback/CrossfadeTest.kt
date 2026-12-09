package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.app.UiText
import senada.audio.AudioEffects
import senada.model.Track
import senada.resources.Res
import senada.resources.player_outro_trimmed

@OptIn(ExperimentalCoroutinesApi::class)
class CrossfadeTest {
    private val output = FakeAudioOutput().apply {
        supportsCrossfade = true
        durationMs = 60_000L
    }
    private val first = Track("demo:track:hujan", "Selepas Hujan", listOf("Senada"), source = "demo")
    private val second = Track("demo:track:pagi", "Sebelum Pagi", listOf("Senada"), source = "demo")
    private val timedFirst = first.copy(durationMs = 60_000L)

    private fun TestScope.controller(fadeMs: Long = 6_000L) =
        PlaybackController(output, backgroundScope, crossfadeMs = { fadeMs }) { entry ->
            SampleAudioSelection(entry.track.title, SampleAudioSource.Local, "file:///${entry.id}.m4a", entry.id)
        }

    private fun TestScope.trimming(
        vocalEnd: suspend () -> Long? = { 30_000L },
        trim: () -> Boolean = { true },
        fadeMs: Long = 6_000L,
        sourceDurationMs: Long? = null,
    ) = PlaybackController(
        output, backgroundScope, crossfadeMs = { fadeMs }, trimOutros = { trim() }, vocalEndFor = { vocalEnd() },
    ) { entry ->
        SampleAudioSelection(
            entry.track.title, SampleAudioSource.Local, "file:///${entry.id}.m4a", entry.id, durationMs = sourceDurationMs,
        )
    }

    private fun TestScope.playTwo(playback: PlaybackController, firstTrack: Track = first, secondTrack: Track = second) {
        playback.addAll(listOf(firstTrack, secondTrack))
        playback.resume()
        runCurrent()
    }

    /** Memajukan jam dan posisi pemutar bersama-sama, seperti audio yang benar-benar berjalan. */
    private fun TestScope.listen(ms: Long) {
        output.positionMs += (ms * output.playbackRate.toDouble()).toLong()
        advanceTimeBy(ms)
        runCurrent()
    }

    private val PlaybackController.currentTitle get() = state.value.currentEntry?.track?.title

    @Test
    fun aLongOutroFadesShortlyAfterTheLastVocal() = runTest {
        val playback = trimming()
        playTwo(playback, timedFirst)

        listen(31_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(500L)

        assertEquals(listOf(6_000L), output.crossfades.map { it.second })
        assertEquals(second, playback.state.value.currentEntry?.track)
        assertEquals(0L, output.positionMs)
        assertEquals(timedFirst, playback.state.value.trimmedOutroTrack)
        assertEquals(UiText.Resource(Res.string.player_outro_trimmed, timedFirst.title), playback.state.value.noticeText)
    }

    @Test
    fun aShortOutroKeepsTheNormalFade() = runTest {
        val playback = trimming(vocalEnd = { 45_000L })
        playTwo(playback, timedFirst)

        listen(53_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun aDifferentAudioVersionKeepsTheNormalFade() = runTest {
        output.durationMs = 70_000L
        val playback = trimming()
        playTwo(playback, timedFirst)

        listen(63_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun aSourceDurationCannotHideAMismatchInTheActualAudio() = runTest {
        output.durationMs = 70_000L
        val playback = trimming(sourceDurationMs = 60_000L)
        playTwo(playback, timedFirst)

        listen(53_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun anUnknownCatalogDurationKeepsTheNormalFade() = runTest {
        val playback = trimming()
        playTwo(playback)

        listen(53_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun theSwitchOffNeverFetchesLyrics() = runTest {
        var calls = 0
        val playback = trimming(trim = { false }, vocalEnd = {
            calls++
            30_000L
        })
        playTwo(playback, timedFirst)
        listen(54_000L)

        assertEquals(0, calls)
        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun zeroCrossfadeNeverFetchesLyrics() = runTest {
        var calls = 0
        val playback = trimming(fadeMs = 0L, vocalEnd = {
            calls++
            30_000L
        })
        playTwo(playback, timedFirst)
        listen(59_000L)

        assertEquals(0, calls)
        assertTrue(output.crossfades.isEmpty())
    }

    @Test
    fun lyricsThatArriveAfterTheCutPointKeepTheNormalFade() = runTest {
        val lyrics = CompletableDeferred<Long?>()
        val playback = trimming(vocalEnd = { lyrics.await() })
        playTwo(playback, timedFirst)

        listen(35_000L)
        lyrics.complete(30_000L)
        runCurrent()
        listen(18_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun lyricsThatArriveBeforeTheCutPointStillTrim() = runTest {
        val lyrics = CompletableDeferred<Long?>()
        val playback = trimming(vocalEnd = { lyrics.await() })
        playTwo(playback, timedFirst)

        listen(20_000L)
        lyrics.complete(30_000L)
        runCurrent()
        listen(11_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(500L)

        assertEquals(1, output.crossfades.size)
        assertEquals(timedFirst, playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun markingTheSongWhileItPlaysKeepsItsOutro() = runTest {
        var keep = false
        val playback = trimming(trim = { !keep })
        playTwo(playback, timedFirst)

        listen(25_000L)
        keep = true
        listen(6_500L)
        assertTrue(output.crossfades.isEmpty())
        listen(22_500L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun seekingPastTheCutPointKeepsTheOutro() = runTest {
        val playback = trimming()
        playTwo(playback, timedFirst)

        listen(10_000L)
        playback.seekTo(40_000L)
        runCurrent()
        listen(13_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun aFailedLyricsFetchKeepsTheNormalFade() = runTest {
        val playback = trimming(vocalEnd = { throw IllegalStateException() })
        playTwo(playback, timedFirst)

        listen(53_000L)
        assertTrue(output.crossfades.isEmpty())
        listen(1_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.noticeText)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun repeatOneNeverTrimsOrNotifies() = runTest {
        val playback = trimming()
        playTwo(playback, timedFirst)
        playback.setRepeatMode(RepeatMode.One)
        listen(59_000L)

        assertTrue(output.crossfades.isEmpty())
        assertNull(playback.state.value.noticeText)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun sleepingAtTheEndOfTheSongNeverTrimsOrNotifies() = runTest {
        val playback = trimming()
        playTwo(playback, timedFirst)
        playback.stopAfterCurrentTrack()
        listen(59_000L)

        assertTrue(output.crossfades.isEmpty())
        assertNull(playback.state.value.noticeText)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun addingTheNextTrackAfterTheCutPointKeepsTheNormalFade() = runTest {
        val playback = trimming()
        playback.add(timedFirst)
        playback.resume()
        runCurrent()
        listen(32_000L)
        assertTrue(output.crossfades.isEmpty())
        assertNull(playback.state.value.noticeText)

        playback.add(second)
        runCurrent()
        listen(22_000L)

        assertEquals(1, output.crossfades.size)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun doubleSpeedReachesTheCutPointSooner() = runTest {
        output.playbackRate = 2f
        val playback = trimming()
        playTwo(playback, timedFirst)

        listen(15_749L)
        assertTrue(output.crossfades.isEmpty())
        listen(1L)

        assertEquals(1, output.crossfades.size)
        assertEquals(timedFirst, playback.state.value.trimmedOutroTrack)
    }

    @Test
    fun dismissNoticeClearsTheTrimNotice() = runTest {
        val playback = trimming()
        playTwo(playback, timedFirst)
        listen(31_500L)
        assertEquals(timedFirst, playback.state.value.trimmedOutroTrack)

        playback.dismissNotice()

        assertNull(playback.state.value.noticeText)
        assertNull(playback.state.value.trimmedOutroTrack)
    }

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
