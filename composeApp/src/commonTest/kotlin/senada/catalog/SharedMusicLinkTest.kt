package senada.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SharedMusicLinkTest {
    @Test
    fun extractsFirstSupportedLinkFromTextAndKeepsTrackingParameters() {
        val url = "https://open.spotify.com/intl-id/track/4cOdK2wGLETKBW3PvgPWqT?si=abc"
        assertEquals(
            SharedMusicLink.Track(TrackLink.Spotify("4cOdK2wGLETKBW3PvgPWqT")),
            parseSharedMusicLink("Check https://example.com/ first. Try ($url), too!"),
        )
        val playlist = "https://music.youtube.com/playlist?list=PLabc_123&si=abc"
        assertEquals(playlist, assertIs<SharedMusicLink.Import>(parseSharedMusicLink("Listen here: <$playlist>.")).url)
    }

    @Test
    fun classifiesPlaylistsAndAlbumsForEachService() {
        for (url in listOf(
            "https://www.youtube.com/playlist?list=PLabc_123",
            "https://music.youtube.com/browse/VLPLabc_123",
            "https://music.youtube.com/browse/MPREb_album123",
            "https://music.youtube.com/playlist?list=OLAK5uy_abc",
            "https://youtu.be/dQw4w9WgXcQ?list=PLabc_123",
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc",
            "https://open.spotify.com/album/6dVIqQ8qmQ5GBnJ9shOYGE",
            "https://music.apple.com/id/playlist/mix/pl.u-abc_123?ls=1",
            "https://music.apple.com/id/album/abbey-road/1441164426",
            "https://www.deezer.com/id/playlist/123?utm_source=share",
            "https://www.deezer.com/en-us/album/302127",
        )) {
            assertEquals(url, assertIs<SharedMusicLink.Import>(parseSharedMusicLink(url), url).url)
        }
    }

    @Test
    fun classifiesSingleTracksWithTheirStableIds() {
        for ((text, expected) in listOf(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc" to TrackLink.YouTube("dQw4w9WgXcQ"),
            "https://m.youtube.com/watch?feature=shared&v=dQw4w9WgXcQ" to TrackLink.YouTube("dQw4w9WgXcQ"),
            "youtu.be/dQw4w9WgXcQ?t=10" to TrackLink.YouTube("dQw4w9WgXcQ"),
            "https://youtu.be/dQw4w9WgXcQ?list=RDAMVMabc" to TrackLink.YouTube("dQw4w9WgXcQ"),
            "spotify:track:4cOdK2wGLETKBW3PvgPWqT" to TrackLink.Spotify("4cOdK2wGLETKBW3PvgPWqT"),
            "https://music.apple.com/gb/album/abbey-road/1441164426?i=1441164427&at=abc" to
                TrackLink.AppleMusic("gb", "1441164427", PlaylistLink.AppleMusic("/gb/album/abbey-road/1441164426", "1441164426", true)),
            "https://music.apple.com/us/song/come-together/1441164427?ls=1" to
                TrackLink.AppleMusic("us", "1441164427"),
            "https://www.deezer.com/id/track/3135553?utm_source=share" to TrackLink.Deezer("3135553"),
        )) {
            assertEquals(SharedMusicLink.Track(expected), parseSharedMusicLink(text), text)
        }
    }

    @Test
    fun recognizesShortLinksWhoseDestinationNeedsResolving() {
        for (url in listOf(
            "https://spotify.link/Abc123",
            "https://spotify.app.link/Abc123?_p=abc",
            "https://spoti.fi/Abc123",
            "https://link.deezer.com/s/Abc123?ref=share",
            "https://deezer.page.link/Abc123",
        )) {
            assertEquals(SharedMusicLink.Short(url), parseSharedMusicLink(url), url)
        }
    }

    @Test
    fun rejectsUnsupportedContentAndMisleadingHosts() {
        for (text in listOf(
            "Just some text",
            "https://www.youtube.com/@artist?list=PLabc_123",
            "https://youtu.be/too-short",
            "https://youtube.com/watch?v=dQw4w9WgXcQ/something",
            "https://open.spotify.com/artist/0gxyHStUsqpMadRV0Di1Qt",
            "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT/extra",
            "https://music.apple.com/us/artist/artist/1234",
            "https://music.apple.com/us/album/album/1234?i=",
            "https://www.deezer.com/en/artist/123",
            "https://link.deezer.com/",
            "https://open.spotify.com.example.com/track/4cOdK2wGLETKBW3PvgPWqT",
            "https://youtube.com:99/watch?v=dQw4w9WgXcQ",
            "https://music.apple.com@evil.test/us/song/test/1234",
            "https://evil.test/?url=https://youtu.be/dQw4w9WgXcQ",
        )) {
            assertNull(parseSharedMusicLink(text), text)
        }
    }
}
