package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.app.AppLanguage
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink
import senada.catalog.TrackLink

class AppleMusicPlaylistReaderTest {
    @Test
    fun readsAnAlbumSongByItsTrackId() = runTest {
        val path = "/us/album/abbey-road-remastered/1441164426"
        HttpClient(MockEngine { request ->
            assertEquals("https://music.apple.com$path", request.url.toString())
            respond(ALBUM_PAGE)
        }).use { http ->
            val album = PlaylistLink.AppleMusic(path, "1441164426", isAlbum = true)
            val track = AppleMusicPlaylistReader(http).fetchTrack(TrackLink.AppleMusic("us", "1441164430", album))
            assertEquals("Come Together", track?.title)
            assertEquals(listOf("The Beatles"), track?.artists)
        }
    }

    @Test
    fun looksUpStandaloneSongInItsStorefront() = runTest {
        HttpClient(MockEngine { request ->
            assertEquals("itunes.apple.com", request.url.host)
            assertEquals("gb", request.url.parameters["country"])
            assertEquals("1441164430", request.url.parameters["id"])
            respond("""
                {"resultCount":1,"results":[{"kind":"song","trackId":1441164430,"trackName":"Come Together",
                "artistName":"The Beatles","collectionName":"Abbey Road","trackTimeMillis":258947}]}
            """.trimIndent())
        }).use { http ->
            val track = AppleMusicPlaylistReader(http).fetchTrack(TrackLink.AppleMusic("gb", "1441164430"))
            assertEquals("Come Together", track?.title)
            assertEquals(listOf("The Beatles"), track?.artists)
            assertEquals(258_947L, track?.durationMs)
        }
    }

    @Test
    fun readsPublicPlaylistMetadataAndReportsPartialPages() = runTest {
        HttpClient(MockEngine { request ->
            assertEquals("https://music.apple.com$PLAYLIST_PATH", request.url.toString())
            respond(PLAYLIST_PAGE)
        }).use { http ->
            val playlist = AppleMusicPlaylistReader(http).fetchPlaylist(PLAYLIST)
            assertEquals("Today’s Hits", playlist.name)
            assertFalse(playlist.complete)
            val track = playlist.tracks.single()
            assertEquals("1889992115", track.id)
            assertEquals("stupid song", track.title)
            assertEquals(listOf("Olivia Rodrigo"), track.artists)
            assertEquals("you seem pretty sad for a girl so in love", track.album)
            assertEquals(209_680L, track.durationMs)
        }
    }

    @Test
    fun readsAnAlbumWithMissingPerTrackAlbumMetadata() = runTest {
        HttpClient(MockEngine { respond(ALBUM_PAGE) }).use { http ->
            val link = PlaylistLink.AppleMusic("/us/album/abbey-road-remastered/1441164426", "1441164426", true)
            val album = AppleMusicPlaylistReader(http).fetchPlaylist(link)
            assertTrue(album.complete)
            assertEquals("Abbey Road (Remastered)", album.tracks.single().album)
            assertEquals(listOf("The Beatles"), album.tracks.single().artists)
        }
    }

    @Test
    fun reportsMissingPlaylistChangedPageAndNetworkFailure() = runTest {
        HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }).use { http ->
            val error = assertFailsWith<PlaylistImportException> { AppleMusicPlaylistReader(http).fetchPlaylist(PLAYLIST) }
            assertTrue(error.userMessage(AppLanguage.Indonesian).contains("publik"))
        }
        HttpClient(MockEngine { respond("<script id='serialized-server-data'>{}</script>") }).use { http ->
            val error = assertFailsWith<PlaylistImportException> { AppleMusicPlaylistReader(http).fetchPlaylist(PLAYLIST) }
            assertTrue(error.userMessage(AppLanguage.English).contains("format"))
        }
        HttpClient(MockEngine { error("Offline") }).use { http ->
            val error = assertFailsWith<PlaylistImportException> { AppleMusicPlaylistReader(http).fetchPlaylist(PLAYLIST) }
            assertTrue(error.userMessage(AppLanguage.English).contains("connect"))
        }
    }

    private companion object {
        const val PLAYLIST_ID = "pl.f4d106fed2bd41149aaacabb233eb5eb"
        const val PLAYLIST_PATH = "/us/playlist/todays-hits/$PLAYLIST_ID"
        val PLAYLIST = PlaylistLink.AppleMusic(PLAYLIST_PATH, PLAYLIST_ID, false)

        // Cuplikan serialized-server-data dari Today’s Hits (50 lagu).
        val PLAYLIST_PAGE = """
            <html><head><script id=schema:music-playlist type="application/ld+json">{"name":"Today’s Hits"}</script></head>
            <body><script type="application/json" id="serialized-server-data">
            {"data":[{"intent":{"contentDescriptor":{"kind":"playlist","identifiers":{"storeAdamID":"$PLAYLIST_ID"}}},
              "data":{"sections":[
                {"itemKind":"containerDetailHeaderLockup","items":[{"title":"Today’s Hits","trackCount":50}]},
                {"itemKind":"trackLockup","items":[{
                  "id":"track-lockup - $PLAYLIST_ID - 1889992115","title":"stupid song","duration":209680,
                  "contentDescriptor":{"kind":"song","identifiers":{"storeAdamID":"1889992115"}},
                  "artistName":"Olivia Rodrigo","subtitleLinks":[{"title":"Olivia Rodrigo"}],
                  "tertiaryLinks":[{"title":"you seem pretty sad for a girl so in love"}]
                }]},
                {"itemKind":"bubbleLockup","items":[{"title":"Olivia Rodrigo"}]}
              ]}
            }]}
            </script></body></html>
        """.trimIndent()

        // Cuplikan serialized-server-data dari Abbey Road (Remastered).
        val ALBUM_PAGE = """
            <script id='serialized-server-data' type='application/json'>
            {"data":[{"intent":{"contentDescriptor":{"kind":"album","identifiers":{"storeAdamID":"1441164426"}}},
              "data":{"sections":[
                {"itemKind":"containerDetailHeaderLockup","items":[{"title":"Abbey Road (Remastered)","trackCount":1}]},
                {"itemKind":"trackLockup","items":[{
                  "title":"Come Together","duration":258947,"artistName":"The Beatles",
                  "contentDescriptor":{"kind":"song","identifiers":{"storeAdamID":"1441164430"}},
                  "subtitleLinks":null,"tertiaryLinks":null
                }]}
              ]}
            }]}
            </script>
        """.trimIndent()
    }
}
