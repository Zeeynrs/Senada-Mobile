package senada.offline

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.UiText
import senada.catalog.CatalogException
import senada.resources.Res
import senada.resources.error_offline_download_failed
import senada.resources.error_offline_remove_failed
import okio.Path
import senada.catalog.StreamResolver
import senada.catalog.youtube.resizeGoogleArtwork
import senada.lyrics.LyricsDocument
import senada.model.Track

internal sealed interface OfflineTransfer {
    data object Queued : OfflineTransfer
    data class Downloading(val percent: Int?) : OfflineTransfer
    data class Failed(val uiText: UiText) : OfflineTransfer {
        constructor(message: String) : this(UiText.Raw(message))

        fun message(language: AppLanguage = AppStrings.currentLanguage): String = uiText.resolve(language)

        val message: String get() = message()
    }
}

internal data class OfflineTask(val track: Track, val transfer: OfflineTransfer)

internal data class OfflineState(
    val ready: Boolean = false,
    val songs: List<OfflineSong> = emptyList(),
    val tasks: Map<String, OfflineTask> = emptyMap(),
    val problemText: UiText? = null,
) {
    private val songsById: Map<String, OfflineSong> by lazy { songs.associateBy { it.track.id } }

    val problem: String? get() = problemText?.resolve()

    fun problem(language: AppLanguage): String? = problemText?.resolve(language)

    fun song(id: String): OfflineSong? = songsById[id]
}

/** One process-wide queue, independent of the open screen. Only the active transfer writes files. */
internal class OfflineDownloads(
    private val store: OfflineStore,
    private val resolver: StreamResolver,
    private val http: HttpClient,
    private val readLyrics: suspend (Track) -> LyricsDocument?,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OfflineDownloadGateway {
    private val mutableState = MutableStateFlow(OfflineState())
    val state = mutableState.asStateFlow()
    private val mutableStatus = MutableStateFlow(OfflineStatusSnapshot())
    override val status = mutableStatus.asStateFlow()
    private val pending = ArrayDeque<Track>()
    private var worker: Job? = null
    private var active: Pair<String, Job>? = null
    private val removing = mutableSetOf<String>()
    private val loading = scope.launch {
        val songs = withContext(ioDispatcher) { store.list() }
        mutableState.update { it.copy(ready = true, songs = songs) }
        publishStatus()
    }

    suspend fun song(track: Track): OfflineSong? = withContext(ioDispatcher) { store.find(track) }

    suspend fun lyrics(track: Track): LyricsDocument? = withContext(ioDispatcher) { store.lyrics(track) }

    fun download(track: Track) {
        val snapshot = state.value
        if (!canDownloadOffline(track) || snapshot.song(track.id) != null) return
        val task = snapshot.tasks[track.id]
        if (task != null && task.transfer !is OfflineTransfer.Failed) return
        pending.addLast(track)
        updateTask(track, OfflineTransfer.Queued)
        ensureWorkerRunning()
    }

    /** Mengantrekan seluruh lagu koleksi yang belum terunduh atau aktif dalam satu pembaruan state. */
    override fun downloadAll(tracks: List<Track>): CollectionDownloadQueueOutcome {
        val snapshot = state.value
        val seen = HashSet<String>(tracks.size)
        val toQueue = mutableListOf<Track>()
        var skipped = 0
        var alreadyDownloaded = 0
        var alreadyActive = 0

        for (track in tracks) {
            if (!seen.add(track.id)) continue
            when {
                !canDownloadOffline(track) -> skipped++
                snapshot.song(track.id) != null -> alreadyDownloaded++
                snapshot.tasks[track.id]?.transfer.let { it != null && it !is OfflineTransfer.Failed } -> alreadyActive++
                else -> toQueue += track
            }
        }
        if (toQueue.isNotEmpty()) {
            enqueueBatch(toQueue)
        }
        return CollectionDownloadQueueOutcome(
            queuedCount = toQueue.size,
            skippedCount = skipped,
            alreadyDownloadedCount = alreadyDownloaded,
            alreadyActiveCount = alreadyActive,
        )
    }

    /** Mengantrekan ulang hanya lagu dari daftar ini yang berstatus gagal. */
    override fun retryFailed(tracks: List<Track>): Int {
        val snapshot = state.value
        val seen = HashSet<String>(tracks.size)
        val toRetry = mutableListOf<Track>()
        for (track in tracks) {
            if (!seen.add(track.id)) continue
            if (
                canDownloadOffline(track) &&
                snapshot.song(track.id) == null &&
                snapshot.tasks[track.id]?.transfer is OfflineTransfer.Failed
            ) {
                toRetry += track
            }
        }
        if (toRetry.isNotEmpty()) {
            enqueueBatch(toRetry)
        }
        return toRetry.size
    }

    fun cancel(track: Track) {
        val job = active?.takeIf { it.first == track.id }?.second
        if (job != null) {
            job.cancel()
            updateTask(track, null)
        } else {
            pending.removeAll { it.id == track.id }
            updateTask(track, null)
        }
    }

    /** Membatalkan hanya tugas antrean dan unduhan aktif milik [trackIds]; status gagal dan koleksi lain tetap utuh. */
    override fun cancelAll(trackIds: Collection<String>): Int {
        if (trackIds.isEmpty()) return 0
        val targets = if (trackIds is Set<String>) trackIds else trackIds.toSet()
        pending.removeAll { it.id in targets }
        active?.takeIf { it.first in targets }?.second?.cancel()
        var cancelled = 0
        mutableState.update { snapshot ->
            cancelled = 0
            val kept = LinkedHashMap<String, OfflineTask>(snapshot.tasks.size)
            for ((id, task) in snapshot.tasks) {
                val activeOrQueued = task.transfer is OfflineTransfer.Queued || task.transfer is OfflineTransfer.Downloading
                if (id in targets && activeOrQueued) {
                    cancelled++
                } else {
                    kept[id] = task
                }
            }
            if (cancelled == 0) snapshot else snapshot.copy(tasks = kept)
        }
        if (cancelled > 0) publishStatus()
        return cancelled
    }

    fun remove(track: Track) {
        if (state.value.song(track.id) == null || !removing.add(track.id)) return
        scope.launch {
            try {
                withContext(ioDispatcher) { store.remove(track) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(problemText = UiText.Resource(Res.string.error_offline_remove_failed)) }
            } finally {
                refreshSong(track)
                removing.remove(track.id)
            }
        }
    }

    /** Menghapus berkas offline satu koleksi secara berurutan dalam satu coroutine dan satu pembaruan state. */
    override fun removeAll(tracks: List<Track>): Int {
        val snapshot = state.value
        val seen = HashSet<String>(tracks.size)
        val targets = mutableListOf<Track>()
        for (track in tracks) {
            if (!seen.add(track.id)) continue
            if (snapshot.song(track.id) != null && removing.add(track.id)) {
                targets += track
            }
        }
        if (targets.isEmpty()) return 0
        val targetIds = targets.mapTo(HashSet(targets.size)) { it.id }
        scope.launch {
            var failed = false
            val stillPresent = mutableListOf<OfflineSong>()
            try {
                withContext(ioDispatcher) {
                    for (track in targets) {
                        try {
                            store.remove(track)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                            store.find(track)?.let { stillPresent += it }
                        }
                    }
                }
            } finally {
                mutableState.update { current ->
                    val remaining = current.songs.filterNot { it.track.id in targetIds }
                    val updatedSongs = if (stillPresent.isEmpty()) {
                        remaining
                    } else {
                        (remaining + stillPresent).sortedByDescending { it.downloadedAtMs }
                    }
                    current.copy(
                        songs = updatedSongs,
                        problemText = if (failed) UiText.Resource(Res.string.error_offline_remove_failed) else current.problemText,
                    )
                }
                publishStatus()
                removing.removeAll(targetIds)
            }
        }
        return targets.size
    }

    private fun enqueueBatch(tracks: List<Track>) {
        for (track in tracks) {
            pending.addLast(track)
        }
        mutableState.update { snapshot ->
            val updated = LinkedHashMap<String, OfflineTask>(snapshot.tasks.size + tracks.size)
            updated.putAll(snapshot.tasks)
            for (track in tracks) {
                updated[track.id] = OfflineTask(track, OfflineTransfer.Queued)
            }
            snapshot.copy(tasks = updated)
        }
        publishStatus()
        ensureWorkerRunning()
    }

    private fun ensureWorkerRunning() {
        if (worker?.isActive != true) {
            worker = scope.launch { processQueue() }
        }
    }

    private suspend fun processQueue() = coroutineScope {
        loading.join()
        while (pending.isNotEmpty()) {
            val track = pending.removeFirst()
            if (state.value.song(track.id) != null) {
                if (state.value.tasks[track.id]?.transfer !is OfflineTransfer.Failed && pending.none { it.id == track.id }) {
                    updateTask(track, null)
                }
                continue
            }
            val job = launch { transfer(track) }
            active = track.id to job
            job.join()
            finishTransfer(track)
            active = null
        }
    }

    private suspend fun transfer(track: Track) {
        if (state.value.song(track.id) != null) return
        val transferJob = currentCoroutineContext()[Job]
        try {
            updateTask(track, OfflineTransfer.Downloading(null))
            val audio = resolver.resolve(track)
            withContext(ioDispatcher) {
                store.save(
                    track, audio,
                    writeAudio = { target ->
                        fetchOfflineFile(http, audio.location, target, audio.headers) { percent ->
                            updateDownloadProgress(track, percent, transferJob)
                        }
                    },
                    writeCover = { target ->
                        track.artworkUrl?.takeIf(String::isNotBlank)?.let { url ->
                            optional {
                                try {
                                    fetchOfflineFile(http, resizeGoogleArtwork(url, 700), target, cover = true)
                                } catch (e: Exception) {
                                    runCatching { FileSystem.SYSTEM.delete(target) }
                                    throw e
                                }
                            }
                        }
                    },
                    readLyrics = { optional { readLyrics(track) } },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val text = (e as? CatalogException)?.uiText ?: UiText.Resource(Res.string.error_offline_download_failed)
            updateTask(track, OfflineTransfer.Failed(text))
        }
    }

    private suspend fun finishTransfer(track: Track) {
        val song = song(track)
        mutableState.update { snapshot ->
            val others = snapshot.songs.filterNot { it.track.id == track.id }
            val songs = if (song == null) others else (others + song).sortedByDescending { it.downloadedAtMs }
            val currentTransfer = snapshot.tasks[track.id]?.transfer
            val tasks = if (currentTransfer !is OfflineTransfer.Failed && pending.none { it.id == track.id }) {
                snapshot.tasks - track.id
            } else {
                snapshot.tasks
            }
            snapshot.copy(songs = songs, tasks = tasks)
        }
        publishStatus()
    }

    private suspend fun refreshSong(track: Track) {
        val song = song(track)
        mutableState.update { snapshot ->
            val others = snapshot.songs.filterNot { it.track.id == track.id }
            snapshot.copy(songs = if (song == null) others else (others + song).sortedByDescending { it.downloadedAtMs })
        }
        publishStatus()
    }

    private fun updateDownloadProgress(track: Track, percent: Int?, transferJob: Job?) {
        if (transferJob?.isActive == false) return
        mutableState.update { snapshot ->
            if (transferJob?.isActive == false) return@update snapshot
            val current = snapshot.tasks[track.id]?.transfer
            if (current !is OfflineTransfer.Downloading || current.percent == percent) return@update snapshot
            snapshot.copy(tasks = snapshot.tasks + (track.id to OfflineTask(track, OfflineTransfer.Downloading(percent))))
        }
    }

    private fun updateTask(track: Track, transfer: OfflineTransfer?) {
        var categoryChanged = false
        mutableState.update { snapshot ->
            val prev = snapshot.tasks[track.id]?.transfer
            if (!(prev is OfflineTransfer.Downloading && transfer is OfflineTransfer.Downloading)) {
                categoryChanged = true
            }
            val tasks = if (transfer == null) snapshot.tasks - track.id else snapshot.tasks + (track.id to OfflineTask(track, transfer))
            snapshot.copy(tasks = tasks)
        }
        if (categoryChanged) publishStatus()
    }

    private fun publishStatus() {
        mutableStatus.value = statusSnapshotOf(mutableState.value)
    }

    private fun statusSnapshotOf(snapshot: OfflineState): OfflineStatusSnapshot {
        val downloaded = snapshot.songs.mapTo(HashSet(snapshot.songs.size)) { it.track.id }
        val queued = HashSet<String>()
        val downloading = HashSet<String>()
        val failed = HashSet<String>()
        for ((id, task) in snapshot.tasks) {
            when (task.transfer) {
                OfflineTransfer.Queued -> queued += id
                is OfflineTransfer.Downloading -> downloading += id
                is OfflineTransfer.Failed -> failed += id
            }
        }
        return OfflineStatusSnapshot(
            ready = snapshot.ready,
            downloadedIds = downloaded,
            queuedIds = queued,
            downloadingIds = downloading,
            failedIds = failed,
        )
    }

    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

internal suspend fun fetchOfflineFile(
    http: HttpClient,
    url: String,
    target: Path,
    headers: Map<String, String> = emptyMap(),
    cover: Boolean = false,
    progress: (Int?) -> Unit = {},
) {
    check(Url(url).protocol == URLProtocol.HTTPS)
    val limit = if (cover) 8L * 1024 * 1024 else Long.MAX_VALUE
    http.prepareGet(url) {
        headers.forEach { (key, value) -> header(key, value) }
        timeout { requestTimeoutMillis = if (cover) 15_000 else 900_000 }
    }.execute { response ->
        check(response.status == HttpStatusCode.OK)
        val mime = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()?.lowercase()
        check(if (cover) mime?.startsWith("image/") == true else mime == null || mime == "audio/mp4" || mime == "application/octet-stream")
        val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()?.takeIf { it > 0L }
        check(length == null || length <= limit)
        val channel = response.bodyAsChannel()
        val buffer = ByteArray(64 * 1024)
        var received = 0L
        var lastPercent: Int? = null
        FileSystem.SYSTEM.write(target) {
            while (true) {
                val count = channel.readAvailable(buffer, 0, buffer.size)
                if (count == -1) break
                received += count
                check(received <= limit && (length == null || received <= length))
                write(buffer, 0, count)
                val percent = length?.let { ((received * 100) / it).toInt() }
                if (percent != lastPercent) {
                    progress(percent)
                    lastPercent = percent
                }
            }
        }
        check(received > 0L && (length == null || received == length))
    }
}
