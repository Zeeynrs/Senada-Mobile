package senada.catalog.external

import io.ktor.client.HttpClient
import kotlinx.serialization.json.JsonObject
import senada.catalog.ExternalPlaylist
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistLink
import senada.catalog.TrackLink

/** Membaca metadata playlist dan album yang dirender di halaman publik Apple Music tanpa token. */
internal class AppleMusicPlaylistReader(http: HttpClient) {
    private val requests = PublicPlaylistRequests(http, "Apple Music")

    /** Membaca lagu di halaman album yang sudah didukung atau lewat lookup untuk tautan /song/. */
    suspend fun fetchTrack(link: TrackLink.AppleMusic): ExternalTrack? {
        link.album?.let { album -> return fetchPlaylist(album).tracks.firstOrNull { it.id == link.id } }
        val response = requests.parseObject(
            requests.read("https://itunes.apple.com/lookup?id=${link.id}&country=${link.storefront}"),
        )
        val song = response.objects("results").firstOrNull {
            it.text("kind") == "song" && it.number("trackId")?.toString() == link.id
        } ?: return null
        return ExternalTrack(
            id = link.id,
            title = song.text("trackName") ?: return null,
            artists = listOfNotNull(song.text("artistName")),
            album = song.text("collectionName").orEmpty(),
            durationMs = song.number("trackTimeMillis")?.takeIf { it > 0 },
        )
    }

    suspend fun fetchPlaylist(link: PlaylistLink.AppleMusic, limit: Int = PUBLIC_PLAYLIST_LIMIT): ExternalPlaylist {
        require(limit > 0)
        val html = requests.read("https://music.apple.com${link.path}")
        val script = SERVER_DATA.find(html)?.groupValues?.get(1) ?: throw requests.formatChanged()
        val document = requests.parseObject(script)
        val page = document.objects("data").firstOrNull { entry ->
            val descriptor = entry.obj("intent")?.obj("contentDescriptor")
            val kind = if (link.isAlbum) "album" else "playlist"
            descriptor?.text("kind") == kind && descriptor.obj("identifiers")?.text("storeAdamID") == link.id
        }?.obj("data") ?: throw requests.formatChanged()

        val sections = page.objects("sections")
        val header = sections.firstOrNull { it.text("itemKind") == "containerDetailHeaderLockup" }
            ?.objects("items")?.firstOrNull() ?: throw requests.formatChanged()
        val name = header.text("title") ?: throw requests.formatChanged()
        val expectedTracks = header.number("trackCount")?.takeIf { it >= 0 }
        if (expectedTracks == 0L) throw requests.empty()

        val songSections = sections.filter { it.text("itemKind") == "trackLockup" }
        if (songSections.isEmpty()) throw requests.formatChanged()
        val items = songSections.flatMap { it.objects("items") }
        val tracks = items.mapNotNull { parseTrack(it, name.takeIf { link.isAlbum }) }
        if (tracks.isEmpty()) throw requests.formatChanged()

        return ExternalPlaylist(
            id = link.id,
            name = name,
            tracks = tracks.take(limit),
            complete = tracks.size == items.size && tracks.size <= limit &&
                (expectedTracks == null || tracks.size.toLong() >= expectedTracks),
        )
    }

    private fun parseTrack(item: JsonObject, albumName: String?): ExternalTrack? {
        val id = item.obj("contentDescriptor")?.obj("identifiers")?.text("storeAdamID") ?: return null
        val title = item.text("title") ?: return null
        val artists = item.objects("subtitleLinks").mapNotNull { it.text("title") }
            .ifEmpty { listOfNotNull(item.text("artistName")) }
        return ExternalTrack(
            id = id,
            title = title,
            artists = artists,
            album = albumName ?: item.objects("tertiaryLinks").firstNotNullOfOrNull { it.text("title") }.orEmpty(),
            durationMs = item.number("duration")?.takeIf { it > 0 },
        )
    }

    private companion object {
        val SERVER_DATA = Regex(
            """<script\b[^>]*\bid\s*=\s*["']serialized-server-data["'][^>]*>([\s\S]*?)</script\s*>""",
            RegexOption.IGNORE_CASE,
        )
    }
}
