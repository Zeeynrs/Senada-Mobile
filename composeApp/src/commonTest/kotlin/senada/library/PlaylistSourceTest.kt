package senada.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistLink
import senada.catalog.PlaylistLinkParseResult
import senada.catalog.parsePlaylistLink

class PlaylistSourceTest {
    @Test
    fun sourceLinkRoundTripsThroughTheParser() {
        val links = listOf(
            PlaylistLink.YouTubeMusic("PLabcdefghijklmnop"),
            PlaylistLink.YouTubeAlbum("MPREb_abc123"),
            PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"),
            PlaylistLink.SpotifyAlbum("4aawyAB9vmqN3uQ7FjRGTy"),
            PlaylistLink.AppleMusic("/us/album/x/1440857781", "1440857781", isAlbum = true),
            PlaylistLink.AppleMusic("/id/playlist/mix/pl.u-abc_123", "pl.u-abc_123", isAlbum = false),
            PlaylistLink.Deezer("908622995"),
            PlaylistLink.DeezerAlbum("302127"),
        )
        links.forEach {
            assertEquals(PlaylistLinkParseResult.Valid(it), parsePlaylistLink(it.sourceLink()))
        }
    }

    @Test
    fun appleAlbumFromTwoCountriesHasOneKey() {
        assertEquals(
            sourceKeyOf("https://music.apple.com/us/album/x/1440857781"),
            sourceKeyOf("https://music.apple.com/id/album/y/1440857781"),
        )
        assertEquals(
            "apple:playlist:pl.u-abc_123",
            sourceKeyOf("https://music.apple.com/id/playlist/mix/pl.u-abc_123"),
        )
    }

    @Test
    fun desktopSpotifyUriAndWebLinkShareAKey() {
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", sourceKeyOf("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", sourceKeyOf("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=x"))
    }

    @Test
    fun blankOrBadSourceHasNoKey() {
        assertNull(sourceKeyOf(""))
        assertNull(sourceKeyOf("   "))
        assertNull(sourceKeyOf("not a link"))
        assertNull(PlaylistLink.DeezerShort("https://link.deezer.com/s/ABC12").sourceKey())
        assertEquals(
            "https://link.deezer.com/s/ABC12",
            PlaylistLink.DeezerShort("https://link.deezer.com/s/ABC12").sourceLink(),
        )
    }

    @Test
    fun sourceUrisUseDesktopFormat() {
        val t = ExternalTrack("123", "Evaluasi", listOf("Hindia"))
        assertEquals("spotify:track:123", t.sourceUri(PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M")))
        assertEquals("spotify:track:123", t.sourceUri(PlaylistLink.SpotifyAlbum("4aawyAB9vmqN3uQ7FjRGTy")))
        assertEquals("apple:track:123", t.sourceUri(PlaylistLink.AppleMusic("/us/album/x/1", "1", true)))
        assertEquals("deezer:track:123", t.sourceUri(PlaylistLink.Deezer("908622995")))
        assertEquals("deezer:track:123", t.sourceUri(PlaylistLink.DeezerAlbum("302127")))
        assertFailsWith<IllegalStateException> {
            t.sourceUri(PlaylistLink.YouTubeMusic("PLabcdefghijklmnop"))
        }
    }
}
