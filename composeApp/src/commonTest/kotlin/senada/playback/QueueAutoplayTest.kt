package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class QueueAutoplayTest {
    private val output = FakeAudioOutput()
    private fun yt(id: String) = Track("yt:track:$id", "Lagu $id", listOf("Senada"), source = "ytmusic")
    private val seeds = mutableListOf<String>()
    private var enabled = true

    private fun TestScope.setup(radio: suspend (Track) -> List<Track>): PlaybackController {
        val playback = PlaybackController(output, backgroundScope) { entry ->
            SampleAudioSelection(entry.track.title, SampleAudioSource.YouTubeMusic, "https://audio/${entry.id}", entry.id)
        }
        QueueAutoplay(playback, backgroundScope, enabled = { enabled }) { seed ->
            seeds += seed.id
            radio(seed)
        }.attach()
        return playback
    }

    private val PlaybackController.titles get() = state.value.queue.playOrder.map { it.track.id }
    private val PlaybackController.playingId get() = state.value.currentEntry?.track?.id

    private fun TestScope.finishTrack() {
        output.status = SampleAudioStatus.Ended
        output.emitEvent()
        runCurrent()
    }

    @Test
    fun theLastSongInTheQueueAppendsItsRadioWithoutDuplicates() = runTest {
        val playback = setup { listOf(yt("b"), yt("a"), yt("c"), yt("d")) }
        playback.add(yt("a"))
        playback.add(yt("b"))
        playback.resume()
        runCurrent()
        assertEquals(emptyList(), seeds, "radio waits until the last song")

        finishTrack()
        output.status = SampleAudioStatus.Playing

        assertEquals(listOf("yt:track:b"), seeds)
        assertEquals(listOf("yt:track:a", "yt:track:b", "yt:track:c", "yt:track:d"), playback.titles)
        // A later state change for the same song never asks again.
        output.emitEvent()
        runCurrent()
        assertEquals(1, seeds.size)
    }

    @Test
    fun aRadioThatArrivesAfterTheLastSongEndedStartsPlayingIt() = runTest {
        val radio = CompletableDeferred<List<Track>>()
        val playback = setup { radio.await() }
        playback.add(yt("a"))
        playback.resume()
        runCurrent()

        finishTrack()
        assertEquals("yt:track:a", playback.playingId)
        radio.complete(listOf(yt("z")))
        runCurrent()

        assertEquals("yt:track:z", playback.playingId)
    }

    @Test
    fun repeatOrADisabledSettingLeavesTheQueueAlone() = runTest {
        val playback = setup { listOf(yt("z")) }
        playback.add(yt("a"))
        playback.setRepeatMode(RepeatMode.All)
        playback.resume()
        runCurrent()
        assertEquals(emptyList(), seeds)

        enabled = false
        playback.setRepeatMode(RepeatMode.Off)
        runCurrent()
        assertEquals(listOf("yt:track:a"), playback.titles)
    }

    @Test
    fun localSongsSeedFromTheLastOnlineSongAndAFailedRadioIsQuiet() = runTest {
        val local = Track("local:file:a", "Rekaman", emptyList(), source = "local")
        val playback = setup { error("offline") }
        playback.add(yt("a"))
        playback.add(local)
        val (_, last) = playback.state.value.queue.entries
        playback.playEntry(last.id)
        runCurrent()

        assertEquals(listOf("yt:track:a"), seeds)
        assertEquals(2, playback.titles.size)
    }

    @Test
    fun aFailedRadioIsRetriedOnLaterChangesButOnlyAFewTimes() = runTest {
        var online = false
        val playback = setup { if (online) listOf(yt("z")) else error("offline") }
        playback.add(yt("a"))
        playback.resume()
        runCurrent()
        assertEquals(1, seeds.size)

        online = true
        playback.pause()
        playback.resume()
        runCurrent()
        assertEquals(listOf("yt:track:a", "yt:track:z"), playback.titles)

        online = false
        playback.playEntry(playback.state.value.queue.entries.last().id)
        runCurrent()
        repeat(5) {
            playback.pause()
            playback.resume()
            runCurrent()
        }
        assertEquals(2 + 3, seeds.size, "three attempts for the new last song, then quiet")
    }

    @Test
    fun songsAddedWhileTheRadioLoadsWinOverIt() = runTest {
        val radio = CompletableDeferred<List<Track>>()
        val playback = setup { radio.await() }
        playback.add(yt("a"))
        playback.resume()
        runCurrent()
        playback.add(yt("b"))
        radio.complete(listOf(yt("z")))
        runCurrent()

        assertEquals(listOf("yt:track:a", "yt:track:b"), playback.titles)
    }
}
