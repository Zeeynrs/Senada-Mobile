package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import senada.app.UiText
import senada.catalog.ExternalPlaylist
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink
import senada.catalog.PlaylistLinkParseResult
import senada.catalog.parsePlaylistLink
import senada.resources.Res
import senada.resources.playlist_deezer_short_unavailable

/** Membaca playlist publik lewat API Deezer tanpa kunci API. */
internal class DeezerPlaylistReader(private val http: HttpClient) {
    private val requests = PublicPlaylistRequests(http, "Deezer")

    suspend fun fetchPlaylist(link: PlaylistLink.DeezerLink, limit: Int = PUBLIC_PLAYLIST_LIMIT): ExternalPlaylist {
        val directLink = when (link) {
            is PlaylistLink.Deezer -> link
            is PlaylistLink.DeezerShort -> resolveShortLink(link)
        }
        return fetchPlaylist(directLink, limit)
    }

    private suspend fun fetchPlaylist(link: PlaylistLink.Deezer, limit: Int): ExternalPlaylist {
        require(limit > 0)
        val id = link.playlistId
        val playlistUrl = "https://api.deezer.com/playlist/$id"
        val playlist = readJson(playlistUrl)
        if ((playlist["public"] as? JsonPrimitive)?.booleanOrNull == false) throw requests.notFound()
        if (playlist.number("id")?.toString() != id) throw requests.formatChanged()
        val name = playlist.text("title") ?: throw requests.formatChanged()
        var total = playlist.number("nb_tracks")?.takeIf { it >= 0 }
        var page = playlist.obj("tracks") ?: throw requests.formatChanged()
        val tracks = mutableListOf<ExternalTrack>()
        var index = 0
        var complete = true

        while (true) {
            val rows = page["data"] as? JsonArray ?: throw requests.formatChanged()
            val pageTracks = rows.filterIsInstance<JsonObject>().mapNotNull(::parseTrack)
            if (pageTracks.size != rows.size) complete = false
            tracks += pageTracks.take(limit - tracks.size)
            val nextIndex = index + rows.size
            val next = page.text("next")
            val hasMore = next != null || (total != null && nextIndex < total)
            if (tracks.size == limit) {
                complete = complete && !hasMore && tracks.size == nextIndex
                break
            }
            if (!hasMore) break
            if (rows.isEmpty() || nextIndex > MAX_TRACK_OFFSET) throw requests.formatChanged()

            // Payload playlist bisa menghilangkan `next`; lanjutkan dari jumlah baris yang sudah dibaca.
            index = if (next == null) nextIndex else parseNextIndex(next, id, nextIndex)
            page = readJson("$playlistUrl/tracks?index=$index")
            total = page.number("total")?.takeIf { it >= 0 } ?: total
        }
        if (tracks.isEmpty()) {
            if (!complete) throw requests.formatChanged()
            throw requests.empty()
        }
        return ExternalPlaylist(id = id, name = name, tracks = tracks, complete = complete)
    }

    private suspend fun readJson(url: String): JsonObject {
        val body = requests.parseObject(requests.read(url))
        val error = body.obj("error") ?: return body
        throw when (error.number("code")) {
            100L, 200L, 800L -> requests.notFound()
            4L -> requests.rateLimited()
            else -> requests.formatChanged()
        }
    }

    private fun parseTrack(track: JsonObject): ExternalTrack? {
        val id = track.number("id")?.takeIf { it > 0 } ?: return null
        val title = track.text("title") ?: return null
        return ExternalTrack(
            id = id.toString(),
            title = title,
            artists = listOfNotNull(track.obj("artist")?.text("name")),
            album = track.obj("album")?.text("title").orEmpty(),
            durationMs = track.number("duration")?.takeIf { it in 1..Long.MAX_VALUE / 1_000 }?.times(1_000),
        )
    }

    private fun parseNextIndex(next: String, id: String, expectedIndex: Int): Int {
        val url = runCatching { Url(next) }.getOrNull() ?: throw requests.formatChanged()
        val index = url.parameters["index"]?.toIntOrNull()
        if (url.host != "api.deezer.com" || url.encodedPath != "/playlist/$id/tracks" || index != expectedIndex) {
            throw requests.formatChanged()
        }
        return index
    }

    // Tujuan redirect diperiksa sebelum membuka tautan pendek berikutnya.
    private suspend fun resolveShortLink(link: PlaylistLink.DeezerShort): PlaylistLink.Deezer =
        http.config { followRedirects = false }.use { redirectHttp ->
            val shortLinkRequests = PublicPlaylistRequests(redirectHttp, "Deezer")
            var current = link
            repeat(MAX_REDIRECTS) {
                val response = shortLinkRequests.fetchRedirect(current.url)
                if (response.status.value !in REDIRECT_CODES) {
                    if (response.status.value == 429) throw requests.rateLimited()
                    throw shortLinkUnavailable()
                }
                val location = response.headers[HttpHeaders.Location] ?: throw shortLinkUnavailable()
                val target = when {
                    location.startsWith("//") -> "https:$location"
                    location.startsWith("/") -> "https://${Url(current.url).host}$location"
                    else -> location
                }
                if (!target.startsWith("https://", ignoreCase = true)) throw shortLinkUnavailable()
                val redirect = runCatching { Url(target) }.getOrNull() ?: throw shortLinkUnavailable()
                // Tautan /s/ bisa mengarah ke halaman perantara Deezer dengan tujuan web di parameter dest.
                val destination = if (redirect.host == "link.deezer.com" && redirect.encodedPath == "/" &&
                    redirect.protocol == URLProtocol.HTTPS && redirect.port == URLProtocol.HTTPS.defaultPort &&
                    redirect.user == null && redirect.password == null
                ) redirect.parameters["dest"] ?: target else target
                val parsed = (parsePlaylistLink(destination) as? PlaylistLinkParseResult.Valid)?.link
                when (parsed) {
                    is PlaylistLink.Deezer -> return@use parsed
                    is PlaylistLink.DeezerShort -> current = parsed
                    else -> throw shortLinkUnavailable()
                }
            }
            throw shortLinkUnavailable()
        }

    private fun shortLinkUnavailable() = PlaylistImportException(UiText.Resource(Res.string.playlist_deezer_short_unavailable))

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 5
        const val MAX_TRACK_OFFSET = 2_000
    }
}
