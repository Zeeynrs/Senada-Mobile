package senada.download

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use
import senada.catalog.CatalogException
import senada.catalog.ResolvedAudio
import senada.db.SenadaDatabase
import senada.library.LibraryRepository
import senada.library.downloadedTracks
import senada.library.testLibraryDriver
import senada.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {
    private val fileSystem = FileSystem.SYSTEM
    private val directory: Path =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-download-test-${Random.nextLong().toULong()}"
    private val audio = Random(3).nextBytes(2_500)
    private val requestedRanges = mutableListOf<String?>()
    private val track = Track("yt:track:abcDEF12345", "Lagu", listOf("Senada"), 180_000, "https://art", "ytmusic")

    @AfterTest
    fun cleanUp() {
        fileSystem.deleteRecursively(directory, mustExist = false)
    }

    private val http = HttpClient(MockEngine { request ->
        val range = request.headers[HttpHeaders.Range]
        requestedRanges += range
        val (start, end) = range!!.removePrefix("bytes=").split('-').map(String::toInt)
        respond(audio.copyOfRange(start, minOf(end + 1, audio.size)), HttpStatusCode.PartialContent)
    }) { install(HttpTimeout) }

    private fun TestScope.manager(
        resolve: suspend (Track) -> ResolvedAudio = {
            ResolvedAudio("https://audio", loudnessDb = 2.0, contentLength = audio.size.toLong())
        },
    ): Pair<DownloadManager, LibraryRepository> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val library = LibraryRepository(SenadaDatabase(testLibraryDriver()), dispatcher = dispatcher, now = { 5L })
        val manager = DownloadManager(
            library = library,
            files = DownloadFiles(directory) { "file://$it" },
            resolve = resolve,
            http = http,
            scope = backgroundScope,
            fileSystem = fileSystem,
            ioDispatcher = dispatcher,
            chunkBytes = 1_000,
        )
        return manager to library
    }

    /** Unduhan memakai mesin HTTP sungguhan di thread lain; tunggu hasilnya dengan batas waktu nyata. */
    private suspend fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(10_000) { flow.first(predicate) } }

    @Test
    fun aSongIsFetchedInRangesAndPlaysFromTheFile() = runTest {
        val (manager, library) = manager()
        runCurrent()

        manager.download(listOf(track))
        await(manager.downloadedIds) { track.id in it }

        assertEquals(listOf<String?>("bytes=0-999", "bytes=1000-1999", "bytes=2000-2499"), requestedRanges)
        val written = fileSystem.source(directory / "abcDEF12345.m4a").buffer().use { it.readByteArray() }
        assertContentEquals(audio, written)
        assertEquals(setOf(track.id), manager.downloadedIds.value)
        assertEquals(emptyMap<String, DownloadProgress>(), manager.progress.value)
        assertEquals(listOf(track), library.downloadedTracks().first())
        val playable = manager.playable(track)
        assertEquals("file://${directory / "abcDEF12345.m4a"}", playable?.uri)
        assertEquals(2.0, playable?.loudnessDb)
    }

    @Test
    fun aFailedDownloadLeavesNoPartialFile() = runTest {
        val (manager, _) = manager(resolve = { throw CatalogException(CatalogException.Kind.Network, "offline") })
        runCurrent()

        manager.download(listOf(track))
        await(manager.progress) { it[track.id] is DownloadProgress.Failed }

        assertIs<DownloadProgress.Failed>(manager.progress.value[track.id])
        assertTrue(!fileSystem.exists(directory) || fileSystem.list(directory).isEmpty())
        assertNull(manager.playable(track))
    }

    @Test
    fun deletingRemovesTheFileAndRecord() = runTest {
        val (manager, _) = manager()
        manager.download(listOf(track))
        await(manager.downloadedIds) { track.id in it }

        manager.delete(listOf(track.id))
        await(manager.downloadedIds) { it.isEmpty() }

        assertEquals(emptySet<String>(), manager.downloadedIds.value)
        assertTrue(!fileSystem.exists(directory / "abcDEF12345.m4a"))
        assertNull(manager.playable(track))
    }

    @Test
    fun onlyYouTubeMusicSongsCanBeDownloaded() = runTest {
        val (manager, _) = manager()
        val local = Track("local:rekaman.m4a", "Rekaman", emptyList(), source = "local")

        manager.download(listOf(local))
        runCurrent()

        assertTrue(requestedRanges.isEmpty())
        assertEquals("abcDEF12345.m4a", DownloadManager.fileNameFor(track))
        assertNull(DownloadManager.fileNameFor(track.copy(id = "yt:track:../x")))
    }
}
