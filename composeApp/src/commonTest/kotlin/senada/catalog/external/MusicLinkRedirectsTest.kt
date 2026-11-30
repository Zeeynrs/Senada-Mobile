package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import senada.catalog.SharedMusicLink
import senada.catalog.TrackLink

class MusicLinkRedirectsTest {
    @Test
    fun resolvesSpotifyRedirectChainAndClassifiesTheDestination() = runTest {
        val short = "https://spotify.link/first"
        val intermediate = "https://spotify.app.link/first?_p=abc"
        val second = "https://spotify.app.link/second"
        val track = "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=share"
        HttpClient(MockEngine { request ->
            assertEquals(HttpMethod.Head, request.method)
            val location = when (request.url.toString()) {
                short -> intermediate
                intermediate -> "/second"
                second -> track
                else -> error("Only short URLs should be requested")
            }
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))
        }).use { http ->
            assertEquals(
                SharedMusicLink.Track(TrackLink.Spotify("4cOdK2wGLETKBW3PvgPWqT")),
                resolveMusicShortLink(http, short),
            )
        }
    }

    @Test
    fun resolvesDeezerInterstitialToAStandaloneTrack() = runTest {
        val short = "https://link.deezer.com/s/abc"
        HttpClient(MockEngine { request ->
            assertEquals(short, request.url.toString())
            val location = "https://link.deezer.com/?dest=https%3A%2F%2Fwww.deezer.com%2Fen%2Ftrack%2F3135553"
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))
        }).use { http ->
            assertEquals(SharedMusicLink.Track(TrackLink.Deezer("3135553")), resolveMusicShortLink(http, short))
        }
    }

    @Test
    fun doesNotFollowRedirectsOutsideTheSharingService() = runTest {
        val short = "https://spotify.link/abc"
        HttpClient(MockEngine { request ->
            assertEquals(short, request.url.toString())
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://link.deezer.com/s/other"))
        }).use { http ->
            assertNull(resolveMusicShortLink(http, short))
        }
    }
}
