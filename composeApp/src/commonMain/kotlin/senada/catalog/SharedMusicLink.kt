package senada.catalog

import io.ktor.http.Url
import io.ktor.http.encodedPath

/** Tujuan tautan musik yang dikirim ke Senada. */
internal sealed interface SharedMusicLink {
    data class Import(val url: String, val link: PlaylistLink) : SharedMusicLink
    data class Track(val link: TrackLink) : SharedMusicLink
    data class Short(val url: String) : SharedMusicLink
}

/** Identitas lagu dari tautan asli, sebelum metadata dibaca. */
internal sealed interface TrackLink {
    data class YouTube(val videoId: String) : TrackLink

    sealed interface External : TrackLink
    data class Spotify(val id: String) : External
    data class AppleMusic(val storefront: String, val id: String, val album: PlaylistLink.AppleMusic? = null) : External
    data class Deezer(val id: String) : External
}

/** Mengambil tautan musik pertama yang didukung dari teks berbagi. */
internal fun parseSharedMusicLink(text: String): SharedMusicLink? =
    MUSIC_LINK_TOKEN.findAll(text).firstNotNullOfOrNull { match ->
        classifyMusicLink(match.groupValues[1].trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}', '\'', '’'))
    }

internal fun classifyMusicLink(input: String): SharedMusicLink? {
    if (input.startsWith("spotify:", ignoreCase = true)) return classifySpotifyLink(input)
    val webLink = if (input.startsWith("https://", true) || input.startsWith("http://", true)) input else "https://$input"
    val url = parseMusicWebUrl(webLink) ?: return null
    val path = url.encodedPath.removeSuffix("/")

    return when (url.host.lowercase()) {
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be" ->
            classifyYouTubeLink(webLink, url, path)
        "open.spotify.com" -> classifySpotifyLink(webLink)
        in SPOTIFY_SHORT_HOSTS -> webLink.toSecureShortLink().takeIf { SPOTIFY_SHORT_PATH.matches(path) }
        "music.apple.com" -> appleTrack(url, path)?.let(SharedMusicLink::Track) ?: importLink(webLink)
        "deezer.com", "www.deezer.com" -> {
            val match = DEEZER_PATH_REGEX.matchEntire(path)
            if (match?.groupValues?.get(1) == "track") {
                SharedMusicLink.Track(TrackLink.Deezer(match.groupValues[2]))
            } else importLink(webLink)
        }
        "link.deezer.com", "deezer.page.link" -> {
            val short = (parsePlaylistLink(webLink) as? PlaylistLinkParseResult.Valid)?.link as? PlaylistLink.DeezerShort
            short?.let { SharedMusicLink.Short(it.url) }
        }
        else -> null
    }
}

private fun classifyYouTubeLink(input: String, url: Url, path: String): SharedMusicLink? {
    val videoId = when {
        url.host.equals("youtu.be", true) -> path.removePrefix("/").takeIf(VIDEO_ID::matches) ?: return null
        path == "/watch" -> url.parameters["v"]?.takeIf(VIDEO_ID::matches)
        path == "/playlist" || YOUTUBE_BROWSE_PLAYLIST_REGEX.matches(path) || YOUTUBE_BROWSE_ALBUM_REGEX.matches(path) ->
            return importLink(input)
        else -> return null
    }
    return importLink(input) ?: videoId?.let { SharedMusicLink.Track(TrackLink.YouTube(it)) }
}

private fun classifySpotifyLink(input: String): SharedMusicLink? {
    val match = matchSpotifyItem(input) ?: return null
    val (kind, id) = match.destructured
    return if (kind.equals("track", true)) SharedMusicLink.Track(TrackLink.Spotify(id)) else importLink(input)
}

private fun appleTrack(url: Url, path: String): TrackLink.AppleMusic? {
    val storefront = path.removePrefix("/").substringBefore('/').lowercase()
    val song = APPLE_SONG_PATH.matchEntire(path)
    if (song != null) return TrackLink.AppleMusic(storefront, song.groupValues[1])

    val album = APPLE_PATH_REGEX.matchEntire(path) ?: return null
    val (kind, albumId) = album.destructured
    if (kind != "album" || !PUBLIC_NUMERIC_ID_REGEX.matches(albumId)) return null
    val trackId = url.parameters.getAll("i")?.singleOrNull()?.takeIf(PUBLIC_NUMERIC_ID_REGEX::matches) ?: return null
    return TrackLink.AppleMusic(storefront, trackId, PlaylistLink.AppleMusic(path, albumId, isAlbum = true))
}

private fun importLink(input: String): SharedMusicLink.Import? {
    val parsed = parsePlaylistLink(input) as? PlaylistLinkParseResult.Valid ?: return null
    return SharedMusicLink.Import(input, parsed.link)
}

private fun String.toSecureShortLink(): SharedMusicLink.Short =
    SharedMusicLink.Short("https://" + substringAfter("://"))

private val MUSIC_LINK_TOKEN = Regex(
    """(?:^|[\s(\[{"'“‘<])((?:https?://|spotify:|(?:[a-z0-9-]+\.)+[a-z]{2,}/)[^\s<>"“”]+)""",
    RegexOption.IGNORE_CASE,
)
private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")
private val APPLE_SONG_PATH = Regex("""/[A-Za-z]{2}/song/(?:[^/]+/)?([1-9][0-9]{0,18})/?""")
internal val SPOTIFY_SHORT_HOSTS = setOf("spotify.link", "spotify.app.link", "spoti.fi")
private val SPOTIFY_SHORT_PATH = Regex("""/[A-Za-z0-9_-]{1,100}""")
