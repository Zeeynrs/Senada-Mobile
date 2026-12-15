package senada.library

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import senada.app.UiText
import senada.catalog.CatalogException
import senada.catalog.ExternalPlaylist
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink
import senada.catalog.external.AppleMusicPlaylistReader
import senada.catalog.external.DeezerPlaylistReader
import senada.catalog.external.SongListOrder
import senada.catalog.spotify.SpotifyPlaylistSource
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.MatchCandidate
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.catalog.youtube.YouTubeMusicPlaylist
import senada.catalog.youtube.YouTubePlaylistSource
import senada.db.SenadaDatabase
import senada.model.Track
import senada.resources.Res
import senada.resources.playlist_sync_empty
import senada.resources.playlist_sync_missing
import senada.resources.playlist_sync_partial

class PlaylistSyncTest {
    private val database = SenadaDatabase(testLibraryDriver())
    private val unusedHttp = HttpClient(MockEngine { error("Unexpected request") })
    private var clock = 1_000L
    private var playlistSeq = 0

    private val spotifyId = "37i9dQZF1DXcBWIGoYBM5M"
    private val spotifyLink = PlaylistLink.Spotify(spotifyId)

    private fun TestScope.repository() = LibraryRepository(
        database = database,
        dispatcher = StandardTestDispatcher(testScheduler),
        now = { clock++ },
        newPlaylistId = { "local-sync${++playlistSeq}" },
    )

    private fun ytTrack(id: String, title: String, artist: String = "Artis", durationMs: Long = 200_000L) =
        Track("yt:track:$id", title, listOf(artist), durationMs, source = YOUTUBE_MUSIC_SOURCE)

    private fun extTrack(id: String, title: String, artist: String = "Artis", durationMs: Long = 200_000L) =
        ExternalTrack(id = id, title = title, artists = listOf(artist), durationMs = durationMs)

    private fun ytSource(block: suspend (String, Int) -> YouTubeMusicPlaylist) = object : YouTubePlaylistSource {
        override suspend fun fetchPlaylist(playlistId: String, limit: Int): YouTubeMusicPlaylist = block(playlistId, limit)
        override suspend fun fetchAlbum(browseId: String): YouTubeMusicPlaylist = error("Unexpected YouTube album")
    }

    private fun spSource(block: suspend (String, Int) -> ExternalPlaylist) = object : SpotifyPlaylistSource {
        override suspend fun fetchPlaylist(playlistId: String, limit: Int): ExternalPlaylist = block(playlistId, limit)
        override suspend fun fetchAlbum(albumId: String, limit: Int): ExternalPlaylist = error("Unexpected Spotify album")
    }

    private fun titleSearcher(
        matches: Map<String, Track>,
        onSearch: suspend (String) -> Unit = {},
    ) = CandidateSearcher { query, _ ->
        onSearch(query)
        val hit = matches.entries.firstOrNull { (title, _) -> title.lowercase() in query.lowercase() }?.value
        if (hit != null) listOf(MatchCandidate(hit, "MUSIC_VIDEO_TYPE_ATV")) else emptyList()
    }

    private fun importer(
        repo: LibraryRepository,
        yt: YouTubePlaylistSource = ytSource { _, _ -> error("Unexpected YouTube call") },
        sp: SpotifyPlaylistSource = spSource { _, _ -> error("Unexpected Spotify call") },
        searcher: CandidateSearcher = CandidateSearcher { _, _ -> emptyList() },
        http: HttpClient = unusedHttp,
        matchConcurrency: Int = 2,
    ) = PlaylistImporter(
        library = repo,
        youTubePlaylists = yt,
        spotifyPlaylists = sp,
        appleMusicPlaylists = AppleMusicPlaylistReader(http),
        deezerPlaylists = DeezerPlaylistReader(http),
        candidateSearcher = searcher,
        matchConcurrency = matchConcurrency,
    )

    @Test
    fun pastingSameLinkAddsOnlyNewSongsAtTheBottom() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val s3 = extTrack("s3", "Rumah ke Rumah", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")
        val t3 = ytTrack("v3", "Rumah ke Rumah", "Hindia")

        var currentPlaylist = ExternalPlaylist(spotifyId, "Mix Sore", listOf(s1, s2))
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> currentPlaylist },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2, "Rumah ke Rumah" to t3)),
        )

        val first = imp.import(spotifyLink)
        assertFalse(first.updated)
        assertEquals(2, first.addedCount)
        assertEquals("Mix Sore", first.playlistName)

        // Rename in Senada and change source title & order: existing order & name must stay intact.
        repo.renamePlaylist(first.playlistId, "Favoritku")
        currentPlaylist = ExternalPlaylist(spotifyId, "Mix Sore Baru", listOf(s1, s3, s2))

        val second = imp.import(spotifyLink)
        assertTrue(second.updated)
        assertEquals(first.playlistId, second.playlistId)
        assertEquals("Favoritku", second.playlistName)
        assertEquals(1, second.addedCount)
        assertEquals(1, repo.playlists.first().size)
        assertEquals(listOf(t1, t2, t3), repo.playlistTracks(first.playlistId))
    }

    @Test
    fun removedSongStaysOutAfterSync() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")

        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2)) },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2)),
        )

        val imported = imp.import(spotifyLink)
        val entries = repo.playlist(imported.playlistId).first()!!.entries
        assertTrue(repo.removeFromPlaylist(imported.playlistId, entries[1].itemId))

        val synced = imp.sync(imported.playlistId)
        assertTrue(synced.updated)
        assertEquals(0, synced.addedCount)
        assertEquals(listOf(t1), repo.playlistTracks(imported.playlistId))
    }

    @Test
    fun unmatchedSongIsRetriedOnNextSync() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")

        val available = mutableMapOf("Evaluasi" to t1)
        var searchCalls = 0
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2)) },
            searcher = titleSearcher(available) { searchCalls++ },
        )

        val first = imp.import(spotifyLink)
        assertEquals(1, first.addedCount)
        assertEquals(listOf(t1), repo.playlistTracks(first.playlistId))
        assertEquals(setOf("spotify:track:s1"), repo.sourceMemory(first.playlistId)!!.seenUris)

        // Now s2 becomes matchable; sync retries s2 only and adds t2.
        available["Secukupnya"] = t2
        searchCalls = 0
        val second = imp.sync(first.playlistId)
        assertTrue(second.updated)
        assertEquals(1, second.addedCount)
        assertTrue(searchCalls > 0)
        assertEquals(listOf(t1, t2), repo.playlistTracks(first.playlistId))

        // Third sync sees everything already remembered and makes zero searches.
        searchCalls = 0
        val third = imp.sync(first.playlistId)
        assertTrue(third.updated)
        assertEquals(0, third.addedCount)
        assertEquals(0, searchCalls)
    }

    @Test
    fun songAlreadyInPlaylistIsNotDuplicated() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s3 = extTrack("s3", "Rumah ke Rumah", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t3 = ytTrack("v3", "Rumah ke Rumah", "Hindia")

        var tracks = listOf(s1)
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> ExternalPlaylist(spotifyId, "Mix", tracks) },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Rumah ke Rumah" to t3)),
        )

        val imported = imp.import(spotifyLink)
        repo.addToPlaylist(imported.playlistId, listOf(t3))

        tracks = listOf(s1, s3)
        val synced = imp.sync(imported.playlistId)
        assertTrue(synced.updated)
        assertEquals(0, synced.addedCount)
        assertEquals(listOf(t1, t3), repo.playlistTracks(imported.playlistId))
    }

    @Test
    fun failedOrEmptySourceLeavesPlaylistUnchanged() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")

        var mode = "ok"
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ ->
                when (mode) {
                    "ok" -> ExternalPlaylist(spotifyId, "Mix", listOf(s1))
                    "error" -> throw CatalogException(CatalogException.Kind.Network, "Offline")
                    else -> ExternalPlaylist(spotifyId, "Mix", emptyList())
                }
            },
            searcher = titleSearcher(mapOf("Evaluasi" to t1)),
        )

        val imported = imp.import(spotifyLink)
        val memoryBefore = repo.sourceMemory(imported.playlistId)

        mode = "error"
        val catalogErr = assertFailsWith<CatalogException> { imp.sync(imported.playlistId) }
        assertEquals(CatalogException.Kind.Network, catalogErr.kind)
        assertEquals(listOf(t1), repo.playlistTracks(imported.playlistId))
        assertEquals(memoryBefore, repo.sourceMemory(imported.playlistId))

        mode = "empty"
        val emptyErr = assertFailsWith<PlaylistImportException> { imp.sync(imported.playlistId) }
        assertEquals(UiText.Resource(Res.string.playlist_sync_empty), emptyErr.uiText)
        assertEquals(listOf(t1), repo.playlistTracks(imported.playlistId))
        assertEquals(memoryBefore, repo.sourceMemory(imported.playlistId))
    }

    @Test
    fun partialReadSaysSomeSongsMayBeMissing() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val s3 = extTrack("s3", "Rumah ke Rumah", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")
        val t3 = ytTrack("v3", "Rumah ke Rumah", "Hindia")

        var current = ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2), complete = true)
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> current },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2, "Rumah ke Rumah" to t3)),
        )

        val imported = imp.import(spotifyLink)
        // Partial read omits s2 and includes s3; earlier memory of s2 must be kept.
        current = ExternalPlaylist(spotifyId, "Mix", listOf(s1, s3), complete = false)

        val synced = imp.sync(imported.playlistId)
        assertTrue(synced.updated)
        assertEquals(1, synced.addedCount)
        assertEquals(UiText.Resource(Res.string.playlist_sync_partial), synced.partialNoteText)
        assertEquals(
            setOf("spotify:track:s1", "spotify:track:s2", "spotify:track:s3"),
            repo.sourceMemory(imported.playlistId)!!.seenUris,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancelledSyncWritesNothing() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")

        var current = ExternalPlaylist(spotifyId, "Mix", listOf(s1))
        var blockNext = false
        val started = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()

        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> current },
            searcher = CandidateSearcher { query, _ ->
                if (blockNext) {
                    started.complete(Unit)
                    hold.await()
                }
                when {
                    "evaluasi" in query.lowercase() -> listOf(MatchCandidate(t1, "MUSIC_VIDEO_TYPE_ATV"))
                    "secukupnya" in query.lowercase() -> listOf(MatchCandidate(t2, "MUSIC_VIDEO_TYPE_ATV"))
                    else -> emptyList()
                }
            },
            matchConcurrency = 1,
        )

        val imported = imp.import(spotifyLink)
        val memoryBefore = repo.sourceMemory(imported.playlistId)

        current = ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2))
        blockNext = true
        var cancelled = false
        val job = launch {
            try {
                imp.sync(imported.playlistId)
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        started.await()
        job.cancel()
        advanceUntilIdle()

        assertTrue(cancelled)
        assertEquals(listOf(t1), repo.playlistTracks(imported.playlistId))
        assertEquals(memoryBefore, repo.sourceMemory(imported.playlistId))
    }

    @Test
    fun playlistDeletedDuringSyncIsNotRecreated() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")

        var current = ExternalPlaylist(spotifyId, "Mix", listOf(s1))
        var deleteIdDuringSearch: String? = null
        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> current },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2)) {
                deleteIdDuringSearch?.let { id ->
                    deleteIdDuringSearch = null
                    repo.deletePlaylist(id)
                }
            },
        )

        val imported = imp.import(spotifyLink)
        current = ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2))
        deleteIdDuringSearch = imported.playlistId

        val err = assertFailsWith<PlaylistImportException> { imp.sync(imported.playlistId) }
        assertEquals(UiText.Resource(Res.string.playlist_sync_missing), err.uiText)
        assertEquals(emptyList(), repo.playlists.first())
    }

    @Test
    fun newestOfTwoPlaylistsFromOneSourceIsUpdatedButSyncUpdatesTheGivenOne() = runTest {
        val repo = repository()
        val s1 = extTrack("s1", "Evaluasi", "Hindia")
        val s2 = extTrack("s2", "Secukupnya", "Hindia")
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")

        val firstId = repo.createImportedPlaylist(
            name = "First",
            tracks = listOf(t1),
            source = spotifyLink.sourceLink(),
            sourceUris = listOf("spotify:track:s1"),
        )
        val secondId = repo.createImportedPlaylist(
            name = "Second",
            tracks = listOf(t1),
            source = spotifyLink.sourceLink(),
            sourceUris = listOf("spotify:track:s1"),
        )

        val imp = importer(
            repo = repo,
            sp = spSource { _, _ -> ExternalPlaylist(spotifyId, "Mix", listOf(s1, s2)) },
            searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2)),
        )

        val pasted = imp.import(spotifyLink)
        assertTrue(pasted.updated)
        assertEquals(secondId, pasted.playlistId)
        assertEquals(1, pasted.addedCount)
        assertEquals(listOf(t1, t2), repo.playlistTracks(secondId))
        assertEquals(listOf(t1), repo.playlistTracks(firstId))

        val syncedFirst = imp.sync(firstId)
        assertTrue(syncedFirst.updated)
        assertEquals(firstId, syncedFirst.playlistId)
        assertEquals(1, syncedFirst.addedCount)
        assertEquals(listOf(t1, t2), repo.playlistTracks(firstId))
    }

    @Test
    fun youTubeSyncNeedsNoMatching() = runTest {
        val repo = repository()
        val v1 = ytTrack("v1", "Satu")
        val v2 = ytTrack("v2", "Dua")
        val v3 = ytTrack("v3", "Tiga")

        var tracks = listOf(v1, v2)
        var searchCalls = 0
        val imp = importer(
            repo = repo,
            yt = ytSource { id, _ -> YouTubeMusicPlaylist(id, "YT Mix", tracks) },
            searcher = CandidateSearcher { _, _ ->
                searchCalls++
                emptyList()
            },
        )

        val ytLink = PlaylistLink.YouTubeMusic("PLsync123")
        val first = imp.import(ytLink)
        assertFalse(first.updated)
        assertEquals(2, first.addedCount)

        tracks = listOf(v1, v2, v3)
        val second = imp.import(ytLink)
        assertTrue(second.updated)
        assertEquals(first.playlistId, second.playlistId)
        assertEquals(1, second.addedCount)
        assertEquals(0, searchCalls)
        assertNull(second.partialNoteText)
        assertEquals(listOf(v1, v2, v3), repo.playlistTracks(first.playlistId))
    }

    @Test
    fun textImportStoresNoSource() = runTest {
        val repo = repository()
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val imp = importer(
            repo = repo,
            searcher = titleSearcher(mapOf("Evaluasi" to t1)),
        )

        val summary = imp.importSongs("Hindia - Evaluasi", SongListOrder.ArtistFirst)
        assertFalse(summary.updated)
        assertEquals(1, summary.addedCount)
        assertEquals(emptyList(), repo.importedPlaylists())
        assertEquals("", repo.playlist(summary.playlistId).first()!!.source)
    }

    @Test
    fun deezerShortLinkResolvesBeforeLookupAndStoresCanonicalSource() = runTest {
        val repo = repository()
        val t1 = ytTrack("v1", "Evaluasi", "Hindia")
        val t2 = ytTrack("v2", "Secukupnya", "Hindia")
        var includeSecond = false
        HttpClient(MockEngine { request ->
            when (request.url.host) {
                "link.deezer.com" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://www.deezer.com/playlist/123"),
                )
                "api.deezer.com" -> {
                    val rows = buildString {
                        append("""{"id":1,"title":"Evaluasi","artist":{"name":"Hindia"}}""")
                        if (includeSecond) {
                            append(""",""")
                            append("""{"id":2,"title":"Secukupnya","artist":{"name":"Hindia"}}""")
                        }
                    }
                    respond("""{"id":123,"title":"Deezer Mix","nb_tracks":${if (includeSecond) 2 else 1},"tracks":{"data":[$rows]}}""")
                }
                else -> error("Unexpected request: ${request.url}")
            }
        }).use { http ->
            val imp = importer(
                repo = repo,
                http = http,
                searcher = titleSearcher(mapOf("Evaluasi" to t1, "Secukupnya" to t2)),
            )

            val first = imp.import(PlaylistLink.DeezerShort("https://link.deezer.com/s/ABC12"))
            assertFalse(first.updated)
            assertEquals("https://www.deezer.com/playlist/123", repo.playlist(first.playlistId).first()!!.source)

            includeSecond = true
            val second = imp.import(PlaylistLink.DeezerShort("https://link.deezer.com/s/ABC12"))
            assertTrue(second.updated)
            assertEquals(first.playlistId, second.playlistId)
            assertEquals(1, second.addedCount)
            assertEquals(listOf(t1, t2), repo.playlistTracks(first.playlistId))
        }
    }
}
