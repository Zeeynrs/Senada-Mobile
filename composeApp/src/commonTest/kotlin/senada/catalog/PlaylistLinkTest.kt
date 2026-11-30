package senada.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PlaylistLinkTest {
    @Test
    fun parsesAppleMusicPlaylistsAndAlbums() {
        val inputs = listOf(
            "https://music.apple.com/id/playlist/mix/pl.u-abc_123?ls=1" to
                PlaylistLink.AppleMusic("/id/playlist/mix/pl.u-abc_123", "pl.u-abc_123", false),
            "music.apple.com/us/album/abbey-road/1441164426" to
                PlaylistLink.AppleMusic("/us/album/abbey-road/1441164426", "1441164426", true),
        )
        for ((input, expected) in inputs) {
            assertEquals(PlaylistLinkParseResult.Valid(expected), parsePlaylistLink(input))
        }
    }

    @Test
    fun parsesDeezerPlaylistsAndShortLinks() {
        for (input in listOf("https://www.deezer.com/id/playlist/123?utm_source=share", "deezer.com/playlist/123")) {
            assertEquals(PlaylistLinkParseResult.Valid(PlaylistLink.Deezer("123")), parsePlaylistLink(input))
        }
        for (hostAndPath in listOf("link.deezer.com/s/ABC12", "deezer.page.link/ABC12")) {
            val url = "https://$hostAndPath?ref=share"
            assertEquals(PlaylistLinkParseResult.Valid(PlaylistLink.DeezerShort(url)), parsePlaylistLink(url))
        }
    }

    @Test
    fun parsesAlbumsForThePlaylistImportDialog() {
        val cases = listOf(
            "https://music.youtube.com/browse/MPREb_album123" to PlaylistLink.YouTubeAlbum("MPREb_album123"),
            "https://open.spotify.com/album/6dVIqQ8qmQ5GBnJ9shOYGE" to PlaylistLink.SpotifyAlbum("6dVIqQ8qmQ5GBnJ9shOYGE"),
            "spotify:album:6dVIqQ8qmQ5GBnJ9shOYGE" to PlaylistLink.SpotifyAlbum("6dVIqQ8qmQ5GBnJ9shOYGE"),
            "https://www.deezer.com/en-us/album/302127" to PlaylistLink.DeezerAlbum("302127"),
        )
        for ((url, expected) in cases) {
            assertEquals(PlaylistLinkParseResult.Valid(expected), parsePlaylistLink(url), url)
        }
    }

    @Test
    fun rejectsInvalidAppleAndDeezerLinks() {
        val inputs = listOf(
            "https://music.apple.com/us/playlist/mix/123",
            "https://music.apple.com/us/playlist/mix/pl.",
            "https://music.apple.com/us/album/abbey-road/1441164426?i=1441164430",
            "https://music.apple.com.evil.test/us/playlist/mix/pl.abc",
            "https://music.apple.com@evil.test/us/playlist/mix/pl.abc",
            "https://deezer.com/en/track/123",
            "https://deezer.com/en/playlist/123abc",
            "https://deezer.com/en/playlist/000",
            "https://link.deezer.com/",
            "https://deezer.page.link.evil.test/a",
        )
        for (input in inputs) {
            assertIs<PlaylistLinkParseResult.Invalid>(parsePlaylistLink(input), input)
        }
    }

    @Test
    fun parsesYouTubeAndYouTubeMusicPlaylistLinks() {
        val cases = listOf(
            "https://music.youtube.com/playlist?list=PLabc123_XYZ&si=shareToken" to "PLabc123_XYZ",
            "https://www.youtube.com/playlist?list=PLabc123_XYZ" to "PLabc123_XYZ",
            "https://m.youtube.com/playlist?list=PLabc123_XYZ" to "PLabc123_XYZ",
            "music.youtube.com/playlist?list=PLabc123_XYZ" to "PLabc123_XYZ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc123_XYZ" to "PLabc123_XYZ",
            "https://youtu.be/dQw4w9WgXcQ?list=PLabc123_XYZ" to "PLabc123_XYZ",
            "https://music.youtube.com/playlist?list=RDCLAK5uy_editorial123" to "RDCLAK5uy_editorial123",
            "https://music.youtube.com/playlist?list=VLPLabc123_XYZ" to "PLabc123_XYZ",
            "https://music.youtube.com/browse/VLPLabc123_XYZ" to "PLabc123_XYZ",
        )
        for ((input, expectedId) in cases) {
            val result = parsePlaylistLink(input)
            val valid = assertIs<PlaylistLinkParseResult.Valid>(result, "Seharusnya valid: $input")
            assertEquals(PlaylistLink.YouTubeMusic(expectedId), valid.link, input)
        }
    }

    @Test
    fun parsesSpotifyPlaylistLinksAndIntlPrefixes() {
        val id = "37i9dQZF1DXcBWIGoYBM5M"
        val cases = listOf(
            "https://open.spotify.com/playlist/$id",
            "https://open.spotify.com/playlist/$id?si=abc123",
            "https://open.spotify.com/intl-id/playlist/$id?si=abc123",
            "https://open.spotify.com/intl-pt-br/playlist/$id",
            "https://open.spotify.com/intl-en/embed/playlist/$id",
            "https://open.spotify.com/embed/playlist/$id",
            "open.spotify.com/playlist/$id",
            "spotify:playlist:$id",
            "  https://open.spotify.com/playlist/$id  ",
        )
        for (input in cases) {
            val result = parsePlaylistLink(input)
            val valid = assertIs<PlaylistLinkParseResult.Valid>(result, "Seharusnya valid: $input")
            assertEquals(PlaylistLink.Spotify(id), valid.link, input)
        }
    }

    @Test
    fun rejectsAccountListsMixesAndNonPlaylistLinksWithIndonesianMessages() {
        val accountLists = listOf(
            "https://music.youtube.com/playlist?list=LM",
            "https://www.youtube.com/playlist?list=WL",
            "https://www.youtube.com/playlist?list=LL",
            "https://music.youtube.com/playlist?list=SE",
        )
        for (link in accountLists) {
            val invalid = assertIs<PlaylistLinkParseResult.Invalid>(parsePlaylistLink(link), link)
            assertTrue(invalid.message.contains("sign-in", ignoreCase = true), invalid.message)
            assertTrue(invalid.message(senada.app.AppLanguage.Indonesian).contains("login", ignoreCase = true))
        }

        val mix = assertIs<PlaylistLinkParseResult.Invalid>(
            parsePlaylistLink("https://music.youtube.com/watch?v=abc&list=RDAMVMabc"),
        )
        assertTrue(mix.message.contains("Mix", ignoreCase = true), mix.message)

        val unsupported = listOf(
            "",
            "   ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M",
            "https://open.spotify.com/playlist/terlaluPendek",
            "https://spotify.link/abc123",
            "https://example.com/playlist?list=PLabc123",
            "https://notyoutube.com/playlist?list=PLabc123",
            "bukan tautan",
        )
        for (link in unsupported) {
            val invalid = assertIs<PlaylistLinkParseResult.Invalid>(parsePlaylistLink(link), link)
            assertTrue(invalid.message.isNotBlank(), link)
        }
    }
}
