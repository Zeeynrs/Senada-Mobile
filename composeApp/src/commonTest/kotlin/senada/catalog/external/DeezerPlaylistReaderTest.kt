package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import senada.app.AppLanguage
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink

class DeezerPlaylistReaderTest {
    @Test
    fun readsAStandaloneTrackUsingTheSameMetadataAsPlaylistRows() = runTest {
        HttpClient(MockEngine { request ->
            assertEquals("https://api.deezer.com/track/3135553", request.url.toString())
            respond("""{"id":3135553,"title":"One More Time","duration":320,
                "artist":{"name":"Daft Punk"},"album":{"title":"Discovery"}}""")
        }).use { http ->
            val track = DeezerPlaylistReader(http).fetchTrack("3135553")
            assertEquals("One More Time", track?.title)
            assertEquals(listOf("Daft Punk"), track?.artists)
            assertEquals(320_000L, track?.durationMs)
        }
    }

    @Test
    fun readsTracksFromAnAlbum() = runTest {
        HttpClient(MockEngine { request ->
            assertEquals("https://api.deezer.com/album/302127", request.url.toString())
            respond("""{"id":302127,"title":"Discovery","nb_tracks":1,"tracks":{"data":[
                {"id":3135553,"title":"One More Time","artist":{"name":"Daft Punk"}}
            ]}}""")
        }).use { http ->
            val album = DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.DeezerAlbum("302127"))
            assertEquals("Discovery", album.name)
            assertEquals("Discovery", album.tracks.single().album)
            assertEquals("One More Time", album.tracks.single().title)
            assertTrue(album.complete)
        }
    }

    @Test
    fun followsPublicApiPaginationAndPreservesTrackOrder() = runTest {
        val requests = mutableListOf<String>()
        HttpClient(MockEngine { request ->
            requests += request.url.toString()
            when (requests.size) {
                1 -> respond(DETAIL)
                2 -> respond(SECOND_PAGE)
                3 -> respond(THIRD_PAGE)
                else -> error("Unexpected request")
            }
        }).use { http ->
            val playlist = DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.Deezer(ID))
            assertTrue(playlist.complete)
            assertEquals("Top USA", playlist.name)
            assertEquals(listOf("Choosin' Texas", "Boston", "All I Want for Christmas Is You"), playlist.tracks.map { it.title })
            assertEquals(listOf("Ella Langley"), playlist.tracks.first().artists)
            assertEquals("Choosin' Texas", playlist.tracks.first().album)
            assertEquals(232_000L, playlist.tracks.first().durationMs)
            assertEquals(listOf(API, "$API/tracks?index=1", "$API/tracks?index=2"), requests)
        }
    }

    @Test
    fun resolvesBothShortDomainsBeforeReadingPlaylist() = runTest {
        for (hostAndPath in listOf("link.deezer.com/s/example", "deezer.page.link/example")) {
            val short = "https://$hostAndPath"
            HttpClient(MockEngine { request ->
                when (request.url.toString()) {
                    short -> {
                        val target = if ("/s/" in short) {
                            "https://link.deezer.com/?dest=https%3A%2F%2Fwww.deezer.com%2Fplaylist%2F$ID"
                        } else {
                            "https://www.deezer.com/en/playlist/$ID"
                        }
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
                    }
                    API -> respond(DETAIL)
                    "$API/tracks?index=1" -> respond(SECOND_PAGE)
                    "$API/tracks?index=2" -> respond(THIRD_PAGE)
                    else -> error("Unexpected URL: ${request.url}")
                }
            }).use { http ->
                assertEquals(3, DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.DeezerShort(short)).tracks.size)
            }
        }
    }

    @Test
    fun rejectsPaginationLinksOutsideTheExpectedPlaylist() = runTest {
        val requests = mutableListOf<String>()
        HttpClient(MockEngine { request ->
            requests += request.url.toString()
            if (requests.size == 1) {
                respond(DETAIL)
            } else {
                respond(SECOND_PAGE.replace("api.deezer.com", "example.test"))
            }
        }).use { http ->
            assertFailsWith<PlaylistImportException> {
                DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.Deezer(ID))
            }
            assertEquals(listOf(API, "$API/tracks?index=1"), requests)
        }
    }

    @Test
    fun rejectsPrivatePlaylistsAndChangedDataWithLocalizedErrors() = runTest {
        val responses = listOf(
            """{"error":{"type":"DataException","message":"no data","code":800}}""" to "public",
            """{"id":$ID,"title":"Private","public":false}""" to "public",
            """{"id":$ID,"title":"Top USA","public":true,"tracks":{"data":{}}}""" to "format",
        )
        for ((body, message) in responses) {
            HttpClient(MockEngine { respond(body) }).use { http ->
                val error = assertFailsWith<PlaylistImportException> {
                    DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.Deezer(ID))
                }
                assertTrue(error.userMessage(AppLanguage.English).contains(message))
            }
        }
    }

    @Test
    fun rejectsOffServiceRedirectsWithoutFetchingThem() = runTest {
        val requests = mutableListOf<String>()
        val short = "https://link.deezer.com/example"
        HttpClient(MockEngine { request ->
            requests += request.url.toString()
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://example.test/playlist/$ID"))
        }).use { http ->
            val error = assertFailsWith<PlaylistImportException> {
                DeezerPlaylistReader(http).fetchPlaylist(PlaylistLink.DeezerShort(short))
            }
            assertTrue(error.userMessage(AppLanguage.English).contains("short link"))
            assertEquals(listOf(short), requests)
        }
    }

    private companion object {
        const val ID = "1313621735"
        const val API = "https://api.deezer.com/playlist/$ID"

        // Cuplikan Top USA dari endpoint playlist dan endpoint tracks.
        const val DETAIL = """{"id":$ID,"title":"Top USA","public":true,"nb_tracks":3,"tracks":{"data":[
            {"id":3602074142,"title":"Choosin' Texas","duration":232,"artist":{"name":"Ella Langley"},"album":{"title":"Choosin' Texas"}}
        ]}}"""
        const val SECOND_PAGE = """{"data":[
            {"id":3895241341,"title":"Boston","duration":170,"artist":{"name":"STELLA LEFTY"},"album":{"title":"Boston"}}
        ],"total":3,"next":"$API/tracks?limit=1&index=2"}"""
        const val THIRD_PAGE = """{"data":[
            {"id":62710442,"title":"All I Want for Christmas Is You","duration":241,"artist":{"name":"Mariah Carey"},"album":{"title":"Merry Christmas"}}
        ],"total":3}"""
    }
}
