package senada.library

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import senada.catalog.CatalogException
import senada.catalog.PlaylistLink
import senada.catalog.external.AppleMusicPlaylistReader
import senada.catalog.external.DeezerPlaylistReader
import senada.catalog.external.SongListOrder
import senada.catalog.ExternalPlaylist
import senada.catalog.spotify.SpotifyPlaylistSource
import senada.catalog.ExternalTrack
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.MatchCandidate
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.catalog.youtube.YouTubeMusicPlaylist
import senada.catalog.youtube.YouTubePlaylistSource
import senada.db.SenadaDatabase
import senada.model.Track
import senada.app.UiText
import senada.resources.Res
import senada.resources.playlist_import_skip_search_failed
import senada.resources.playlist_import_skip_unmatched

class PlaylistImportTest {
    private val database = SenadaDatabase(testLibraryDriver())
    private val unusedHttp = HttpClient(MockEngine { error("Unexpected request") })
    private var clock = 1_000L
    private var playlistSeq = 0

    private fun TestScope.repository() = LibraryRepository(
        database = database,
        dispatcher = StandardTestDispatcher(testScheduler),
        now = { clock++ },
        newPlaylistId = { "local-imp${++playlistSeq}" },
    )

    private fun ytTrack(id: String, title: String, artist: String, durationMs: Long = 200_000L) =
        Track("yt:track:$id", title, listOf(artist), durationMs, source = YOUTUBE_MUSIC_SOURCE)

    private fun ytSource(block: suspend (String, Int) -> YouTubeMusicPlaylist) = object : YouTubePlaylistSource {
        override suspend fun fetchPlaylist(playlistId: String, limit: Int): YouTubeMusicPlaylist = block(playlistId, limit)
        override suspend fun fetchAlbum(browseId: String): YouTubeMusicPlaylist = error("Unexpected YouTube album")
    }

    private fun spSource(block: suspend (String, Int) -> ExternalPlaylist) = object : SpotifyPlaylistSource {
        override suspend fun fetchPlaylist(playlistId: String, limit: Int): ExternalPlaylist = block(playlistId, limit)
        override suspend fun fetchAlbum(albumId: String, limit: Int): ExternalPlaylist = error("Unexpected Spotify album")
    }

    @Test
    fun readsMatchesSkipsAndSavesEachAdditionalSource() = runTest {
        val repo = repository()
        HttpClient(MockEngine { request ->
            when (request.url.host) {
                "music.apple.com" -> respond("""
                    <script id="serialized-server-data">
                    {"data":[{"intent":{"contentDescriptor":{"kind":"playlist","identifiers":{"storeAdamID":"pl.test"}}},
                    "data":{"sections":[{"itemKind":"containerDetailHeaderLockup","items":[{"title":"Apple Mix","trackCount":1}]},
                    {"itemKind":"trackLockup","items":[{"title":"Evaluasi","artistName":"Hindia",
                    "contentDescriptor":{"identifiers":{"storeAdamID":"1"}}}]}]}}]}
                    </script>
                """.trimIndent())
                "api.deezer.com" -> respond("""
                    {"id":123,"title":"Deezer Mix","nb_tracks":1,"tracks":{"data":[
                    {"id":1,"title":"Evaluasi","artist":{"name":"Hindia"}}]}}
                """.trimIndent())
                else -> error("Unexpected request")
            }
        }).use { http ->
            val importer = PlaylistImporter(
                library = repo,
                youTubePlaylists = ytSource { _, _ -> error("Unexpected YouTube playlist request") },
                spotifyPlaylists = spSource { _, _ -> error("Unexpected Spotify playlist request") },
                appleMusicPlaylists = AppleMusicPlaylistReader(http),
                deezerPlaylists = DeezerPlaylistReader(http),
                candidateSearcher = CandidateSearcher { query, _ ->
                    if (query == "hindia evaluasi") {
                        listOf(MatchCandidate(ytTrack("evaluasi", "Evaluasi", "Hindia"), "MUSIC_VIDEO_TYPE_ATV"))
                    } else {
                        emptyList()
                    }
                },
            )
            val progress = mutableListOf<PlaylistImportProgress>()
            val onProgress: (PlaylistImportProgress) -> Unit = { progress += it }
            val apple = importer.import(PlaylistLink.AppleMusic("/id/playlist/mix/pl.test", "pl.test", false), onProgress)
            val deezer = importer.import(PlaylistLink.Deezer("123"), onProgress)
            val text = importer.importSongs("Hindia - Evaluasi\nUnknown - Missing", SongListOrder.ArtistFirst, onProgress)

            assertEquals("Apple Mix", apple.playlistName)
            assertEquals("Deezer Mix", deezer.playlistName)
            assertEquals("Missing", text.skippedTracks.single().title)
            for (summary in listOf(apple, deezer, text)) {
                assertEquals(1, summary.addedCount)
                val saved = repo.playlist(summary.playlistId).first()!!
                assertEquals("yt:track:evaluasi", saved.entries.single().track.id)
            }
            assertEquals(3, progress.count { it is PlaylistImportProgress.Reading })
            assertEquals(
                3,
                progress.count { it is PlaylistImportProgress.Matching && !it.retrying && it.completed == it.total },
            )
            // Hanya "Unknown - Missing" yang dicoba lagi.
            assertEquals(
                listOf(0, 1),
                progress.filterIsInstance<PlaylistImportProgress.Matching>().filter { it.retrying }.map { it.completed },
            )
            assertEquals(3, progress.count { it == PlaylistImportProgress.Saving })
        }
    }

    @Test
    fun importsYouTubeMusicPlaylistAndSuffixesDuplicateNames() = runTest {
        val repo = repository()
        repo.createPlaylist("Favorit Sore", listOf(ytTrack("old", "Lama", "Artis")))
        val importer = PlaylistImporter(
            library = repo,
            appleMusicPlaylists = AppleMusicPlaylistReader(unusedHttp),
            deezerPlaylists = DeezerPlaylistReader(unusedHttp),
            youTubePlaylists = ytSource { _, _ ->
                YouTubeMusicPlaylist(
                    id = "PLabc",
                    name = "Favorit Sore",
                    tracks = listOf(ytTrack("v1", "Satu", "Artis 1"), ytTrack("v2", "Dua", "Artis 2")),
                    skippedTitles = listOf("Video Dihapus"),
                    truncated = false,
                )
            },
            spotifyPlaylists = spSource { _, _ -> error("Should not call Spotify") },
            candidateSearcher = CandidateSearcher { _, _ -> emptyList() },
        )

        val progressEvents = mutableListOf<PlaylistImportProgress>()
        val summary = importer.import(PlaylistLink.YouTubeMusic("PLabc")) { progressEvents += it }

        assertEquals("Favorit Sore (2)", summary.playlistName)
        assertEquals(2, summary.addedCount)
        assertEquals(1, summary.skippedTracks.size)
        assertEquals("Video Dihapus", summary.skippedTracks.single().title)
        assertTrue(progressEvents.first() is PlaylistImportProgress.Reading)
        assertTrue(progressEvents.last() is PlaylistImportProgress.Saving)

        val allPlaylists = repo.playlists.first()
        assertEquals(setOf("Favorit Sore", "Favorit Sore (2)"), allPlaylists.map { it.name }.toSet())
        val saved = repo.playlist(summary.playlistId).first()!!
        assertEquals(listOf("yt:track:v1", "yt:track:v2"), saved.entries.map { it.track.id })

        // Impor ketiga dengan nama sama dari sumber berbeda mendapat akhiran (3).
        val third = importer.import(PlaylistLink.YouTubeMusic("PLabc2"))
        assertEquals("Favorit Sore (3)", third.playlistName)
    }

    @Test
    fun spotifyImportRespectsConcurrencyLimitsTracksProgressAndReportsPartialFailures() = runTest {
        val repo = repository()
        val spotifyTracks = listOf(
            ExternalTrack("sp1", "Hati-Hati di Jalan", listOf("Tulus"), durationMs = 242_000L),
            ExternalTrack("sp2", "Lagu Hilang", listOf("Tanpa Padanan"), durationMs = 210_000L),
            ExternalTrack("sp3", "Gagal Jaringan", listOf("Artis Error"), durationMs = 195_000L),
            ExternalTrack("sp4", "Evaluasi", listOf("Hindia"), durationMs = 208_000L),
            ExternalTrack("sp5", "Secukupnya", listOf("Hindia"), durationMs = 195_000L),
        )

        val lock = Mutex()
        var currentActive = 0
        var maxObservedActive = 0

        val importer = PlaylistImporter(
            library = repo,
            appleMusicPlaylists = AppleMusicPlaylistReader(unusedHttp),
            deezerPlaylists = DeezerPlaylistReader(unusedHttp),
            youTubePlaylists = ytSource { _, _ -> error("Should not call YouTube playlist") },
            spotifyPlaylists = spSource { _, _ ->
                ExternalPlaylist("37i9dQZF1DXcBWIGoYBM5M", "Mix Spotify", spotifyTracks, complete = true)
            },
            candidateSearcher = CandidateSearcher { query, _ ->
                lock.withLock {
                    currentActive++
                    if (currentActive > maxObservedActive) maxObservedActive = currentActive
                }
                try {
                    delay(10)
                    when {
                        "hati-hati" in query -> listOf(
                            MatchCandidate(ytTrack("yt1", "Hati-Hati di Jalan", "Tulus", 242_000L), "MUSIC_VIDEO_TYPE_ATV"),
                        )
                        "gagal jaringan" in query -> throw CatalogException(CatalogException.Kind.Network, "Timeout")
                        "evaluasi" in query -> listOf(
                            MatchCandidate(ytTrack("yt4", "Evaluasi", "Hindia", 208_000L), "MUSIC_VIDEO_TYPE_ATV"),
                        )
                        "secukupnya" in query -> listOf(
                            MatchCandidate(ytTrack("yt5", "Secukupnya", "Hindia", 195_000L), "MUSIC_VIDEO_TYPE_ATV"),
                        )
                        else -> emptyList()
                    }
                } finally {
                    lock.withLock { currentActive-- }
                }
            },
            matchConcurrency = 2,
        )

        val progress = mutableListOf<PlaylistImportProgress>()
        val summary = importer.import(PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M")) { progress += it }

        assertTrue(maxObservedActive <= 2, "Konkurensi melebihi batas: $maxObservedActive")
        assertEquals("Mix Spotify", summary.playlistName)
        assertEquals(3, summary.addedCount)
        assertEquals(
            listOf("Lagu Hilang — Tanpa Padanan", "Gagal Jaringan — Artis Error"),
            summary.skippedTracks.map { it.displayLabel },
        )

        val (retrySteps, matchingSteps) = progress.filterIsInstance<PlaylistImportProgress.Matching>()
            .partition { it.retrying }
        assertEquals(0, matchingSteps.first().completed)
        assertEquals(5, matchingSteps.first().total)
        assertEquals(5, matchingSteps.last().completed)
        // Dua lagu yang belum cocok dicoba sekali lagi dengan progresnya sendiri.
        assertEquals(listOf(0, 1, 2), retrySteps.map { it.completed })
        assertTrue(retrySteps.all { it.total == 2 })
        assertTrue(progress.indexOf(retrySteps.first()) > progress.indexOf(matchingSteps.last()))

        val savedTracks = repo.playlistTracks(summary.playlistId)
        assertEquals(listOf("yt:track:yt1", "yt:track:yt4", "yt:track:yt5"), savedTracks.map { it.id })
    }

    @Test
    fun retriesFailedAndEmptySearchesOnceAndKeepsSourceOrder() = runTest {
        val repo = repository()
        val tracks = listOf(
            ExternalTrack("d1", "Circles", listOf("Post Malone"), durationMs = 215_000L),
            ExternalTrack("d2", "I Follow", listOf("Loi"), durationMs = 169_000L),
            ExternalTrack("d3", "Selalu Gagal", listOf("Artis Error"), durationMs = 200_000L),
            ExternalTrack("d4", "Pace of Change", listOf("Eufrocina Manigos"), durationMs = 205_000L),
            ExternalTrack("d5", "Tidak Ada", listOf("Siapa Pun"), durationMs = 200_000L),
        )
        val calls = mutableMapOf<String, Int>()
        val importer = PlaylistImporter(
            library = repo,
            appleMusicPlaylists = AppleMusicPlaylistReader(unusedHttp),
            deezerPlaylists = DeezerPlaylistReader(unusedHttp),
            youTubePlaylists = ytSource { _, _ -> error("unused") },
            spotifyPlaylists = spSource { _, _ -> ExternalPlaylist("sp", "Campur", tracks) },
            candidateSearcher = CandidateSearcher { query, _ ->
                val call = (calls[query] ?: 0) + 1
                calls[query] = call
                when {
                    "selalu gagal" in query -> throw CatalogException(CatalogException.Kind.Network, "Timeout")
                    // Kedua pencarian pertama Circles (Lagu lalu Video) gagal seperti saat jaringan putus sesaat.
                    "circles" in query && call <= 2 -> throw CatalogException(CatalogException.Kind.RateLimited, "HTTP 429")
                    "circles" in query -> listOf(
                        MatchCandidate(ytTrack("c", "Circles", "Post Malone", 215_000L), "MUSIC_VIDEO_TYPE_ATV"),
                    )
                    "i follow" in query -> listOf(
                        MatchCandidate(ytTrack("f", "I Follow", "Loi", 169_000L), "MUSIC_VIDEO_TYPE_ATV"),
                    )
                    // Saat banyak pencarian berjalan bersamaan, YouTube Music kadang menjawab kosong.
                    "pace of change" in query && call <= 2 -> emptyList()
                    "pace of change" in query -> listOf(
                        MatchCandidate(ytTrack("p", "Pace of Change", "Eufrocina Manigos", 205_000L), "MUSIC_VIDEO_TYPE_ATV"),
                    )
                    else -> emptyList()
                }
            },
        )

        val summary = importer.import(PlaylistLink.Spotify("sp"))

        assertEquals(
            listOf("yt:track:c", "yt:track:f", "yt:track:p"),
            repo.playlistTracks(summary.playlistId).map { it.id },
        )
        assertEquals(
            listOf("Selalu Gagal — Artis Error", "Tidak Ada — Siapa Pun"),
            summary.skippedTracks.map { it.displayLabel },
        )
        assertEquals(
            listOf(
                UiText.Resource(Res.string.playlist_import_skip_search_failed),
                UiText.Resource(Res.string.playlist_import_skip_unmatched),
            ),
            summary.skippedTracks.map { it.uiReason },
        )
    }

    @Test
    fun failsCleanlyWithoutCreatingEmptyPlaylistWhenNothingMatches() = runTest {
        val repo = repository()
        val importer = PlaylistImporter(
            library = repo,
            appleMusicPlaylists = AppleMusicPlaylistReader(unusedHttp),
            deezerPlaylists = DeezerPlaylistReader(unusedHttp),
            youTubePlaylists = ytSource { _, _ -> error("unused") },
            spotifyPlaylists = spSource { _, _ ->
                ExternalPlaylist(
                    "spEmptyMatch",
                    "Tidak Cocok",
                    listOf(ExternalTrack("sp1", "Lagu Unik", listOf("Artis X"), durationMs = 200_000L)),
                )
            },
            candidateSearcher = CandidateSearcher { _, _ -> emptyList() },
        )

        val error = assertFailsWith<NoMatchedTracksException> {
            importer.import(PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"))
        }
        assertEquals(1, error.skippedTracks.size)
        assertEquals(emptyList(), repo.playlists.first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancellingMidImportStopsMatchingAndDoesNotSavePlaylist() = runTest {
        val repo = repository()
        val firstStarted = CompletableDeferred<Unit>()
        val holdSearch = CompletableDeferred<Unit>()

        val importer = PlaylistImporter(
            library = repo,
            appleMusicPlaylists = AppleMusicPlaylistReader(unusedHttp),
            deezerPlaylists = DeezerPlaylistReader(unusedHttp),
            youTubePlaylists = ytSource { _, _ -> error("unused") },
            spotifyPlaylists = spSource { _, _ ->
                ExternalPlaylist(
                    "37i9dQZF1DXcBWIGoYBM5M",
                    "Dibatalkan",
                    listOf(
                        ExternalTrack("sp1", "Satu", listOf("Artis"), durationMs = 200_000L),
                        ExternalTrack("sp2", "Dua", listOf("Artis"), durationMs = 200_000L),
                    ),
                )
            },
            candidateSearcher = CandidateSearcher { _, _ ->
                firstStarted.complete(Unit)
                holdSearch.await()
                listOf(MatchCandidate(ytTrack("yt1", "Satu", "Artis", 200_000L), "MUSIC_VIDEO_TYPE_ATV"))
            },
            matchConcurrency = 1,
        )

        var caughtCancellation = false
        val job = launch {
            try {
                importer.import(PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"))
            } catch (e: CancellationException) {
                caughtCancellation = true
                throw e
            }
        }

        firstStarted.await()
        job.cancel()
        advanceUntilIdle()

        assertTrue(caughtCancellation)
        assertEquals(emptyList(), repo.playlists.first())
    }
}
