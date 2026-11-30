package senada.offline

import kotlinx.coroutines.flow.StateFlow
import senada.model.Track

/**
 * Potret status kasar seluruh unduhan tanpa persentase progres.
 * Hanya berubah saat lagu berpindah tahap (antrean, mengunduh, terunduh, gagal, atau dihapus)
 * sehingga halaman koleksi besar tidak menghitung ulang tiap tick persen.
 */
internal data class OfflineStatusSnapshot(
    val ready: Boolean = false,
    val downloadedIds: Set<String> = emptySet(),
    val queuedIds: Set<String> = emptySet(),
    val downloadingIds: Set<String> = emptySet(),
    val failedIds: Set<String> = emptySet(),
)

/** Hasil pengantrean unduhan satu koleksi. */
internal data class CollectionDownloadQueueOutcome(
    val queuedCount: Int,
    val skippedCount: Int,
    val alreadyDownloadedCount: Int,
    val alreadyActiveCount: Int,
)

/** Antarmuka operasi unduhan koleksi agar logika status dan aksi mudah diuji dengan fake. */
internal interface OfflineDownloadGateway {
    val status: StateFlow<OfflineStatusSnapshot>
    fun downloadAll(tracks: List<Track>): CollectionDownloadQueueOutcome
    fun cancelAll(trackIds: Collection<String>): Int
    fun retryFailed(tracks: List<Track>): Int
    fun removeAll(tracks: List<Track>): Int
}

/** Tahap ringkas status unduhan offline untuk satu halaman koleksi. */
internal enum class CollectionDownloadPhase {
    Empty,
    UnsupportedOnly,
    Idle,
    Downloading,
    Downloaded,
}

/** Ringkasan jumlah dan tahap unduhan offline satu koleksi lagu. */
internal data class CollectionDownloadSummary(
    val ready: Boolean,
    val totalUniqueTracks: Int,
    val downloadableCount: Int,
    val skippedCount: Int,
    val downloadedCount: Int,
    val downloadingCount: Int,
    val queuedCount: Int,
    val failedCount: Int,
) {
    /** Jumlah lagu dari koleksi ini yang sedang mengunduh atau menunggu di antrean. */
    val activeCount: Int get() = downloadingCount + queuedCount

    /** Jumlah lagu yang belum terunduh, belum diantrekan, dan tidak sedang gagal. */
    val notDownloadedCount: Int
        get() = (downloadableCount - downloadedCount - activeCount - failedCount).coerceAtLeast(0)

    /** Jumlah lagu yang akan masuk antrean jika "Unduh semua" dipilih (belum terunduh dan yang gagal). */
    val queueableCount: Int get() = notDownloadedCount + failedCount

    val phase: CollectionDownloadPhase
        get() = when {
            totalUniqueTracks == 0 -> CollectionDownloadPhase.Empty
            downloadableCount == 0 -> CollectionDownloadPhase.UnsupportedOnly
            activeCount > 0 -> CollectionDownloadPhase.Downloading
            downloadedCount >= downloadableCount -> CollectionDownloadPhase.Downloaded
            else -> CollectionDownloadPhase.Idle
        }

    /** Rasio lagu terunduh dibanding total lagu yang dapat diunduh; null saat belum ada yang selesai. */
    val progressFraction: Float?
        get() = if (downloadableCount > 0 && downloadedCount > 0) {
            (downloadedCount.toFloat() / downloadableCount.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    companion object {
        /** Placeholder saat daftar lengkap koleksi berhalaman masih dimuat dari database. */
        fun loading(totalTracksHint: Int): CollectionDownloadSummary {
            val count = totalTracksHint.coerceAtLeast(0)
            return CollectionDownloadSummary(
                ready = false,
                totalUniqueTracks = count,
                downloadableCount = count,
                skippedCount = 0,
                downloadedCount = 0,
                downloadingCount = 0,
                queuedCount = 0,
                failedCount = 0,
            )
        }
    }
}

/** Keputusan sebelum mengantrekan unduhan koleksi (konfirmasi hemat data, semua dilewati, atau langsung jalan). */
internal sealed interface CollectionDownloadDecision {
    data class NeedsMobileDataConfirmation(
        val tracksToQueue: Int,
        val skippedCount: Int,
        val retryOnly: Boolean,
    ) : CollectionDownloadDecision

    data class NoDownloadableTracks(val skippedCount: Int) : CollectionDownloadDecision

    data class Proceed(val retryOnly: Boolean) : CollectionDownloadDecision
}

/** Menghitung ringkasan unduhan satu koleksi dari daftar lagu dan potret status kasar. */
internal fun summarizeCollectionDownloads(
    tracks: List<Track>,
    snapshot: OfflineStatusSnapshot,
): CollectionDownloadSummary {
    val seen = HashSet<String>(tracks.size)
    var totalUnique = 0
    var downloadable = 0
    var skipped = 0
    var downloaded = 0
    var downloading = 0
    var queued = 0
    var failed = 0

    for (track in tracks) {
        if (!seen.add(track.id)) continue
        totalUnique++
        if (!canDownloadOffline(track)) {
            skipped++
            continue
        }
        downloadable++
        when {
            track.id in snapshot.downloadedIds -> downloaded++
            track.id in snapshot.downloadingIds -> downloading++
            track.id in snapshot.queuedIds -> queued++
            track.id in snapshot.failedIds -> failed++
        }
    }

    return CollectionDownloadSummary(
        ready = snapshot.ready,
        totalUniqueTracks = totalUnique,
        downloadableCount = downloadable,
        skippedCount = skipped,
        downloadedCount = downloaded,
        downloadingCount = downloading,
        queuedCount = queued,
        failedCount = failed,
    )
}

/** Memutuskan apakah unduhan koleksi perlu konfirmasi data seluler saat mode Hemat data aktif. */
internal fun shouldConfirmMobileDataDownload(dataSaverActive: Boolean, tracksToQueue: Int): Boolean =
    dataSaverActive && tracksToQueue > 0

/** Mengevaluasi aksi unduh koleksi terhadap aturan lagu dilewati dan mode Hemat data. */
internal fun evaluateCollectionDownload(
    summary: CollectionDownloadSummary,
    dataSaverActive: Boolean,
    retryOnly: Boolean = false,
): CollectionDownloadDecision {
    if (!retryOnly && summary.downloadableCount == 0 && summary.skippedCount > 0) {
        return CollectionDownloadDecision.NoDownloadableTracks(summary.skippedCount)
    }
    val tracksToQueue = if (retryOnly) summary.failedCount else summary.queueableCount
    if (shouldConfirmMobileDataDownload(dataSaverActive, tracksToQueue)) {
        return CollectionDownloadDecision.NeedsMobileDataConfirmation(
            tracksToQueue = tracksToQueue,
            skippedCount = if (retryOnly) 0 else summary.skippedCount,
            retryOnly = retryOnly,
        )
    }
    return CollectionDownloadDecision.Proceed(retryOnly = retryOnly)
}

/** Mengantrekan semua lagu yang dapat diunduh dan belum terunduh/aktif dari koleksi ini. */
internal fun OfflineDownloadGateway.downloadCollection(tracks: List<Track>): CollectionDownloadQueueOutcome =
    downloadAll(tracks)

/** Membatalkan hanya tugas antrean/berjalan milik koleksi ini tanpa mengganggu koleksi lain. */
internal fun OfflineDownloadGateway.cancelCollectionDownloads(tracks: List<Track>): Int =
    cancelAll(tracks.map { it.id })

/** Mencoba mengunduh ulang hanya lagu yang gagal dari koleksi ini. */
internal fun OfflineDownloadGateway.retryCollectionFailed(tracks: List<Track>): Int =
    retryFailed(tracks)

/** Menghapus berkas offline hanya untuk lagu-lagu di koleksi ini. */
internal fun OfflineDownloadGateway.removeCollectionDownloads(tracks: List<Track>): Int =
    removeAll(tracks)
