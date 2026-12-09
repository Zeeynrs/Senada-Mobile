package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import senada.app.nowplaying.PlaySource
import senada.model.Track
import senada.playback.PlaybackState
import senada.playback.Queue
import senada.playback.SampleAudioSelection
import senada.playback.SampleAudioSource
import senada.playback.SampleAudioState
import senada.playback.SampleAudioStatus

class LanjutkanStateTest {
    private val first = Track("yt:track:1", "Lagu Pertama", listOf("Senada"), durationMs = 200_000L, source = "ytmusic")
    private val second = Track("yt:track:2", "Selepas Hujan", listOf("Senada"), durationMs = 240_000L, source = "ytmusic")

    private fun selectionFor(entryId: Long, track: Track) = SampleAudioSelection(
        title = track.title,
        source = SampleAudioSource.YouTubeMusic,
        uri = "https://example.invalid/${track.id}",
        queueEntryId = entryId,
    )

    @Test
    fun emptyQueueIsWelcome() {
        assertEquals(LanjutkanState.Welcome, lanjutkanState(PlaybackState(), source = null))
    }

    @Test
    fun restoredSelectionKeepsPositionAndDuration() {
        val queue = Queue().append(first).append(second)
        val entry2 = queue.entries[1]
        val state = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = selectionFor(entry2.id, second),
                status = SampleAudioStatus.Paused,
                positionMs = 134_000L,
                durationMs = 220_000L,
            ),
        )
        val source = PlaySource.Playlist.fromCatalog("mix1", "Daily Mix 1")

        val resume = assertIs<LanjutkanState.Resume>(lanjutkanState(state, source))
        assertEquals(second, resume.track)
        assertEquals(134_000L, resume.positionMs)
        assertEquals(220_000L, resume.durationMs)
        assertFalse(resume.playing)
        assertEquals(source, resume.source)
    }

    @Test
    fun queueWithoutSelectionShowsFirstEntryAtZero() {
        val queue = Queue().append(first).append(second)
        val state = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = null,
                status = SampleAudioStatus.Playing,
                positionMs = 50_000L,
            ),
        )

        val resume = assertIs<LanjutkanState.Resume>(lanjutkanState(state, source = null))
        assertEquals(first, resume.track)
        assertEquals(0L, resume.positionMs)
        assertEquals(200_000L, resume.durationMs)
        assertFalse(resume.playing)
        assertNull(resume.source)
    }

    @Test
    fun positionIsClampedToDuration() {
        val queue = Queue().append(first)
        val entry = queue.entries.first()
        val state = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = selectionFor(entry.id, first),
                status = SampleAudioStatus.Paused,
                positionMs = 230_000L,
                durationMs = 220_000L,
            ),
        )

        val resume = assertIs<LanjutkanState.Resume>(lanjutkanState(state, source = null))
        assertEquals(220_000L, resume.positionMs)
    }

    @Test
    fun durationFallsBackToTrack() {
        val queue = Queue().append(first)
        val entry = queue.entries.first()
        val state = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = selectionFor(entry.id, first),
                status = SampleAudioStatus.Paused,
                positionMs = 10_000L,
                durationMs = null,
            ),
        )

        val resume = assertIs<LanjutkanState.Resume>(lanjutkanState(state, source = null))
        assertEquals(200_000L, resume.durationMs)
    }

    @Test
    fun playingOnlyWhenActive() {
        val queue = Queue().append(first)
        val entry = queue.entries.first()
        val playingState = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = selectionFor(entry.id, first),
                status = SampleAudioStatus.Playing,
            ),
        )
        val pausedState = playingState.copy(
            audio = playingState.audio.copy(status = SampleAudioStatus.Paused),
        )

        assertTrue(assertIs<LanjutkanState.Resume>(lanjutkanState(playingState, source = null)).playing)
        assertFalse(assertIs<LanjutkanState.Resume>(lanjutkanState(pausedState, source = null)).playing)
    }

    @Test
    fun unknownDurationGivesZeroFraction() {
        val unknown = LanjutkanState.Resume(
            track = first.copy(durationMs = null),
            positionMs = 45_000L,
            durationMs = null,
            playing = false,
            source = null,
        )
        val halfway = LanjutkanState.Resume(
            track = first,
            positionMs = 110_000L,
            durationMs = 220_000L,
            playing = true,
            source = null,
        )

        assertEquals(0f, unknown.fraction)
        assertEquals(0.5f, halfway.fraction)
    }

    @Test
    fun subtitleWithAndWithoutSource() {
        assertEquals("Senada · dari Daily Mix 1", lanjutkanSubtitle(first, "dari Daily Mix 1"))
        assertEquals("Senada", lanjutkanSubtitle(first, null))
    }

    @Test
    fun staleSelectionFallsBackToFirstEntryWithTrackDuration() {
        val queue = Queue().append(first).append(second)
        val state = PlaybackState(
            queue = queue,
            audio = SampleAudioState(
                selection = selectionFor(999L, second),
                status = SampleAudioStatus.Playing,
                positionMs = 50_000L,
                durationMs = 999_000L,
            ),
        )

        assertEquals(queue.playOrder.first(), lanjutkanEntry(state))
        val resume = assertIs<LanjutkanState.Resume>(lanjutkanState(state, source = null))
        assertEquals(first, resume.track)
        assertEquals(0L, resume.positionMs)
        assertEquals(first.durationMs, resume.durationMs)
        assertFalse(resume.playing)
    }

    @Test
    fun emptyQueueWithSampleSelectionIsWelcome() {
        val sample = SampleAudioSelection("Selepas Hujan", SampleAudioSource.Local, "file:///contoh.m4a")
        val state = PlaybackState(
            audio = SampleAudioState(
                selection = sample,
                status = SampleAudioStatus.Playing,
                positionMs = 4_000L,
                durationMs = 12_000L,
            ),
        )

        assertNull(lanjutkanEntry(state))
        assertEquals(LanjutkanState.Welcome, lanjutkanState(state, source = null))
    }

    @Test
    fun sameLanjutkanDisplayDeduplicatesWithinSecond() {
        val base = LanjutkanState.Resume(
            track = first,
            positionMs = 10_100L,
            durationMs = 200_000L,
            playing = true,
            source = PlaySource.Favorites,
        )

        assertTrue(sameLanjutkanDisplay(LanjutkanState.Welcome, LanjutkanState.Welcome))
        assertFalse(sameLanjutkanDisplay(LanjutkanState.Welcome, base))
        assertTrue(sameLanjutkanDisplay(base, base.copy(positionMs = 10_999L)))
        assertFalse(sameLanjutkanDisplay(base, base.copy(positionMs = 11_000L)))
        assertFalse(sameLanjutkanDisplay(base, base.copy(playing = false)))
        assertFalse(sameLanjutkanDisplay(base, base.copy(track = second)))
        assertFalse(sameLanjutkanDisplay(base, base.copy(durationMs = 180_000L)))
        assertFalse(sameLanjutkanDisplay(base, base.copy(source = PlaySource.Search)))
    }
}
