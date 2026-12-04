package senada.library

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import senada.model.Track

/** File unduhan satu lagu di penyimpanan aplikasi. */
internal data class DownloadRecord(val fileName: String, val loudnessDb: Double?)

internal data class DownloadSummary(val count: Long, val sizeBytes: Long)

/** Mencatat lagu yang selesai diunduh; metadata lagu disimpan agar tampil di Library saat offline. */
internal suspend fun LibraryRepository.recordDownload(
    track: Track,
    fileName: String,
    sizeBytes: Long,
    loudnessDb: Double?,
) = write {
    upsert(track)
    database.downloadQueries.recordDownload(track.id, fileName, sizeBytes, loudnessDb, now())
}

/** Menghapus catatan unduhan dan mengembalikan nama file yang perlu dihapus dari penyimpanan. */
internal suspend fun LibraryRepository.removeDownloads(trackIds: Collection<String>): List<String> = write {
    val removed = trackIds.mapNotNull { id ->
        database.downloadQueries.downloadOf(id).executeAsOneOrNull()?.file_name?.also {
            database.downloadQueries.removeDownload(id)
        }
    }
    queries.deleteUnusedTracks()
    removed
}

internal suspend fun LibraryRepository.removeAllDownloads(): List<String> = write {
    val names = database.downloadQueries.downloadFileNames().executeAsList()
    database.downloadQueries.removeAllDownloads()
    queries.deleteUnusedTracks()
    names
}

internal suspend fun LibraryRepository.downloadOf(trackId: String): DownloadRecord? = withContext(dispatcher) {
    database.downloadQueries.downloadOf(trackId).executeAsOneOrNull()?.let { DownloadRecord(it.file_name, it.loudness_db) }
}

internal suspend fun LibraryRepository.downloadFileNames(): Set<String> = withContext(dispatcher) {
    database.downloadQueries.downloadFileNames().executeAsList().toSet()
}

internal fun LibraryRepository.downloadedIds(): Flow<Set<String>> =
    database.downloadQueries.downloadedIds().asFlow().mapToList(dispatcher).map { it.toSet() }

internal fun LibraryRepository.downloadedTracks(): Flow<List<Track>> =
    database.downloadQueries.downloadedTracks(::trackOf).asFlow().mapToList(dispatcher)

internal fun LibraryRepository.downloadSummary(): Flow<DownloadSummary> =
    database.downloadQueries.downloadSummary { count, size -> DownloadSummary(count, size) }
        .asFlow().mapToOne(dispatcher)
