package senada.catalog

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.UiText
import senada.resources.Res
import senada.resources.playlist_link_apple_invalid
import senada.resources.playlist_link_deezer_invalid
import senada.resources.playlist_link_empty
import senada.resources.playlist_link_spotify_invalid_id
import senada.resources.playlist_link_spotify_only_playlists
import senada.resources.playlist_link_spotify_short
import senada.resources.playlist_link_spotify_unsupported
import senada.resources.playlist_link_unknown
import senada.resources.playlist_link_yt_account
import senada.resources.playlist_link_yt_invalid_id
import senada.resources.playlist_link_yt_missing_id
import senada.resources.playlist_link_yt_mix
import senada.resources.playlist_link_yt_not_playlist

/** Tautan playlist atau album yang siap dibaca dari layanan asal. */
internal sealed interface PlaylistLink {
    data class YouTubeMusic(val playlistId: String) : PlaylistLink
    data class YouTubeAlbum(val browseId: String) : PlaylistLink
    data class Spotify(val playlistId: String) : PlaylistLink
    data class SpotifyAlbum(val albumId: String) : PlaylistLink
    data class AppleMusic(val path: String, val id: String, val isAlbum: Boolean) : PlaylistLink
    sealed interface DeezerLink : PlaylistLink
    data class Deezer(val playlistId: String) : DeezerLink
    data class DeezerAlbum(val albumId: String) : DeezerLink
    data class DeezerShort(val url: String) : DeezerLink
}

/** Hasil validasi tautan playlist dari kolom input. */
internal sealed interface PlaylistLinkParseResult {
    data class Valid(val link: PlaylistLink) : PlaylistLinkParseResult
    data class Invalid(val uiText: UiText) : PlaylistLinkParseResult {
        constructor(message: String) : this(UiText.Raw(message))

        fun message(language: AppLanguage = AppStrings.currentLanguage): String = uiText.resolve(language)

        val message: String get() = message()
    }
}

/** Kegagalan saat membaca playlist atau mencocokkannya dengan pesan sesuai bahasa aktif. */
internal open class PlaylistImportException(
    internal val uiText: UiText,
    cause: Throwable? = null,
) : Exception(uiText.resolve(), cause) {
    constructor(userMessage: String, cause: Throwable? = null) : this(UiText.Raw(userMessage), cause)

    open fun userMessage(language: AppLanguage = AppStrings.currentLanguage): String = uiText.resolve(language)

    open val userMessage: String get() = userMessage()
}

/**
 * Mengurai tautan YouTube Music, Spotify, Apple Music, dan Deezer dari teks yang ditempel.
 */
internal fun parsePlaylistLink(input: String): PlaylistLinkParseResult {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) {
        return PlaylistLinkParseResult.Invalid(UiText.Resource(Res.string.playlist_link_empty))
    }

    val publicMusicUrl = PUBLIC_MUSIC_URL_REGEX.find(trimmed)?.groupValues?.get(1)
    if (publicMusicUrl != null) {
        return parsePublicMusicLink(publicMusicUrl)
    }

    val spotifyUri = SPOTIFY_URI_REGEX.find(trimmed)
    val spotifyUrl = if (spotifyUri == null) SPOTIFY_URL_REGEX.find(trimmed) else null
    val spotifyMatch = spotifyUri ?: spotifyUrl
    if (spotifyMatch != null) {
        val kind = spotifyMatch.groupValues[1].lowercase()
        val id = spotifyMatch.groupValues[2]
        if (kind != "playlist" && kind != "album") {
            return PlaylistLinkParseResult.Invalid(
                UiText.Resource(Res.string.playlist_link_spotify_only_playlists),
            )
        }
        if (id.length != SPOTIFY_ID_LENGTH) {
            return PlaylistLinkParseResult.Invalid(
                UiText.Resource(Res.string.playlist_link_spotify_invalid_id),
            )
        }
        return PlaylistLinkParseResult.Valid(
            if (kind == "album") PlaylistLink.SpotifyAlbum(id) else PlaylistLink.Spotify(id),
        )
    }

    if (SPOTIFY_SHORT_LINK_REGEX.containsMatchIn(trimmed)) {
        return PlaylistLinkParseResult.Invalid(
            UiText.Resource(Res.string.playlist_link_spotify_short),
        )
    }
    if (SPOTIFY_DOMAIN_OR_SCHEME_REGEX.containsMatchIn(trimmed)) {
        return PlaylistLinkParseResult.Invalid(
            UiText.Resource(Res.string.playlist_link_spotify_unsupported),
        )
    }

    val ytMatch = YOUTUBE_URL_REGEX.find(trimmed)
    if (ytMatch != null) {
        return parseYouTubePlaylistUrl(ytMatch.groupValues[1])
    }

    return PlaylistLinkParseResult.Invalid(
        UiText.Resource(Res.string.playlist_link_unknown),
    )
}

private fun parsePublicMusicLink(rawUrl: String): PlaylistLinkParseResult {
    val urlText = if (rawUrl.startsWith("https://", true) || rawUrl.startsWith("http://", true)) rawUrl else "https://$rawUrl"
    val url = parseMusicWebUrl(urlText)
    val host = url?.host?.lowercase()
    val invalidResource = if (host == "music.apple.com" || rawUrl.contains("music.apple.com", ignoreCase = true)) {
        Res.string.playlist_link_apple_invalid
    } else {
        Res.string.playlist_link_deezer_invalid
    }
    val invalid = PlaylistLinkParseResult.Invalid(UiText.Resource(invalidResource))
    if (url == null) return invalid

    val path = url.encodedPath
    val link = when (host) {
        "music.apple.com" -> {
            val match = APPLE_PATH_REGEX.matchEntire(path) ?: return invalid
            val id = match.groupValues[2]
            val isAlbum = match.groupValues[1] == "album"
            if (isAlbum) {
                if (!PUBLIC_NUMERIC_ID_REGEX.matches(id) || "i" in url.parameters) return invalid
            } else if (!APPLE_PLAYLIST_ID_REGEX.matches(id)) {
                return invalid
            }
            PlaylistLink.AppleMusic(path, id, isAlbum)
        }
        "deezer.com", "www.deezer.com" -> {
            val match = DEEZER_PATH_REGEX.matchEntire(path) ?: return invalid
            val (kind, id) = match.destructured
            when (kind) {
                "playlist" -> PlaylistLink.Deezer(id)
                "album" -> PlaylistLink.DeezerAlbum(id)
                else -> return invalid
            }
        }
        "link.deezer.com", "deezer.page.link" -> {
            if (!DEEZER_SHORT_PATH_REGEX.matches(path)) return invalid
            val query = urlText.substringBefore('#').substringAfter('?', "")
            PlaylistLink.DeezerShort("https://$host$path" + if (query.isEmpty()) "" else "?$query")
        }
        else -> return invalid
    }
    return PlaylistLinkParseResult.Valid(link)
}

private fun parseYouTubePlaylistUrl(rawUrl: String): PlaylistLinkParseResult {
    val noFragment = rawUrl.substringBefore('#')
    val pathPart = noFragment.substringBefore('?')
    val queryPart = noFragment.substringAfter('?', "")
    val withoutScheme = pathPart.substringAfter("://", pathPart)
    val path = if ('/' in withoutScheme) "/" + withoutScheme.substringAfter('/') else "/"
    val queryParams = parseQueryParams(queryPart)

    if ("list" in queryParams) {
        val rawList = queryParams["list"].orEmpty()
        if (rawList.isBlank()) {
            return PlaylistLinkParseResult.Invalid(UiText.Resource(Res.string.playlist_link_yt_missing_id))
        }
        return validateYouTubePlaylistId(rawList)
    }

    val browseMatch = YOUTUBE_BROWSE_PLAYLIST_REGEX.matchEntire(path)
    if (browseMatch != null) {
        return validateYouTubePlaylistId(browseMatch.groupValues[1])
    }
    val albumMatch = YOUTUBE_BROWSE_ALBUM_REGEX.matchEntire(path)
    if (albumMatch != null) {
        return PlaylistLinkParseResult.Valid(PlaylistLink.YouTubeAlbum(albumMatch.groupValues[1]))
    }

    return PlaylistLinkParseResult.Invalid(
        UiText.Resource(Res.string.playlist_link_yt_not_playlist),
    )
}

private fun validateYouTubePlaylistId(rawId: String): PlaylistLinkParseResult {
    val normalized = if (rawId.startsWith("VL") && rawId.length > 2) rawId.substring(2) else rawId
    if (!YOUTUBE_PLAYLIST_ID_REGEX.matches(normalized)) {
        return PlaylistLinkParseResult.Invalid(UiText.Resource(Res.string.playlist_link_yt_invalid_id))
    }
    if (normalized.uppercase() in YT_ACCOUNT_LISTS) {
        return PlaylistLinkParseResult.Invalid(
            UiText.Resource(Res.string.playlist_link_yt_account),
        )
    }
    if (isYouTubeMixPlaylist(normalized)) {
        return PlaylistLinkParseResult.Invalid(
            UiText.Resource(Res.string.playlist_link_yt_mix),
        )
    }
    return PlaylistLinkParseResult.Valid(PlaylistLink.YouTubeMusic(normalized))
}

/** Mix/radio pribadi YouTube (`RD…` selain playlist editorial `RDCLAK…`) berubah per pendengar. */
internal fun isYouTubeMixPlaylist(playlistId: String): Boolean {
    val cleanId = playlistId.trim().removePrefix("VL")
    return cleanId.startsWith("RD", ignoreCase = true) &&
        !cleanId.startsWith("RDCLAK", ignoreCase = true)
}

private fun parseQueryParams(query: String): Map<String, String> {
    if (query.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val eq = pair.indexOf('=')
        val key = percentDecode(if (eq >= 0) pair.substring(0, eq) else pair)
        val value = percentDecode(if (eq >= 0) pair.substring(eq + 1) else "")
        out[key] = value
    }
    return out
}

private fun percentDecode(input: String): String {
    if ('%' !in input) return input
    val bytes = ArrayList<Byte>(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '%' && i + 2 < input.length) {
            val hi = input[i + 1].digitToIntOrNull(16)
            val lo = input[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                bytes.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        bytes.addAll(ch.toString().encodeToByteArray().toList())
        i++
    }
    return bytes.toByteArray().decodeToString()
}

internal fun parseMusicWebUrl(input: String): Url? = runCatching { Url(input) }.getOrNull()?.takeIf {
    (it.protocol == URLProtocol.HTTPS || it.protocol == URLProtocol.HTTP) &&
        it.port == it.protocol.defaultPort && it.user == null && it.password == null
}

/** Memastikan satu rujukan Spotify utuh, termasuk jenis dan panjang ID-nya. */
internal fun matchSpotifyItem(input: String): MatchResult? {
    val item = input.substringBefore('#').substringBefore('?').removeSuffix("/")
    val match = SPOTIFY_URI_REGEX.matchEntire(item) ?: SPOTIFY_URL_REGEX.matchEntire(item)
    return match?.takeIf { it.groupValues[2].length == SPOTIFY_ID_LENGTH }
}

private const val SPOTIFY_ID_LENGTH = 22
private val YT_ACCOUNT_LISTS = setOf("LM", "LL", "WL", "SE")

private val PUBLIC_MUSIC_URL_REGEX = Regex(
    """(?:^|\s)((?:https?://)?(?:music\.apple\.com|(?:www\.)?deezer\.com|link\.deezer\.com|deezer\.page\.link)(?=$|[/\s?#])[^\s]*)""",
    RegexOption.IGNORE_CASE,
)
internal val APPLE_PATH_REGEX = Regex("""/[a-zA-Z]{2}/(playlist|album)/(?:[^/]+/)?([^/]+)/?""")
private val APPLE_PLAYLIST_ID_REGEX = Regex("""pl\.[A-Za-z0-9_-]{1,100}""")
internal val PUBLIC_NUMERIC_ID_REGEX = Regex("""[1-9][0-9]{0,18}""")
internal val DEEZER_PATH_REGEX = Regex("""/(?:[A-Za-z]{2}(?:-[A-Za-z]{2})?/)?(playlist|album|track)/([1-9][0-9]{0,18})/?""")
private val DEEZER_SHORT_PATH_REGEX = Regex("""/(?:s/)?[A-Za-z0-9_-]{1,100}/?""")

private val SPOTIFY_URI_REGEX = Regex(
    """(?:^|\s)spotify:(?:user:[^:\s]+:)?(playlist|album|track|artist|episode|show):([A-Za-z0-9]+)(?=$|[\s?#])""",
    RegexOption.IGNORE_CASE,
)
private val SPOTIFY_URL_REGEX = Regex(
    """(?:^|\s)(?:https?://)?open\.spotify\.com/(?:intl-[a-zA-Z0-9-]+/)?(?:embed/)?(?:user/[^/\s]+/)?(playlist|album|track|artist|episode|show)/([A-Za-z0-9]+)(?=$|[/\s?#])""",
    RegexOption.IGNORE_CASE,
)
private val SPOTIFY_SHORT_LINK_REGEX = Regex(
    """(?:^|\s)(?:https?://)?(?:spotify\.(?:app\.)?link|spoti\.fi)/[^\s]+""",
    RegexOption.IGNORE_CASE,
)
private val SPOTIFY_DOMAIN_OR_SCHEME_REGEX = Regex(
    """(?:^|\s)(?:(?:https?://)?open\.spotify\.com(?:/|$|\s)|spotify:)""",
    RegexOption.IGNORE_CASE,
)
private val YOUTUBE_URL_REGEX = Regex(
    """(?:^|\s)((?:https?://)?(?:music\.youtube\.com|www\.youtube\.com|youtube\.com|m\.youtube\.com|youtu\.be)(?:/[^\s]*|\?[^\s]*))""",
    RegexOption.IGNORE_CASE,
)
internal val YOUTUBE_BROWSE_PLAYLIST_REGEX = Regex("""^/browse/VL([A-Za-z0-9_-]{2,})/?$""")
internal val YOUTUBE_BROWSE_ALBUM_REGEX = Regex("""^/browse/(MPRE[A-Za-z0-9_-]+)/?$""")
private val YOUTUBE_PLAYLIST_ID_REGEX = Regex("""^[A-Za-z0-9_-]{2,}$""")
