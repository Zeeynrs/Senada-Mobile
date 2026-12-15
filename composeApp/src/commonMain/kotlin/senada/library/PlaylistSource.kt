package senada.library

import senada.catalog.ExternalTrack
import senada.catalog.PlaylistLink
import senada.catalog.PlaylistLinkParseResult
import senada.catalog.parsePlaylistLink

/** Tautan kanonis yang disimpan pada kolom `playlist.source`. */
internal fun PlaylistLink.sourceLink(): String = when (this) {
    is PlaylistLink.YouTubeMusic -> "https://music.youtube.com/playlist?list=$playlistId"
    is PlaylistLink.YouTubeAlbum -> "https://music.youtube.com/browse/$browseId"
    is PlaylistLink.Spotify -> "https://open.spotify.com/playlist/$playlistId"
    is PlaylistLink.SpotifyAlbum -> "https://open.spotify.com/album/$albumId"
    is PlaylistLink.AppleMusic -> "https://music.apple.com${if (path.startsWith("/")) path else "/$path"}"
    is PlaylistLink.Deezer -> "https://www.deezer.com/playlist/$playlistId"
    is PlaylistLink.DeezerAlbum -> "https://www.deezer.com/album/$albumId"
    is PlaylistLink.DeezerShort -> url
}

/** Kunci identitas sumber untuk mengenali tautan yang menunjuk ke playlist atau album yang sama. */
internal fun PlaylistLink.sourceKey(): String? = when (this) {
    is PlaylistLink.YouTubeMusic -> "yt:playlist:$playlistId"
    is PlaylistLink.YouTubeAlbum -> "yt:album:$browseId"
    is PlaylistLink.Spotify -> "spotify:playlist:$playlistId"
    is PlaylistLink.SpotifyAlbum -> "spotify:album:$albumId"
    is PlaylistLink.AppleMusic -> if (isAlbum) "apple:album:$id" else "apple:playlist:$id"
    is PlaylistLink.Deezer -> "deezer:playlist:$playlistId"
    is PlaylistLink.DeezerAlbum -> "deezer:album:$albumId"
    is PlaylistLink.DeezerShort -> null
}

/** Mengambil kunci sumber dari tautan atau URI tersimpan, atau null bila kosong/tidak valid. */
internal fun sourceKeyOf(source: String): String? {
    if (source.isBlank()) return null
    val parsed = parsePlaylistLink(source) as? PlaylistLinkParseResult.Valid ?: return null
    return parsed.link.sourceKey()
}

/** URI lagu asal dalam format yang sama dengan Senada desktop. */
internal fun ExternalTrack.sourceUri(link: PlaylistLink): String = when (link) {
    is PlaylistLink.Spotify, is PlaylistLink.SpotifyAlbum -> "spotify:track:$id"
    is PlaylistLink.AppleMusic -> "apple:track:$id"
    is PlaylistLink.DeezerLink -> "deezer:track:$id"
    is PlaylistLink.YouTubeMusic, is PlaylistLink.YouTubeAlbum ->
        error("YouTube tracks already carry yt:track: ids")
}
