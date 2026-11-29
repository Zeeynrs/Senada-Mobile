package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import senada.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class AudioCacheKeyTest {
    @Test
    fun streamKeyStaysTheSameAcrossFreshlySignedUrlsButFollowsTheFormat() {
        val first = "https://rr1.googlevideo.com/videoplayback?expire=1&ei=a&itag=251&sig=x"
        val renewed = "https://rr5.googlevideo.com/videoplayback?expire=2&ei=b&sig=y&itag=251"
        val dataSaver = "https://rr5.googlevideo.com/videoplayback?expire=2&itag=249"

        assertEquals("yt:track:a#251", streamCacheKey("yt:track:a", first))
        assertEquals(streamCacheKey("yt:track:a", first), streamCacheKey("yt:track:a", renewed))
        assertEquals("yt:track:a#249", streamCacheKey("yt:track:a", dataSaver))
        assertNull(streamCacheKey("yt:track:a", "https://example.invalid/audio.m4a"))
        assertNull(streamCacheKey("yt:track:a", "::not a url"))
    }

    @Test
    fun thePrefetchedNextStreamIsPreloaded() = runTest {
        val output = FakeAudioOutput()
        val playback = PlaybackController(output, backgroundScope) { entry ->
            SampleAudioSelection(
                entry.track.title, SampleAudioSource.YouTubeMusic, "https://audio/${entry.id}", entry.id,
                cacheKey = "${entry.track.id}#251",
            )
        }
        playback.add(Track("yt:track:a", "A", listOf("Senada"), source = "ytmusic"))
        playback.add(Track("yt:track:b", "B", listOf("Senada"), source = "ytmusic"))
        playback.resume()
        runCurrent()

        assertEquals(listOf("yt:track:b#251"), output.preloads.map { it.cacheKey })
    }
}
