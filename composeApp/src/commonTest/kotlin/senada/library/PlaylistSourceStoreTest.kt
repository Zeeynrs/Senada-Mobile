package senada.library

import app.cash.sqldelight.db.QueryResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import senada.db.SenadaDatabase
import senada.model.Track

class PlaylistSourceStoreTest {
    private val driver = testLibraryDriver()
    private val database = SenadaDatabase(driver)
    private var clock = 1_000L
    private var playlistIds = 0

    private fun TestScope.library() = LibraryRepository(
        database = database,
        dispatcher = StandardTestDispatcher(testScheduler),
        now = { clock++ },
        newPlaylistId = { "local-src${++playlistIds}" },
    )

    private fun track(id: String, title: String = "Lagu $id") =
        Track("yt:track:$id", title, listOf("Artis $id"), 200_000L, null, "ytmusic")

    private fun sourceUriRowCount(): Long = driver.executeQuery(
        identifier = null,
        sql = "SELECT count(*) FROM playlist_source_uri",
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0)!!)
        },
        parameters = 0,
    ).value

    @Test
    fun importedPlaylistRemembersSourceAndUris() = runTest {
        val library = library()
        val a = track("a")
        val b = track("b")

        val id = library.createImportedPlaylist(
            name = "Mix",
            tracks = listOf(a, b),
            source = "https://open.spotify.com/playlist/X",
            sourceUris = listOf("spotify:track:1", "spotify:track:2"),
        )

        assertEquals(
            SourceMemory("Mix", setOf(a.id, b.id), setOf("spotify:track:1", "spotify:track:2")),
            library.sourceMemory(id),
        )
        assertEquals("https://open.spotify.com/playlist/X", library.playlists.first().single().source)
        assertEquals("https://open.spotify.com/playlist/X", library.playlist(id).first()!!.source)
    }

    @Test
    fun addSourceTracksAppendsOnlyNewIdsAndGrowsMemory() = runTest {
        val library = library()
        val a = track("a")
        val c = track("c")
        val id = library.createImportedPlaylist(
            name = "Mix",
            tracks = listOf(a),
            source = "https://open.spotify.com/playlist/X",
            sourceUris = listOf("u1"),
        )

        val appended = library.addSourceTracks(id, listOf(a, c, c), listOf("u1", "u3"))

        assertEquals(listOf(c), appended)
        assertEquals(listOf(a, c), library.playlistTracks(id))
        assertEquals(setOf("u1", "u3"), library.sourceMemory(id)!!.seenUris)
    }

    @Test
    fun addSourceTracksOnMissingPlaylistReturnsNullAndWritesNothing() = runTest {
        val library = library()
        val a = track("a")

        val result = library.addSourceTracks("local-missing", listOf(a), listOf("spotify:track:1"))

        assertNull(result)
        assertEquals(0L, sourceUriRowCount())
    }

    @Test
    fun deletingPlaylistForgetsItsSourceUris() = runTest {
        val library = library()
        val id = library.createImportedPlaylist(
            name = "Mix",
            tracks = listOf(track("a")),
            source = "https://open.spotify.com/playlist/X",
            sourceUris = listOf("spotify:track:1", "spotify:track:2"),
        )
        assertEquals(2L, sourceUriRowCount())

        assertTrue(library.deletePlaylist(id))
        assertNull(library.sourceMemory(id))
        assertEquals(0L, sourceUriRowCount())
    }

    @Test
    fun importedPlaylistsListsOnlySourcedNewestFirst() = runTest {
        val library = library()
        library.createPlaylist("Plain", listOf(track("p")))
        val olderId = library.createImportedPlaylist(
            name = "Older",
            tracks = listOf(track("1")),
            source = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
            sourceUris = listOf("spotify:track:1"),
        )
        val newerId = library.createImportedPlaylist(
            name = "Newer",
            tracks = listOf(track("2")),
            source = "https://music.youtube.com/playlist?list=PLabc123",
            sourceUris = listOf("yt:track:2"),
        )

        assertEquals(
            listOf(
                ImportedPlaylistRef(newerId, "Newer", "https://music.youtube.com/playlist?list=PLabc123"),
                ImportedPlaylistRef(olderId, "Older", "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"),
            ),
            library.importedPlaylists(),
        )
    }

    @Test
    fun migrationFrom7AddsEmptySource() = runTest {
        driver.execute(null, "DROP TABLE IF EXISTS playlist_source_uri", 0)
        driver.execute(null, "DROP TABLE playlist", 0)
        driver.execute(
            null,
            """
            CREATE TABLE playlist (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            "INSERT INTO playlist(id, name, description, created_at) VALUES ('local-v7', 'Lama', 'ket', 500)",
            0,
        )

        SenadaDatabase.Schema.migrate(driver, 7, 8)

        assertEquals(8L, SenadaDatabase.Schema.version)
        val library = library()
        val summary = library.playlists.first().single()
        assertEquals("local-v7", summary.id)
        assertEquals("", summary.source)
        assertEquals("", library.playlist("local-v7").first()!!.source)
        assertEquals(SourceMemory("Lama", emptySet(), emptySet()), library.sourceMemory("local-v7"))
        assertEquals(emptyList(), library.importedPlaylists())
    }
}
