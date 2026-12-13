package senada.app.tabs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.library.ListenPeriod
import senada.library.ListeningArtist
import senada.library.ListeningSummary
import senada.library.ListeningTrack
import senada.model.Track

class ProfileRulesTest {
    @Test
    fun topTracksCapAtFive() {
        val tracks = (1..7).map { index ->
            ListeningTrack(
                track = sampleTrack("t$index", "Song $index", "Artist $index"),
                plays = 20 - index,
                listenedMs = (20 - index) * 180_000L,
            )
        }
        val result = profileTopTracks(summary(tracks = tracks))
        assertEquals(PROFILE_TOP_TRACKS, result.size)
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), result.map { it.track.id })
    }

    @Test
    fun topArtistsCapAtEight() {
        val artists = (1..12).map { index ->
            ListeningArtist(
                name = "Artist $index",
                plays = 30 - index,
                listenedMs = (30 - index) * 180_000L,
                track = sampleTrack("a$index", "Track $index", "Artist $index"),
            )
        }
        val result = profileTopArtists(summary(artists = artists))
        assertEquals(PROFILE_TOP_ARTISTS, result.size)
        assertEquals((1..8).map { "Artist $it" }, result.map { it.name })
    }

    @Test
    fun nullSummaryGivesEmptyShelves() {
        assertEquals(emptyList(), profileTopTracks(null))
        assertEquals(emptyList(), profileTopArtists(null))
    }

    @Test
    fun zeroSummaryIsEmptyCard() {
        assertTrue(profileCardEmpty(summary(listenedMs = 0L, plays = 0)))
    }

    @Test
    fun nullSummaryIsNotEmptyCard() {
        assertFalse(profileCardEmpty(null))
    }

    @Test
    fun listenedSummaryIsNotEmptyCard() {
        assertFalse(profileCardEmpty(summary(listenedMs = 60_000L, plays = 1)))
        assertFalse(profileCardEmpty(summary(listenedMs = 0L, plays = 1)))
        assertFalse(profileCardEmpty(summary(listenedMs = 1_000L, plays = 0)))
    }

    @Test
    fun hoursAndMinutesSplit() {
        assertEquals(0L to 41L, hoursAndMinutes(2_486_000L))
        assertEquals(2L to 30L, hoursAndMinutes(9_000_000L))
        assertEquals(0L to 0L, hoursAndMinutes(0L))
    }

    @Test
    fun parseListenPeriodFallsBackToMonth() {
        assertEquals(ListenPeriod.Year, parseListenPeriod("Year"))
        assertEquals(ListenPeriod.Week, parseListenPeriod("Week"))
        assertEquals(ListenPeriod.All, parseListenPeriod("All"))
        assertEquals(ListenPeriod.Month, parseListenPeriod(null))
        assertEquals(ListenPeriod.Month, parseListenPeriod(""))
        assertEquals(ListenPeriod.Month, parseListenPeriod("Decade"))
    }

    @Test
    fun knownArtistsNeedNoLookup() {
        val artists = (1..3).map { index ->
            ListeningArtist(
                name = "Artist $index",
                plays = 10 - index,
                listenedMs = (10 - index) * 180_000L,
                track = sampleTrack("k$index", "Track $index", "Artist $index"),
            )
        }
        val knownNames = setOf("Artist 1", "Artist 2")

        val queued = artistsToResolve(
            artists = artists,
            known = { it.name in knownNames },
            saveData = false,
            visible = true,
        )
        assertEquals(listOf("Artist 3"), queued.map { it.name })

        assertEquals(
            emptyList(),
            artistsToResolve(artists = artists, known = { it.name in knownNames }, saveData = true, visible = true),
        )
        assertEquals(
            emptyList(),
            artistsToResolve(artists = artists, known = { it.name in knownNames }, saveData = false, visible = false),
        )

        val localArtist = ListeningArtist(
            name = "Local Artist",
            plays = 1,
            listenedMs = 60_000L,
            track = Track(id = "local:1", title = "Demo", artists = listOf("Local Artist"), source = "demo"),
        )
        assertEquals(
            listOf("Artist 3"),
            artistsToResolve(artists + localArtist, known = { it.name in knownNames }, saveData = false, visible = true)
                .map { it.name },
        )
    }

    private fun sampleTrack(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artists = listOf(artist),
        durationMs = 180_000L,
        source = "ytm",
    )

    private fun summary(
        listenedMs: Long = 180_000L,
        plays: Int = 1,
        tracks: List<ListeningTrack> = emptyList(),
        artists: List<ListeningArtist> = emptyList(),
    ) = ListeningSummary(
        listenedMs = listenedMs,
        plays = plays,
        distinctArtists = artists.size,
        topTracks = tracks,
        topArtists = artists,
        bars = emptyList(),
    )
}
