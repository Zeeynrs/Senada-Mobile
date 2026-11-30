package senada.catalog.dailymix

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import senada.catalog.CatalogException
import senada.catalog.youtube.ArtistDiscoverData
import senada.catalog.youtube.DiscoverFeed
import senada.catalog.youtube.DiscoverSource
import senada.catalog.youtube.RadioEntry
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.catalog.youtube.youTubeTrackId
import senada.model.Track

class DailyMixTest {
    private val today = LocalDate(2026, 11, 30)
    private val tomorrow = LocalDate(2026, 12, 1)

    @Test
    fun anchorsRepresentDistinctTopArtistsAndOnlyPlayableYouTubeTracks() = runTest {
        val history = listOf(
            track("one", "Alpha", "Guest"),
            track("two", " alpha "),
            track("three", "Beta"),
            track("four", "Gamma"),
            track("demo", "Demo", source = "sample"),
            track("local", "Local", source = "local"),
        )
        val data = DailyMixLibrary(history, listOf(track("fav", "Favorite")), listOf(history[2] to 5))
        val radio = source()
        val mixes = generate(data, today, radio)
        assertEquals(listOf("Beta", "Alpha", "Gamma"), mixes.map { it.artists.first() })
        assertEquals(3, radio.calls.toSet().size)
    }

    @Test
    fun mixesBlendFamiliarAndNewTracksAndSpreadOutFamiliarTracks() = runTest {
        val data = library(3)
        val familiarIds = data.history.map { it.id }.toSet()
        val mixes = generate(data, today, source())
        assertEquals(3, mixes.size)
        for (mix in mixes) {
            assertTrue(mix.tracks.size in 25..30)
            val familiar = mix.tracks.count { it.id in familiarIds }
            assertTrue(familiar.toDouble() / mix.tracks.size in 0.3..0.4)
            assertTrue(mix.tracks.windowed(3).none { run -> run.all { it.id in familiarIds } })
            assertTrue(mix.tracks.count { mix.artists.first() in it.artists } <= mix.tracks.size / 3)
            assertTrue(mix.artists.size >= 2)
        }
    }

    @Test
    fun overlappingRadioResultsFavorDistinctTracksAndNeverRepeatEvenAcrossMixes() = runTest {
        val shared = (1..20).map { track("shared-$it", "Shared") }
        val radio = FakeRadio { seed -> shared + radioTracks(seed) + shared }
        val mixes = generate(library(3), today, radio)
        val ids = mixes.flatMap { mix -> mix.tracks.map { it.id } }
        assertEquals(3, mixes.size)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.none { "shared-" in it })
    }

    @Test
    fun prefersAnotherTopArtistWhenEarlierRadioAlreadyCoversTheNextAnchor() = runTest {
        val source = FakeRadio { seed ->
            val overlap = if (seed.startsWith("group-1-")) {
                (1..8).map { track("overlap-$it", "Anchor 2") }
            } else {
                emptyList()
            }
            overlap + radioTracks(seed)
        }

        val mixes = generate(library(4), today, source)

        assertEquals(listOf("Anchor 1", "Anchor 3", "Anchor 4"), mixes.map { it.artists.first() })
        assertEquals(3, source.calls.size)
    }

    @Test
    fun sharedRadioTracksAreDistributedWhenNoExclusiveTracksExist() = runTest {
        val shared = (1..25).map { track("shared-$it", "Shared") }
        val mixes = generate(library(3), today, FakeRadio { shared })

        assertEquals(3, mixes.size)
        assertTrue(mixes.all { mix -> mix.tracks.any { it in shared } })
        val ids = mixes.flatMap { it.tracks }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun dateKeepsOrderingStableAndRotatesSeedSongs() = runTest {
        val data = library(3)
        val firstRadio = source()
        val first = generate(data, today, firstRadio)
        assertEquals(first, generate(data, today, source()))
        val nextRadio = source()
        val next = generate(data, tomorrow, nextRadio)
        assertEquals(3, next.size)
        assertTrue(firstRadio.calls.zip(nextRadio.calls).all { (a, b) -> a != b })
        assertNotEquals(first.first().tracks.map { it.id }, next.first().tracks.map { it.id })
    }

    @Test
    fun numberOfMixesFollowsNumberOfAnchorsAndNewUsersAreHidden() = runTest {
        for (count in 0..3) {
            val radio = source()
            assertEquals(count, generate(library(count), today, radio).size)
            assertEquals(count, radio.calls.size)
        }
        val favoritesOnly = DailyMixLibrary(emptyList(), library(1).history)
        assertTrue(generate(favoritesOnly, today, source()).isEmpty())
    }

    @Test
    fun excludesDemoAndLocalTracksAndOmitsMixesWithoutNewSongs() = runTest {
        val data = library(1)
        val invalid = listOf(
            track("demo", "Anchor 1", source = "sample"),
            track("local", "Anchor 1", source = "local"),
        )
        val radio = FakeRadio { seed -> invalid + radioTracks(seed) }
        val mixed = generate(data.copy(history = invalid + data.history), today, radio).single()
        assertTrue(mixed.tracks.isNotEmpty())
        assertFalse(mixed.tracks.any { it in invalid })
        assertTrue(generate(data, today, FakeRadio { invalid + data.history }).isEmpty())
    }

    @Test
    fun repositoryReusesPersistedMixesWithoutReadingLibraryOnSameDay() = runTest {
        val store = FakeStore()
        val radio = source()
        var reads = 0
        val first = repo(store, radio) { reads++; library(3) }
        first.refresh(today, saveData = { false })
        val mixes = first.state.value.mixes
        assertEquals(3, mixes.size)
        val reopened = repo(store, radio) { reads++; library(1) }
        reopened.refresh(today, saveData = { false })
        assertEquals(mixes, reopened.state.value.mixes)
        assertEquals(1, reads)
        assertEquals(3, radio.calls.size)

        reopened.refresh(tomorrow, saveData = { false })
        assertEquals(2, reads)
        assertEquals(4, radio.calls.size)
        assertEquals(tomorrow, reopened.state.value.mixes.single().date)
    }

    @Test
    fun offlineKeepsPreviousMixesAndRefundsTheQuotaForSameDayRecovery() = runTest {
        val store = FakeStore()
        val online = repo(store, source()) { library(3) }
        online.refresh(today, saveData = { false })
        val previous = online.state.value.mixes
        val offline = FakeRadio { throw CatalogException(CatalogException.Kind.Network, "Offline") }
        repeat(4) {
            val reopened = repo(store, offline) { library(3) }
            reopened.refresh(tomorrow, saveData = { false })
            assertEquals(previous, reopened.state.value.mixes)
            assertFalse(reopened.state.value.loading)
            assertEquals(0, store.storage.load().radioCalls)
        }
        assertEquals(4, offline.calls.size)

        val recovered = repo(store, source()) { library(3) }
        recovered.refresh(tomorrow, saveData = { false })
        assertEquals(3, recovered.state.value.mixes.size)
        assertTrue(recovered.state.value.mixes.all { it.date == tomorrow })

        val firstRun = repo(FakeStore(), offline) { library(3) }
        firstRun.refresh(tomorrow, saveData = { false })
        assertTrue(firstRun.state.value.mixes.isEmpty())
        assertFalse(firstRun.state.value.loading)
    }

    @Test
    fun offlineRefundsOnlyTheFailedCallAfterAnEarlierSuccess() = runTest {
        val store = FakeStore()
        var calls = 0
        val flaky = FakeRadio { seed ->
            if (++calls == 2) throw CatalogException(CatalogException.Kind.Network, "Timeout")
            radioTracks(seed)
        }
        val repository = repo(store, flaky) { library(3) }
        repository.refresh(today, saveData = { false })
        assertEquals(1, store.storage.load().radioCalls)

        val online = source()
        val reopened = repo(store, online) { library(3) }
        reopened.refresh(today, saveData = { false })
        assertEquals(2, online.calls.size)
        assertEquals(2, reopened.state.value.mixes.size)
    }

    @Test
    fun rateLimitedCallsKeepTheirQuotaAcrossRestarts() = runTest {
        val store = FakeStore()
        val rateLimited = FakeRadio { throw CatalogException(CatalogException.Kind.RateLimited, "HTTP 429") }
        repeat(4) {
            val reopened = repo(store, rateLimited) { library(3) }
            reopened.refresh(today, saveData = { false })
            assertTrue(reopened.state.value.mixes.isEmpty())
        }
        assertEquals(3, rateLimited.calls.size)
        assertEquals(3, store.storage.load().radioCalls)
    }

    @Test
    fun cancelledCallKeepsTheQuotaRecordedBeforeTheRequest() = runTest {
        val store = FakeStore()
        val cancelled = FakeRadio {
            assertEquals(1, store.storage.load().radioCalls)
            throw CancellationException("Radio cancelled")
        }
        val repository = repo(store, cancelled) { library(3) }

        assertFailsWith<CancellationException> { repository.refresh(today, saveData = { false }) }
        assertEquals(1, store.storage.load().radioCalls)
        assertFalse(repository.state.value.loading)
    }

    @Test
    fun corruptCacheIsRebuiltOnceDataSaverIsInactive() = runTest {
        val store = FakeStore("broken JSON")
        val radio = source()
        val repository = repo(store, radio) { library(3) }
        repository.refresh(today, saveData = { true })
        assertTrue(radio.calls.isEmpty())
        assertFalse(repository.state.value.loading)

        repository.refresh(today, saveData = { false })
        assertEquals(3, repository.state.value.mixes.size)
        assertEquals(3, radio.calls.size)
    }

    @Test
    fun loadingIsVisibleDuringFirstFetchAndDataSaverCanInterruptFurtherCalls() = runTest {
        val store = FakeStore()
        var saveData = false
        lateinit var repository: DailyMixRepository
        val radio = FakeRadio { seed ->
            assertTrue(repository.state.value.loading)
            saveData = true
            radioTracks(seed)
        }
        repository = repo(store, radio) { library(3) }
        repository.refresh(today, saveData = { saveData })
        assertEquals(1, radio.calls.size)
        assertEquals(1, store.storage.load().radioCalls)
        assertFalse(repository.state.value.loading)
    }

    private fun repo(store: FakeStore, radio: DiscoverSource, load: suspend () -> DailyMixLibrary) =
        DailyMixRepository(store.storage, radio, load)

    private suspend fun generate(data: DailyMixLibrary, date: LocalDate, source: DiscoverSource): List<DailyMix> =
        buildDailyMixes(date, data, radio = source::radio)

    private fun library(count: Int) = DailyMixLibrary(
        history = (1..count).flatMap { group ->
            (1..12).map { track("group-$group-$it", "Anchor $group") }
        },
        favorites = emptyList(),
    )

    private fun source() = FakeRadio(::radioTracks)

    private fun radioTracks(seed: String): List<Track> =
        (1..24).map { track("radio-$seed-$it", "Related for $seed") }

    private fun track(videoId: String, artist: String, vararg guests: String, source: String = YOUTUBE_MUSIC_SOURCE) =
        Track(youTubeTrackId(videoId), videoId, listOf(artist) + guests, 180_000, "art/$videoId", source)

    private class FakeStore(private var data: String? = null) {
        val storage = DailyMixStore({ data }, { data = it })
    }

    private class FakeRadio(private val result: (String) -> List<Track>) : DiscoverSource {
        val calls = mutableListOf<String>()

        override suspend fun radio(videoId: String): List<RadioEntry> {
            calls += videoId
            return result(videoId).map { RadioEntry(it) }
        }

        override suspend fun artistRelated(channelId: String): ArtistDiscoverData = error("Unexpected artist request")
        override suspend fun findArtistId(name: String): String? = error("Unexpected search")
        override suspend fun homeFeed(saveData: Boolean): DiscoverFeed = error("Unexpected Home request")
    }
}
