package senada.download

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use
import senada.catalog.CatalogException
import senada.catalog.ResolvedAudio
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.library.LibraryRepository
import senada.library.downloadFileNames
import senada.library.downloadOf
import senada.library.downloadedIds
import senada.library.recordDownload
import senada.library.removeAllDownloads
import senada.library.removeDownloads
import senada.model.Track

/** Folder unduhan milik aplikasi dan cara membuat URI `file://` yang bisa diputar pemutar native. */
internal class DownloadFiles(val directory: Path, val uriOf: (Path) -> String)

internal sealed interface DownloadProgress {
    data object Waiting : DownloadProgress

    /** [fraction] dari 0 hingga 1, atau null bila ukuran file belum diketahui. */
    data class Running(val fraction: Float?) : DownloadProgress

    data class Failed(val message: String) : DownloadProgress
}

/** Lagu unduhan yang siap diputar tanpa jaringan. */
internal data class DownloadedAudio(val uri: String, val loudnessDb: Double?)

/**
 * Mengunduh lagu YouTube Music satu per satu ke folder aplikasi, terpisah dari cache sementara.
 * Audio diambil per potongan dengan header Range karena YouTube memperlambat unduhan utuh. File
 * ditulis ke `.part` lalu dipindah setelah lengkap, sehingga file setengah jadi tidak pernah diputar.
 */
internal class DownloadManager(
    private val library: LibraryRepository,
    private val files: DownloadFiles,
    private val resolve: suspend (Track) -> ResolvedAudio,
    private val http: HttpClient,
    private val scope: CoroutineScope,
    private val fileSystem: FileSystem,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val chunkBytes: Long = DEFAULT_CHUNK_BYTES,
) {
    private val mutableProgress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    /** Lagu yang menunggu, sedang diunduh, atau gagal; lagu yang selesai ada di [downloadedIds]. */
    val progress: StateFlow<Map<String, DownloadProgress>> = mutableProgress.asStateFlow()

    val downloadedIds: StateFlow<Set<String>> = library.downloadedIds()
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val pending = ArrayDeque<Track>()
    private var worker: Job? = null
    private var current: Pair<String, Job>? = null

    /** Pembersihan awal selesai sebelum unduhan pertama, supaya file baru tidak dianggap sisa. */
    private val reconciled = scope.async { runCatching { reconcile() } }

    fun canDownload(track: Track) = track.source == YOUTUBE_MUSIC_SOURCE && fileNameFor(track) != null

    /** Menambahkan lagu yang belum diunduh ke antrean unduhan; lagu yang gagal dicoba lagi. */
    fun download(tracks: List<Track>) {
        val done = downloadedIds.value
        val busy = pending.mapTo(mutableSetOf()) { it.id } + listOfNotNull(current?.first)
        val added = tracks.distinctBy { it.id }.filter { canDownload(it) && it.id !in done && it.id !in busy }
        if (added.isEmpty()) return
        pending += added
        mutableProgress.update { map -> map + added.associate { it.id to DownloadProgress.Waiting } }
        if (worker?.isActive != true) worker = scope.launch { drain() }
    }

    fun cancel(trackId: String) {
        pending.removeAll { it.id == trackId }
        current?.takeIf { it.first == trackId }?.second?.cancel()
        mutableProgress.update { it - trackId }
    }

    fun cancelAll() {
        pending.clear()
        current?.second?.cancel()
        mutableProgress.value = emptyMap()
    }

    /** Menghapus unduhan; lagu tetap ada di favorit atau playlist dan diputar lagi dari internet. */
    suspend fun delete(trackIds: Collection<String>) {
        trackIds.forEach(::cancel)
        val names = library.removeDownloads(trackIds)
        withContext(ioDispatcher + NonCancellable) { names.forEach { deleteQuietly(files.directory / it) } }
    }

    suspend fun deleteAll() {
        cancelAll()
        library.removeAllDownloads()
        withContext(ioDispatcher + NonCancellable) {
            if (fileSystem.exists(files.directory)) {
                fileSystem.list(files.directory).forEach(::deleteQuietly)
            }
        }
    }

    /** Alamat file unduhan [track], atau null bila belum diunduh atau filenya hilang. */
    suspend fun playable(track: Track): DownloadedAudio? {
        if (!canDownload(track)) return null
        val record = library.downloadOf(track.id) ?: return null
        val path = files.directory / record.fileName
        val exists = withContext(ioDispatcher) { fileSystem.exists(path) }
        return if (exists) DownloadedAudio(files.uriOf(path), record.loudnessDb) else null
    }

    private suspend fun drain() {
        reconciled.await()
        while (true) {
            val track = pending.removeFirstOrNull() ?: return
            val job = scope.launch { downloadOne(track) }
            current = track.id to job
            job.join()
            current = null
        }
    }

    private suspend fun downloadOne(track: Track) {
        val fileName = fileNameFor(track) ?: return
        val part = files.directory / "$fileName$PART_SUFFIX"
        val target = files.directory / fileName
        mutableProgress.update { it + (track.id to DownloadProgress.Running(null)) }
        try {
            val audio = resolve(track)
            val size = withContext(ioDispatcher) { fetchTo(audio, part, track.id) }
            withContext(ioDispatcher) { fileSystem.atomicMove(part, target) }
            library.recordDownload(track, fileName, size, audio.loudnessDb)
            mutableProgress.update { it - track.id }
        } catch (e: CancellationException) {
            withContext(NonCancellable + ioDispatcher) { deleteQuietly(part) }
            throw e
        } catch (e: Exception) {
            withContext(NonCancellable + ioDispatcher) { deleteQuietly(part) }
            val message = (e as? CatalogException)?.userMessage ?: "Unduhan gagal. Periksa koneksi lalu coba lagi."
            mutableProgress.update { it + (track.id to DownloadProgress.Failed(message)) }
        }
    }

    /** Menulis audio ke [part] per potongan dan mengembalikan ukurannya. */
    private suspend fun fetchTo(audio: ResolvedAudio, part: Path, trackId: String): Long {
        fileSystem.createDirectories(files.directory)
        deleteQuietly(part)
        val total = audio.contentLength?.takeIf { it > 0 }
        var written = 0L
        fileSystem.sink(part).buffer().use { sink ->
            while (total == null || written < total) {
                val end = (written + chunkBytes - 1).let { if (total != null) minOf(it, total - 1) else it }
                val response = http.get(audio.location) {
                    header(HttpHeaders.Range, "bytes=$written-$end")
                    audio.headers.forEach { (name, value) -> header(name, value) }
                    timeout { requestTimeoutMillis = CHUNK_TIMEOUT_MS }
                }
                if (response.status == HttpStatusCode.RequestedRangeNotSatisfiable && total == null) break
                if (!response.status.isSuccess()) {
                    throw CatalogException(CatalogException.Kind.Network, "Download HTTP ${response.status.value}")
                }
                val bytes = response.bodyAsBytes()
                if (bytes.isEmpty()) break
                sink.write(bytes)
                written += bytes.size
                val fraction = total?.let { (written.toFloat() / it).coerceAtMost(1f) }
                mutableProgress.update { it + (trackId to DownloadProgress.Running(fraction)) }
                // Server yang mengabaikan Range mengirim seluruh file sekaligus.
                if (response.status == HttpStatusCode.OK || (total == null && bytes.size < chunkBytes)) break
            }
        }
        if (total != null && written != total) throw IOException("Unduhan tidak lengkap: $written dari $total byte")
        return written
    }

    /** Membersihkan sisa `.part`, file tanpa catatan, dan catatan yang filenya sudah hilang. */
    private suspend fun reconcile() {
        val recorded = library.downloadFileNames()
        val present = withContext(ioDispatcher) {
            if (!fileSystem.exists(files.directory)) return@withContext emptySet()
            fileSystem.list(files.directory).mapNotNullTo(mutableSetOf()) { path ->
                if (path.name in recorded) path.name else null.also { deleteQuietly(path) }
            }
        }
        val missing = recorded - present
        if (missing.isNotEmpty()) {
            val ids = library.downloadedIds().first()
            val stale = ids.filter { id -> library.downloadOf(id)?.fileName in missing }
            library.removeDownloads(stale)
        }
    }

    private fun deleteQuietly(path: Path) {
        try {
            fileSystem.delete(path, mustExist = false)
        } catch (_: IOException) {
        }
    }

    companion object {
        private const val DEFAULT_CHUNK_BYTES = 1L shl 20
        private const val CHUNK_TIMEOUT_MS = 60_000L
        private const val PART_SUFFIX = ".part"
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{6,64}")

        /** Nama file dari ID video, misalnya `yt:track:abc` menjadi `abc.m4a`. */
        fun fileNameFor(track: Track): String? =
            track.id.substringAfterLast(':').takeIf { VIDEO_ID.matches(it) }?.let { "$it.m4a" }
    }
}
