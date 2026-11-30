package senada.catalog

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.MatchCandidate
import senada.model.Track

class SharedTrackResolverTest {
    private val playable = Track("yt:track:dQw4w9WgXcQ", "Never Gonna Give You Up", listOf("Rick Astley"), source = "ytmusic")
    private val metadata = ExternalTrack("source-id", playable.title, playable.artists)

    @Test
    fun resolvesYouTubeDirectlyByVideoId() = runTest {
        val resolver = SharedTrackResolver(
            youTubeTrack = { id -> playable.takeIf { id == "dQw4w9WgXcQ" } },
            externalTrack = { error("YouTube links already have a video ID") },
            searcher = CandidateSearcher { _, _ -> error("YouTube links do not need search") },
        )
        assertEquals(playable, resolver.resolve(TrackLink.YouTube("dQw4w9WgXcQ")))
    }

    @Test
    fun matchesMetadataForEachExternalService() = runTest {
        for (link in listOf(
            TrackLink.Spotify("4cOdK2wGLETKBW3PvgPWqT"),
            TrackLink.AppleMusic("us", "1441164427"),
            TrackLink.Deezer("3135553"),
        )) {
            val resolver = SharedTrackResolver(
                youTubeTrack = { error("External links need a match") },
                externalTrack = { input -> metadata.takeIf { input == link } },
                searcher = CandidateSearcher { query, _ ->
                    if (query == "rick astley never gonna give you up") listOf(MatchCandidate(playable)) else emptyList()
                },
            )
            assertEquals(playable, resolver.resolve(link))
        }
    }

    @Test
    fun returnsNullWhenNoCandidateMatches() = runTest {
        val resolver = SharedTrackResolver(
            youTubeTrack = { null },
            externalTrack = { metadata },
            searcher = CandidateSearcher { _, _ ->
                listOf(MatchCandidate(playable.copy(title = "Different track", artists = listOf("Different artist"))))
            },
        )
        assertNull(resolver.resolve(TrackLink.Deezer("3135553")))
    }
}
