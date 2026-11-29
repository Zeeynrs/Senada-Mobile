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
        val first = "https://rr1.googlevideo.com/videoplayback?expire=1&ei=a&itag=251&clen=100&lmt=7&sig=x"
        val renewed = "https://rr5.googlevideo.com/videoplayback?expire=2&ei=b&lmt=7&sig=y&clen=100&itag=251"
        val dataSaver = "https://rr5.googlevideo.com/videoplayback?expire=2&itag=249&clen=50&lmt=7"
        val reencoded = "https://rr5.googlevideo.com/videoplayback?itag=251&clen=101&lmt=9"
        val dubbed = "https://rr5.googlevideo.com/videoplayback?itag=251&clen=100&lmt=7&xtags=acont%3Ddubbed"

        assertEquals("yt:track:a#251#100#7", streamCacheKey("yt:track:a", first))
        assertEquals(streamCacheKey("yt:track:a", first), streamCacheKey("yt:track:a", renewed))
        assertEquals("yt:track:a#249#50#7", streamCacheKey("yt:track:a", dataSaver))
        assertEquals("yt:track:a#251#101#9", streamCacheKey("yt:track:a", reencoded))
        assertEquals("yt:track:a#251#100#7#acont=dubbed", streamCacheKey("yt:track:a", dubbed))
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
                allowPreload = entry.track.id != "yt:track:c",
            )
        }
        playback.add(Track("yt:track:a", "A", listOf("Senada"), source = "ytmusic"))
        playback.add(Track("yt:track:b", "B", listOf("Senada"), source = "ytmusic"))
        playback.add(Track("yt:track:c", "C", listOf("Senada"), source = "ytmusic"))
        playback.resume()
        runCurrent()
        playback.next()
        runCurrent()

        // C was resolved with data saver on, so nothing is fetched ahead for it.
        assertEquals(listOf("yt:track:b#251"), output.preloads.map { it.cacheKey })
    }
}
