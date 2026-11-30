package senada.offline

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import senada.catalog.CatalogException
import senada.catalog.ResolvedAudio
import senada.catalog.StreamResolver
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineDownloadsTest {
    private fun mockAudioHttp(payload: ByteArray, dispatcher: CoroutineDispatcher): HttpClient = HttpClient(
        MockEngine(
            MockEngineConfig().apply {
                this.dispatcher = dispatcher
                addHandler {
                    respond(
                        content = payload,
                        status = HttpStatusCode.OK,
                        headers = headersOf(
                            HttpHeaders.ContentType to listOf("audio/mp4"),
                            HttpHeaders.ContentLength to listOf(payload.size.toString()),
                        ),
                    )
                }
            },
        ),
    ) { install(HttpTimeout) }

    private fun ytTrack(n: Int) = Track(
        id = "yt:track:song$n",
        title = "Lagu $n",
        artists = listOf("Artis"),
        durationMs = 180_000L,
        source = YOUTUBE_MUSIC_SOURCE,
    )

    private fun localTrack(name: String) = Track(
        id = "local:$name.m4a",
        title = "Lokal $name",
        artists = listOf("Perangkat"),
        source = "local",
    )

    @Test
    fun queuing200TracksNeverRunsMoreThanThreeTransfersAtOnce() = runTest {
        val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-batch-200-${Random.nextLong()}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        var inFlight = 0
        var maxInFlight = 0
        var resolvedCount = 0
        val resolver = object : StreamResolver {
            override suspend fun resolve(track: Track, saveData: Boolean): ResolvedAudio {
                inFlight++
                if (inFlight > maxInFlight) maxInFlight = inFlight
                resolvedCount++
                try {
                    // Menahan sebentar agar transfer yang berjalan bersamaan benar-benar tumpang tindih.
                    delay(10)
                    return ResolvedAudio("https://example.invalid/${track.id}.m4a", durationMs = 180_000L)
                } finally {
                    inFlight--
                }
            }
        }
        val payload = ByteArray(1024) { 7 }
        val http = mockAudioHttp(payload, dispatcher)
        try {
            val store = OfflineStore(root, FileSystem.SYSTEM) { "file://$it" }
            val downloads = OfflineDownloads(
                store = store,
                resolver = resolver,
                http = http,
                readLyrics = { null },
                scope = this,
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()
            assertTrue(downloads.status.value.ready)

            val tracks = (1..200).map(::ytTrack)
            val outcome = downloads.downloadAll(tracks)
            assertEquals(200, outcome.queuedCount)
            assertEquals(0, outcome.skippedCount)
            assertEquals(200, downloads.status.value.queuedIds.size)

            advanceUntilIdle()

            assertEquals(3, maxInFlight)
            assertEquals(200, resolvedCount)
            assertEquals(200, downloads.status.value.downloadedIds.size)
            assertTrue(downloads.status.value.queuedIds.isEmpty())
            assertTrue(downloads.status.value.downloadingIds.isEmpty())
            assertTrue(downloads.state.value.tasks.isEmpty())
        } finally {
            http.close()
            FileSystem.SYSTEM.deleteRecursively(root, mustExist = false)
        }
    }

    @Test
    fun coarseStatusDoesNotEmitOnIntermediateDownloadProgressTicks() = runTest {
        val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-coarse-ticks-${Random.nextLong()}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val resolver = object : StreamResolver {
            override suspend fun resolve(track: Track, saveData: Boolean): ResolvedAudio =
                ResolvedAudio("https://example.invalid/${track.id}.m4a", durationMs = 180_000L)
        }
        // Payload 256 KB menghasilkan beberapa potongan baca 64 KB sehingga progress(percent) terpanggil berulang.
        val payload = ByteArray(256 * 1024) { 3 }
        val http = mockAudioHttp(payload, dispatcher)
        try {
            val store = OfflineStore(root, FileSystem.SYSTEM) { "file://$it" }
            val downloads = OfflineDownloads(
                store = store,
                resolver = resolver,
                http = http,
                readLyrics = { null },
                scope = this,
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()

            val statusEmissions = mutableListOf<OfflineStatusSnapshot>()
            val collector = downloads.status.onEach { statusEmissions += it }.launchIn(backgroundScope)
            runCurrent()
            statusEmissions.clear()

            val track = ytTrack(1)
            downloads.downloadAll(listOf(track))
            advanceUntilIdle()
            collector.cancel()

            // Hanya boleh memancarkan transisi tahap: Queued -> Downloading -> Downloaded (tanpa tick persen).
            val downloadingTransitions = statusEmissions.count { track.id in it.downloadingIds }
            assertEquals(1, downloadingTransitions)
            assertTrue(track.id in downloads.status.value.downloadedIds)
        } finally {
            http.close()
            FileSystem.SYSTEM.deleteRecursively(root, mustExist = false)
        }
    }

    @Test
    fun cancelAllStopsOnlyTargetedCollectionWhileKeepingOtherCollectionAndFailedTasks() = runTest {
        val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-cancel-iso-${Random.nextLong()}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val t1 = ytTrack(1) // gagal dulu di koleksi A
        val t2 = ytTrack(2) // sedang mengunduh di koleksi A (ditahan gate)
        val t3 = ytTrack(3) // mengantre di koleksi A
        val t4 = ytTrack(4) // mengantre di koleksi B (tidak boleh batal)
        val t2Started = CompletableDeferred<Unit>()
        val t2Gate = CompletableDeferred<Unit>()
        var failT1 = true

        val resolver = object : StreamResolver {
            override suspend fun resolve(track: Track, saveData: Boolean): ResolvedAudio {
                if (track.id == t1.id && failT1) {
                    throw CatalogException(CatalogException.Kind.Network, "offline")
                }
                if (track.id == t2.id) {
                    t2Started.complete(Unit)
                    t2Gate.await()
                }
                return ResolvedAudio("https://example.invalid/${track.id}.m4a", durationMs = 180_000L)
            }
        }
        val payload = ByteArray(1024) { 1 }
        val http = mockAudioHttp(payload, dispatcher)
        try {
            val store = OfflineStore(root, FileSystem.SYSTEM) { "file://$it" }
            val downloads = OfflineDownloads(
                store = store,
                resolver = resolver,
                http = http,
                readLyrics = { null },
                scope = this,
                ioDispatcher = dispatcher,
                maxParallel = 1,
            )
            advanceUntilIdle()

            downloads.downloadAll(listOf(t1, t2, t3, localTrack("skip")))
            downloads.downloadAll(listOf(t4))
            runCurrent()
            t2Started.await()

            // Pada titik ini: t1 Failed, t2 Downloading, t3 & t4 Queued.
            assertTrue(t1.id in downloads.status.value.failedIds)
            assertTrue(t2.id in downloads.status.value.downloadingIds)
            assertEquals(setOf(t3.id, t4.id), downloads.status.value.queuedIds)

            // Batalkan hanya koleksi A (t1, t2, t3): t2 & t3 batal, t1 tetap Failed, t4 lanjut sampai selesai.
            val cancelled = downloads.cancelAll(listOf(t1.id, t2.id, t3.id))
            assertEquals(2, cancelled)
            assertFalse(t2.id in downloads.status.value.downloadingIds)
            assertFalse(t3.id in downloads.status.value.queuedIds)
            assertTrue(t1.id in downloads.status.value.failedIds)
            assertTrue(t4.id in downloads.status.value.queuedIds || t4.id in downloads.status.value.downloadingIds)

            advanceUntilIdle()
            assertTrue(t4.id in downloads.status.value.downloadedIds)
            assertFalse(t2.id in downloads.status.value.downloadedIds)
            assertFalse(t3.id in downloads.status.value.downloadedIds)
            assertTrue(t1.id in downloads.status.value.failedIds)

            // Coba lagi yang gagal hanya mengantrekan t1; t2 & t3 tidak ikut diunduh.
            failT1 = false
            val retried = downloads.retryFailed(listOf(t1, t2, t3))
            assertEquals(1, retried)
            advanceUntilIdle()
            assertTrue(t1.id in downloads.status.value.downloadedIds)
            assertFalse(t2.id in downloads.status.value.downloadedIds)
            assertFalse(t3.id in downloads.status.value.downloadedIds)
        } finally {
            http.close()
            FileSystem.SYSTEM.deleteRecursively(root, mustExist = false)
        }
    }

    @Test
    fun removeAllDeletesOnlyTargetedCollectionFiles() = runTest {
        val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-remove-iso-${Random.nextLong()}"
        val dispatcher = StandardTestDispatcher(testScheduler)
        val t1 = ytTrack(1)
        val t2 = ytTrack(2)
        val t3 = ytTrack(3)
        val resolver = object : StreamResolver {
            override suspend fun resolve(track: Track, saveData: Boolean): ResolvedAudio =
                ResolvedAudio("https://example.invalid/${track.id}.m4a", durationMs = 180_000L)
        }
        val payload = ByteArray(512) { 5 }
        val http = mockAudioHttp(payload, dispatcher)
        try {
            val store = OfflineStore(root, FileSystem.SYSTEM) { "file://$it" }
            val downloads = OfflineDownloads(
                store = store,
                resolver = resolver,
                http = http,
                readLyrics = { null },
                scope = this,
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()

            downloads.downloadAll(listOf(t1, t2, t3))
            advanceUntilIdle()
            assertEquals(setOf(t1.id, t2.id, t3.id), downloads.status.value.downloadedIds)

            // Hapus hanya koleksi A (t1, t2, plus file lokal yang dilewati); t3 harus tetap ada di disk dan state.
            val removed = downloads.removeAll(listOf(t1, t2, localTrack("keep")))
            assertEquals(2, removed)
            advanceUntilIdle()

            assertEquals(setOf(t3.id), downloads.status.value.downloadedIds)
            assertNull(store.find(t1))
            assertNull(store.find(t2))
            assertNotNull(store.find(t3))
        } finally {
            http.close()
            FileSystem.SYSTEM.deleteRecursively(root, mustExist = false)
        }
    }
}
