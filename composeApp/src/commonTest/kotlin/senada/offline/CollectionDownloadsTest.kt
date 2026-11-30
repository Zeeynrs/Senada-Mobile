package senada.offline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.model.Track

class CollectionDownloadsTest {
    private fun ytTrack(n: Int) = Track(
        id = "yt:track:vid$n",
        title = "Lagu $n",
        artists = listOf("Artis $n"),
        durationMs = 180_000L,
        source = YOUTUBE_MUSIC_SOURCE,
    )

    private fun localTrack(name: String) = Track(
        id = "local:$name.m4a",
        title = "Rekaman $name",
        artists = listOf("Lokal"),
        durationMs = 120_000L,
        source = "local",
    )

    private fun demoTrack(id: String) = Track(
        id = "demo:$id",
        title = "Demo $id",
        artists = listOf("Senada"),
        durationMs = 90_000L,
        source = "demo",
    )

    /** Fake [OfflineDownloadGateway] untuk menguji isolasi antar koleksi tanpa jaringan maupun berkas. */
    private class FakeOfflineDownloadGateway(
        initial: OfflineStatusSnapshot = OfflineStatusSnapshot(ready = true),
    ) : OfflineDownloadGateway {
        private val mutableStatus = MutableStateFlow(initial)
        override val status: StateFlow<OfflineStatusSnapshot> = mutableStatus.asStateFlow()

        override fun downloadAll(tracks: List<Track>): CollectionDownloadQueueOutcome {
            val unique = tracks.distinctBy { it.id }
            val current = mutableStatus.value
            var skipped = 0
            var alreadyDownloaded = 0
            var alreadyActive = 0
            val toQueue = mutableListOf<String>()
            for (track in unique) {
                when {
                    !canDownloadOffline(track) -> skipped++
                    track.id in current.downloadedIds -> alreadyDownloaded++
                    track.id in current.downloadingIds || track.id in current.queuedIds -> alreadyActive++
                    else -> toQueue += track.id
                }
            }
            if (toQueue.isNotEmpty()) {
                mutableStatus.update { snapshot ->
                    snapshot.copy(
                        queuedIds = snapshot.queuedIds + toQueue,
                        failedIds = snapshot.failedIds - toQueue.toSet(),
                    )
                }
            }
            return CollectionDownloadQueueOutcome(
                queuedCount = toQueue.size,
                skippedCount = skipped,
                alreadyDownloadedCount = alreadyDownloaded,
                alreadyActiveCount = alreadyActive,
            )
        }

        override fun cancelAll(trackIds: Collection<String>): Int {
            val targets = trackIds.toSet()
            var cancelled = 0
            mutableStatus.update { snapshot ->
                val cancelledQueued = snapshot.queuedIds.intersect(targets)
                val cancelledDownloading = snapshot.downloadingIds.intersect(targets)
                cancelled = cancelledQueued.size + cancelledDownloading.size
                snapshot.copy(
                    queuedIds = snapshot.queuedIds - targets,
                    downloadingIds = snapshot.downloadingIds - targets,
                )
            }
            return cancelled
        }

        override fun retryFailed(tracks: List<Track>): Int {
            val targets = tracks.distinctBy { it.id }
                .filter { canDownloadOffline(it) && it.id in mutableStatus.value.failedIds && it.id !in mutableStatus.value.downloadedIds }
                .map { it.id }
            if (targets.isEmpty()) return 0
            mutableStatus.update { snapshot ->
                snapshot.copy(
                    queuedIds = snapshot.queuedIds + targets,
                    failedIds = snapshot.failedIds - targets.toSet(),
                )
            }
            return targets.size
        }

        override fun removeAll(tracks: List<Track>): Int {
            val targets = tracks.mapTo(HashSet()) { it.id }
            var removed = 0
            mutableStatus.update { snapshot ->
                val matching = snapshot.downloadedIds.intersect(targets)
                removed = matching.size
                snapshot.copy(downloadedIds = snapshot.downloadedIds - targets)
            }
            return removed
        }
    }

    @Test
    fun summarizesCountsPhasesDeduplicationAndSkipRules() {
        val t1 = ytTrack(1)
        val t2 = ytTrack(2)
        val t3 = ytTrack(3)
        val t4 = ytTrack(4)
        val t5 = ytTrack(5)
        val local1 = localTrack("voice1")
        val demo1 = demoTrack("sample")

        // Daftar campuran: duplikat t1, lagu lokal, dan demo; progres campuran.
        val collection = listOf(t1, t1, t2, t3, t4, t5, local1, local1, demo1)
        val snapshot = OfflineStatusSnapshot(
            ready = true,
            downloadedIds = setOf(t1.id, "yt:track:unrelated"),
            downloadingIds = setOf(t2.id),
            queuedIds = setOf(t3.id, "yt:track:other-queued"),
            failedIds = setOf(t4.id, "yt:track:other-failed"),
        )

        val summary = summarizeCollectionDownloads(collection, snapshot)
        assertTrue(summary.ready)
        assertEquals(7, summary.totalUniqueTracks)
        assertEquals(5, summary.downloadableCount)
        assertEquals(2, summary.skippedCount)
        assertEquals(1, summary.downloadedCount)
        assertEquals(1, summary.downloadingCount)
        assertEquals(1, summary.queuedCount)
        assertEquals(2, summary.activeCount)
        assertEquals(1, summary.failedCount)
        assertEquals(1, summary.notDownloadedCount)
        assertEquals(2, summary.queueableCount)
        assertEquals(CollectionDownloadPhase.Downloading, summary.phase)
        assertEquals(0.2f, summary.progressFraction)
    }

    @Test
    fun phaseTransitionsBetweenEmptyUnsupportedOnlyIdleDownloadingAndDownloaded() {
        val ready = OfflineStatusSnapshot(ready = true)
        assertEquals(CollectionDownloadPhase.Empty, summarizeCollectionDownloads(emptyList(), ready).phase)

        val localOnly = listOf(localTrack("a"), demoTrack("b"))
        val unsupported = summarizeCollectionDownloads(localOnly, ready)
        assertEquals(CollectionDownloadPhase.UnsupportedOnly, unsupported.phase)
        assertEquals(0, unsupported.downloadableCount)
        assertEquals(2, unsupported.skippedCount)
        assertNull(unsupported.progressFraction)

        val mixed = listOf(ytTrack(1), ytTrack(2), localTrack("a"))
        val idle = summarizeCollectionDownloads(mixed, ready)
        assertEquals(CollectionDownloadPhase.Idle, idle.phase)
        assertNull(idle.progressFraction)

        val downloadingFirst = summarizeCollectionDownloads(
            mixed,
            ready.copy(downloadingIds = setOf(ytTrack(1).id), queuedIds = setOf(ytTrack(2).id)),
        )
        assertEquals(CollectionDownloadPhase.Downloading, downloadingFirst.phase)
        assertNull(downloadingFirst.progressFraction)

        // Jika seluruh lagu yang dapat diunduh sudah terunduh, status menjadi Downloaded meski ada lagu lokal dilewati.
        val done = summarizeCollectionDownloads(
            mixed,
            ready.copy(downloadedIds = setOf(ytTrack(1).id, ytTrack(2).id)),
        )
        assertEquals(CollectionDownloadPhase.Downloaded, done.phase)
        assertEquals(2, done.downloadedCount)
        assertEquals(2, done.downloadableCount)
        assertEquals(1, done.skippedCount)
        assertEquals(1f, done.progressFraction)
    }

    @Test
    fun dataSaverRequiresConfirmationOnlyWhenActiveAndTracksWillBeQueued() {
        val tracks = listOf(ytTrack(1), ytTrack(2), localTrack("a"))
        val idleSummary = summarizeCollectionDownloads(tracks, OfflineStatusSnapshot(ready = true))

        val confirmDownload = evaluateCollectionDownload(idleSummary, dataSaverActive = true)
        val confirm = assertIs<CollectionDownloadDecision.NeedsMobileDataConfirmation>(confirmDownload)
        assertEquals(2, confirm.tracksToQueue)
        assertEquals(1, confirm.skippedCount)
        assertFalse(confirm.retryOnly)

        assertIs<CollectionDownloadDecision.Proceed>(
            evaluateCollectionDownload(idleSummary, dataSaverActive = false),
        )

        // Koleksi khusus file lokal tidak perlu dialog konfirmasi data seluler.
        val localSummary = summarizeCollectionDownloads(listOf(localTrack("a"), localTrack("b")), OfflineStatusSnapshot(ready = true))
        val skippedOnly = assertIs<CollectionDownloadDecision.NoDownloadableTracks>(
            evaluateCollectionDownload(localSummary, dataSaverActive = true),
        )
        assertEquals(2, skippedOnly.skippedCount)

        // Coba lagi yang gagal juga meminta konfirmasi saat hemat data aktif.
        val failedSummary = summarizeCollectionDownloads(
            tracks,
            OfflineStatusSnapshot(ready = true, downloadedIds = setOf(ytTrack(1).id), failedIds = setOf(ytTrack(2).id)),
        )
        val retryConfirm = assertIs<CollectionDownloadDecision.NeedsMobileDataConfirmation>(
            evaluateCollectionDownload(failedSummary, dataSaverActive = true, retryOnly = true),
        )
        assertEquals(1, retryConfirm.tracksToQueue)
        assertTrue(retryConfirm.retryOnly)
    }

    @Test
    fun collectionActionsCancelRemoveAndRetryOnlyThatCollection() {
        val colA = listOf(ytTrack(1), ytTrack(2), ytTrack(3), localTrack("l1"))
        val colB = listOf(ytTrack(4), ytTrack(5))
        val fake = FakeOfflineDownloadGateway(
            OfflineStatusSnapshot(
                ready = true,
                downloadedIds = setOf(ytTrack(1).id, ytTrack(4).id),
                downloadingIds = setOf(ytTrack(2).id),
                queuedIds = setOf(ytTrack(5).id),
                failedIds = setOf(ytTrack(3).id),
            ),
        )

        // Batalkan koleksi A hanya menghentikan lagu antrean/aktif milik A; lagu gagal A dan tugas B tetap utuh.
        val cancelledA = fake.cancelCollectionDownloads(colA)
        assertEquals(1, cancelledA)
        assertFalse(ytTrack(2).id in fake.status.value.downloadingIds)
        assertTrue(ytTrack(3).id in fake.status.value.failedIds)
        assertTrue(ytTrack(5).id in fake.status.value.queuedIds)

        // Coba lagi yang gagal milik A hanya mengantrekan ytTrack(3), tidak menyentuh ytTrack(2) yang belum gagal.
        val retriedA = fake.retryCollectionFailed(colA)
        assertEquals(1, retriedA)
        assertTrue(ytTrack(3).id in fake.status.value.queuedIds)
        assertFalse(ytTrack(2).id in fake.status.value.queuedIds)
        assertFalse(ytTrack(3).id in fake.status.value.failedIds)

        // Unduh semua koleksi A hanya mengantrekan sisa yang belum terunduh/aktif (ytTrack(2)) dan melewati lokal.
        val queuedA = fake.downloadCollection(colA)
        assertEquals(1, queuedA.queuedCount)
        assertEquals(1, queuedA.skippedCount)
        assertEquals(1, queuedA.alreadyDownloadedCount)
        assertEquals(1, queuedA.alreadyActiveCount)

        // Hapus unduhan koleksi A hanya menghapus berkas milik A (ytTrack(1)), berkas milik B (ytTrack(4)) tetap ada.
        val removedA = fake.removeCollectionDownloads(colA)
        assertEquals(1, removedA)
        assertFalse(ytTrack(1).id in fake.status.value.downloadedIds)
        assertTrue(ytTrack(4).id in fake.status.value.downloadedIds)
    }
}
