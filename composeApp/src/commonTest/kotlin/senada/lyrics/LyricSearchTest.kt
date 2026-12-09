package senada.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.encodedPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import senada.catalog.ExternalTrack
import senada.catalog.matchExternalTrack
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.MatchCandidate
import senada.lyrics.sources.LyricsSourceException
import senada.lyrics.sources.NetEaseSource
import senada.model.Track

class LyricSearchTest {
    @Test
    fun queryAcceptsAFragmentAndRejectsShortNoise() {
        assertEquals("under the blue sky", lyricSearchQuery("  “under the blue sky”  "))
        assertEquals("星の光", lyricSearchQuery("星の光"))
        assertNull(lyricSearchQuery("hi"))
        assertNull(lyricSearchQuery("---"))
    }

    @Test
    fun excerptMatchesAcrossLinesRegardlessOfCaseAndPunctuation() {
        assertEquals(
            "Cahaya, kau datang! Di sore yang panjang.",
            lyricSearchExcerpt("cahaya KAU datang di sore", "Cahaya, kau datang!\nDi sore yang panjang.\nSendiri"),
        )
        assertNull(lyricSearchExcerpt("the sky", "Breathe skyline"))
        assertEquals("仰いだ星の光を浴びる", lyricSearchExcerpt("星の光", "仰いだ星の光を浴びる"))
    }

    @Test
    fun searchesTheLyricsIndexAndReturnsOnlySongsWithMatchingLyrics() = runTest {
        val engine = MockEngine { request ->
            assertEquals("music.163.com", request.url.host)
            assertEquals("1006", request.url.parameters["type"])
            assertEquals("under the blue sky", request.url.parameters["s"])
            respond("""
                {"code":200,"result":{"songs":[
                  {"id":11,"name":"First Light","duration":185000,"artists":[{"name":"Echo"}],"lyrics":{"txt":"We met under the blue sky.\nEverything was quiet."}},
                  {"id":12,"name":"First Light","artists":[{"name":"Echo"}],"lyrics":["We met under the blue sky."]},
                  {"id":13,"name":"Blue Sky","artists":[{"name":"Cloud"}],"lyrics":{"txt":"I never saw the sun."}},
                  {"id":14,"name":"Incomplete","lyrics":{"txt":"Under the blue sky"}}
                ]}}
            """.trimIndent())
        }
        HttpClient(engine).use { http ->
            val hit = NetEaseSource(http).searchByLyrics("under the blue sky").single()
            assertEquals("First Light", hit.song.title)
            assertEquals(listOf("Echo"), hit.song.artists)
            assertEquals(185_000L, hit.song.durationMs)
            assertEquals("We met under the blue sky.", hit.excerpt)
        }
    }

    @Test
    fun providerErrorIsDistinctFromNoMatchingSongs() = runTest {
        HttpClient(MockEngine { respond("""{"code":503,"result":{}}""") }).use { http ->
            assertFailsWith<LyricsSourceException> { NetEaseSource(http).searchByLyrics("under the blue sky") }
        }
        HttpClient(MockEngine { respond("""{"code":200,"result":{"songCount":0}}""") }).use { http ->
            assertEquals(emptyList(), NetEaseSource(http).searchByLyrics("under the blue sky"))
        }
    }

    @Test
    fun unavailableIndexFallsBackToCatalogSongsWithConfirmedLyrics() = runTest {
        val real = Track("yt:track:real", "First Light", listOf("Echo"), source = "ytmusic")
        val unrelated = Track("yt:track:extra", "Under the Blue Sky", listOf("Other"), source = "ytmusic")
        val result = searchLyricMatches(
            fragment = "under the blue sky",
            searchIndex = { throw LyricsSourceException("netease", "unavailable") },
            searchCatalog = { listOf(unrelated, real) },
            loadLyrics = { track ->
                if (track == real) LyricsDocument.Plain(listOf("We met under the blue sky."))
                else LyricsDocument.Plain(listOf("The night was bright."))
            },
        ).single()
        assertEquals(real, result.playableTrack)
        assertEquals("We met under the blue sky.", result.excerpt)
    }

    @Test
    fun catalogLyricsAllowAnArtistAliasButRejectASongByAnUnrelatedArtist() = runTest {
        val track = Track("yt:track:real", "First Light", listOf("The Echo"), source = "ytmusic")
        val unrelated = """{"trackName":"First Light","artistName":"Cloud","plainLyrics":"Wrong song."}"""
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath.endsWith("/get") -> respond(unrelated)
                request.url.parameters["artist_name"] != null -> respond("[$unrelated]")
                else -> respond("""
                    [
                      $unrelated,
                      {"trackName":"First Light","artistName":"Echo","plainLyrics":"We met under the blue sky."}
                    ]
                """.trimIndent())
            }
        }
        HttpClient(engine).use { http ->
            assertEquals(
                LyricsDocument.Plain(listOf("We met under the blue sky.")),
                LyricsRepository(http).getForLyricSearch(track),
            )
        }
    }

    @Test
    fun strictPlaybackMatchRejectsTheSameTitleByAnUnrelatedArtist() = runTest {
        val cases = listOf(
            Triple("First Light", "Echo", "Cloud"),
            Triple("Frozen", "Madonna", "A"),
            Triple("Black Sabbath", "Black Sabbath", "Another Band"),
        )
        for ((title, artist, otherArtist) in cases) {
            val song = ExternalTrack("netease:1", title, listOf(artist), durationMs = 185_000)
            val unrelated = Track("yt:track:other", title, listOf(otherArtist), song.durationMs, source = "ytmusic")
            val searcher = CandidateSearcher { _, _ -> listOf(MatchCandidate(unrelated, "MUSIC_VIDEO_TYPE_ATV")) }
            assertNull(matchExternalTrack(song, searcher, strictMetadata = true), "$title by $otherArtist")
        }
    }

    @Test
    fun aSlowCatalogCandidateDoesNotDiscardAnAlreadyVerifiedResult() = runTest {
        val confirmed = Track("yt:track:confirmed", "First Light", listOf("Echo"), source = "ytmusic")
        val slow = confirmed.copy(id = "yt:track:slow", title = "Second Light")
        val hits = searchLyricMatches(
            fragment = "under the blue sky",
            searchIndex = { emptyList() },
            searchCatalog = { listOf(confirmed, slow) },
            loadLyrics = { track ->
                if (track == slow) awaitCancellation()
                LyricsDocument.Plain(listOf("We met under the blue sky."))
            },
        )

        assertEquals(confirmed, hits.single().playableTrack)
    }

    @Test
    fun failedCatalogLookupDoesNotMasqueradeAsNoResults() = runTest {
        assertFailsWith<IllegalStateException> {
            searchLyricMatches(
                fragment = "under the blue sky",
                searchIndex = { emptyList() },
                searchCatalog = { error("Catalog unavailable") },
                loadLyrics = { LyricsDocument.Unavailable },
            )
        }
    }
}
