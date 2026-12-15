package senada.catalog.external

import io.ktor.client.HttpClient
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
import senada.catalog.SharedMusicLink
import senada.resources.Res
import senada.resources.playlist_deezer_short_unavailable

/** Membaca playlist, album, dan lagu publik lewat API Deezer tanpa kunci API. */
internal class DeezerPlaylistReader(private val http: HttpClient) {
    private val requests = PublicPlaylistRequests(http, "Deezer")

    suspend fun resolve(link: PlaylistLink.DeezerLink): PlaylistLink.DeezerLink {
        if (link !is PlaylistLink.DeezerShort) return link
        return when (val resolved = (resolveMusicShortLink(http, link.url) as? SharedMusicLink.Import)?.link) {
            is PlaylistLink.Deezer -> resolved
            is PlaylistLink.DeezerAlbum -> resolved
            else -> throw shortLinkUnavailable()
        }
    }

    suspend fun fetchPlaylist(link: PlaylistLink.DeezerLink, limit: Int = PUBLIC_PLAYLIST_LIMIT): ExternalPlaylist {
        return when (val directLink = resolve(link)) {
            is PlaylistLink.Deezer -> fetchCollection("playlist", directLink.playlistId, limit)
            is PlaylistLink.DeezerAlbum -> fetchCollection("album", directLink.albumId, limit)
            is PlaylistLink.DeezerShort -> throw shortLinkUnavailable()
        }
    }

    suspend fun fetchTrack(trackId: String): ExternalTrack? =
        parseTrack(readJson("https://api.deezer.com/track/$trackId"))?.takeIf { it.id == trackId }

    private suspend fun fetchCollection(kind: String, id: String, limit: Int): ExternalPlaylist {
        require(limit > 0)
        val playlistUrl = "https://api.deezer.com/$kind/$id"
        val playlist = readJson(playlistUrl)
        if ((playlist["public"] as? JsonPrimitive)?.booleanOrNull == false) throw requests.notFound()
        if (playlist.number("id")?.toString() != id) throw requests.formatChanged()
        val name = playlist.text("title") ?: throw requests.formatChanged()
        val albumName = name.takeIf { kind == "album" }
        var total = playlist.number("nb_tracks")?.takeIf { it >= 0 }
        var page = playlist.obj("tracks") ?: throw requests.formatChanged()
        val tracks = mutableListOf<ExternalTrack>()
        var index = 0
        var complete = true

        while (true) {
            val rows = page["data"] as? JsonArray ?: throw requests.formatChanged()
            val pageTracks = rows.filterIsInstance<JsonObject>().mapNotNull { parseTrack(it, albumName) }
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
            index = if (next == null) nextIndex else parseNextIndex(next, "/$kind/$id/tracks", nextIndex)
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

    private fun parseTrack(track: JsonObject, albumName: String? = null): ExternalTrack? {
        val id = track.number("id")?.takeIf { it > 0 } ?: return null
        val title = track.text("title") ?: return null
        return ExternalTrack(
            id = id.toString(),
            title = title,
            artists = listOfNotNull(track.obj("artist")?.text("name")),
            album = albumName ?: track.obj("album")?.text("title").orEmpty(),
            durationMs = track.number("duration")?.takeIf { it in 1..Long.MAX_VALUE / 1_000 }?.times(1_000),
        )
    }

    private fun parseNextIndex(next: String, trackPath: String, expectedIndex: Int): Int {
        val url = runCatching { Url(next) }.getOrNull() ?: throw requests.formatChanged()
        val index = url.parameters["index"]?.toIntOrNull()
        if (url.host != "api.deezer.com" || url.encodedPath != trackPath || index != expectedIndex) {
            throw requests.formatChanged()
        }
        return index
    }

    private fun shortLinkUnavailable() = PlaylistImportException(UiText.Resource(Res.string.playlist_deezer_short_unavailable))

    private companion object {
        const val MAX_TRACK_OFFSET = 2_000
    }
}
