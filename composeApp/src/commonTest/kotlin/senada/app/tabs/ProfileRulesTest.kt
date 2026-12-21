package senada.app.tabs

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import senada.catalog.ArtistResolveResult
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
    fun knownArtistsNeedNoLookup() {
        val artists = (1..3).map { index ->
            ListeningArtist(
                name = "Artist $index",
                plays = 10 - index,
                listenedMs = (10 - index) * 180_000L,
                track = sampleTrack("k$index", "Track $index", "Artist $index"),
            )
        }
        val knownByName = mapOf(
            "Artist 1" to ArtistResolveResult.Found("UC_1", "Artist 1", artworkUrl = "https://img/1.jpg"),
            "Artist 2" to ArtistResolveResult.Found("UC_2", "Artist 2", artworkUrl = "https://img/2.jpg"),
        )

        val queued = artistsToResolve(
            artists = artists,
            known = { knownByName[it.name] },
            saveData = false,
            visible = true,
        )
        assertEquals(listOf("Artist 3"), queued.map { it.name })

        assertEquals(
            emptyList(),
            artistsToResolve(artists = artists, known = { knownByName[it.name] }, saveData = true, visible = true),
        )
        assertEquals(
            emptyList(),
            artistsToResolve(artists = artists, known = { knownByName[it.name] }, saveData = false, visible = false),
        )

        val localArtist = ListeningArtist(
            name = "Local Artist",
            plays = 1,
            listenedMs = 60_000L,
            track = Track(id = "local:1", title = "Demo", artists = listOf("Local Artist"), source = "demo"),
        )
        assertEquals(
            listOf("Artist 3"),
            artistsToResolve(artists + localArtist, known = { knownByName[it.name] }, saveData = false, visible = true)
                .map { it.name },
        )
    }

    @Test
    fun artistWithIdButNoArtworkIsResolvedWhenDataSaverOff() {
        val artists = (1..3).map { index ->
            ListeningArtist(
                name = "Artist $index",
                plays = 10 - index,
                listenedMs = (10 - index) * 180_000L,
                track = sampleTrack("a$index", "Track $index", "Artist $index"),
            )
        }
        val knownByName = mapOf(
            "Artist 1" to ArtistResolveResult.Found("UC_1", "Artist 1", artworkUrl = "https://img/1.jpg"),
            "Artist 2" to ArtistResolveResult.Found("UC_2", "Artist 2", artworkUrl = null),
            "Artist 3" to ArtistResolveResult.Found("UC_3", "Artist 3", artworkUrl = "   "),
        )

        val queued = artistsToResolve(
            artists = artists,
            known = { knownByName[it.name] },
            saveData = false,
            visible = true,
        )
        assertEquals(listOf("Artist 2", "Artist 3"), queued.map { it.name })
    }

    @Test
    fun artistWithIdButNoArtworkIsNotResolvedWhenDataSaverOn() {
        val artist = ListeningArtist(
            name = "Artist 1",
            plays = 5,
            listenedMs = 900_000L,
            track = sampleTrack("a1", "Track 1", "Artist 1"),
        )
        val known = ArtistResolveResult.Found("UC_1", "Artist 1", artworkUrl = null)

        assertEquals(
            emptyList(),
            artistsToResolve(
                artists = listOf(artist),
                known = { known },
                saveData = true,
                visible = true,
            ),
        )
    }

    @Test
    fun profileAccentFetchIsSkippedWhenDataSaverOn() {
        assertFalse(shouldFetchProfileAccent("https://img/a.jpg", alreadyCached = false, saveData = true))
        assertFalse(shouldFetchProfileAccent("https://img/a.jpg", alreadyCached = true, saveData = true))
    }

    @Test
    fun profileAccentFetchRunsOnlyForUncachedNonBlankUrlWhenDataSaverOff() {
        assertTrue(shouldFetchProfileAccent("https://img/a.jpg", alreadyCached = false, saveData = false))
        assertFalse(shouldFetchProfileAccent("https://img/a.jpg", alreadyCached = true, saveData = false))
        assertFalse(shouldFetchProfileAccent(null, alreadyCached = false, saveData = false))
        assertFalse(shouldFetchProfileAccent("   ", alreadyCached = false, saveData = false))
    }

    @Test
    fun noTracksGiveNoRanking() {
        assertNull(profileRanking(emptyList()))
    }

    @Test
    fun singleTrackHasNoFollowers() {
        val ranking = assertNotNull(profileRanking(ranked(1)))
        assertEquals(1, ranking.champion.rank)
        assertEquals("t1", ranking.champion.item.track.id)
        assertEquals(emptyList(), ranking.followers)
    }

    @Test
    fun followersKeepTheirRank() {
        assertEquals(listOf(2), assertNotNull(profileRanking(ranked(2))).followers.map { it.rank })
        val five = assertNotNull(profileRanking(ranked(5)))
        assertEquals(
            listOf(2 to "t2", 3 to "t3", 4 to "t4", 5 to "t5"),
            five.followers.map { it.rank to it.item.track.id },
        )
    }

    @Test
    fun championPosterIsTwoThirdsHighAndCapsOnWideScreens() {
        assertEquals(DpSize(330.dp, 220.dp), championPosterSize(330.dp))
        assertEquals(DpSize(420.dp, 280.dp), championPosterSize(600.dp))
        assertEquals(DpSize(420.dp, 280.dp), championPosterSize(900.dp))
    }

    @Test
    fun subtitleJoinsArtistAndPlays() {
        val track = sampleTrack("a", "It Will Rain", "Bruno Mars")
        assertEquals("Bruno Mars \u00B7 24 plays", topTrackSubtitle(track, "24 plays"))
    }

    @Test
    fun subtitleSkipsBlankArtists() {
        assertEquals("3 plays", topTrackSubtitle(sampleTrack("a", "It Will Rain", " "), "3 plays"))
    }

    private fun ranked(count: Int): List<ListeningTrack> = (1..count).map { index ->
        ListeningTrack(sampleTrack("t$index", "Song $index", "Artist $index"), plays = 20 - index, listenedMs = 180_000L)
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
