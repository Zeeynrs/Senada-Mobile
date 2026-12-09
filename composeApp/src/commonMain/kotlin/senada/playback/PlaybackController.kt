package senada.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import senada.app.UiText
import senada.catalog.CatalogException
import senada.local.LocalAudioException
import senada.epochMillis
import senada.monotonicMillis
import senada.model.Track
import senada.resources.Res
import senada.resources.error_playback_prepare_failed
import senada.resources.player_outro_trimmed
import senada.resources.player_skipped_unavailable

internal data class PlaybackState(
    val queue: Queue = Queue(),
    val audio: SampleAudioState = SampleAudioState(),
    /** Penjelasan untuk pengguna saat audio entri terpilih tidak dapat disiapkan. */
    val problem: String? = null,
    val problemText: UiText? = null,
    /** Kabar singkat yang bukan kegagalan, misalnya lagu yang dilewati otomatis. */
    val noticeText: UiText? = null,
    val trimmedOutroTrack: Track? = null,
) {
    val currentEntry: QueueItem?
        get() = audio.selection?.queueEntryId?.let { id -> queue.entries.firstOrNull { it.id == id } }

    val canGoNext: Boolean
        get() = queue.adjacentTo(audio.selection?.queueEntryId, 1) != null
}

/**
 * Pemilik antrean dan pemutaran untuk seluruh proses aplikasi. UI, notifikasi Android dan
 * kontrol layar kunci iOS memanggil objek yang sama, sehingga audio tidak bergantung pada layar.
 *
 * Alamat audio entri antrean dicari lewat [selectionFor], yang boleh menunggu jaringan. Pilihan terbaru
 * selalu menang, dan alamat entri berikutnya disiapkan lebih awal agar lanjut otomatis tetap berjalan
 * saat aplikasi di latar belakang.
 *
 * Alamat stream berlaku terbatas dan terikat ke jaringan. Setelah jeda lama alamat baru diminta, dan
 * kegagalan stream yang sedang diputar dicoba ulang sekali; keduanya melanjutkan dari posisi terakhir.
 *
 * Bila [skipUnavailable] mengizinkan, lagu yang tidak tersedia dilewati paling banyak [MAX_AUTO_SKIPS] kali
 * berturut-turut. Masalah jaringan tidak memajukan antrean; pengguna mencoba lagi lagu yang sama lewat [retry].
 */
/** Batas lompatan otomatis berturut-turut atas lagu yang tidak tersedia. */
internal const val MAX_AUTO_SKIPS = 3

internal class PlaybackController(
    private val output: SampleAudioOutput,
    private val scope: CoroutineScope,
    private val tickMs: Long = 100,
    private val now: () -> Long = ::epochMillis,
    private val monotonicNow: () -> Long = ::monotonicMillis,
    private val isDownloaded: (Track) -> Boolean = { false },
    private val offlineSelectionFor: suspend (QueueItem) -> SampleAudioSelection? = { null },
    /** Lama crossfade antarlagu yang dipilih pengguna; 0 berarti lagu berganti tanpa memudar. */
    private val crossfadeMs: suspend () -> Long = { 0L },
    private val trimOutros: suspend (Track) -> Boolean = { false },
    private val vocalEndFor: suspend (Track) -> Long? = { null },
    /** Lewati otomatis lagu yang dihapus atau dibatasi, alih-alih berhenti di sana. */
    private val skipUnavailable: suspend () -> Boolean = { false },
    private val selectionFor: suspend (QueueItem) -> SampleAudioSelection,
) {
    private val player = SampleAudioPlayer(output, monotonicNow)
    private var queue = Queue()
    private val mutableState = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = mutableState.asStateFlow()
    private val sleepTimer = SleepTimer(scope, now, output, ::pauseForSleep)
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimer.state

    private val listeners = mutableListOf<(PlaybackState) -> Unit>()
    private var lastAnnounced: PlaybackState? = null
    private var announceNextPublish = false
    private var uiVisible = false
    private var ticker: Job? = null
    private var persistence: QueuePersistence? = null
    private var resumeAfterInterruption = false
    private var resumeAfterTrackEnd = false

    private var preparing: Job? = null
    private var crossfade: Job? = null
    private var crossfadeKey: CrossfadeKey? = null
    private var prefetched: Prefetch? = null
    private val vocalEnds = mutableMapOf<Long, Deferred<Long?>>()
    private var problemText: UiText? = null

    /** Entri stream yang boleh dicoba ulang sekali bila pemutar gagal, misalnya karena jaringan berganti. */
    private var retryEntryId: Long? = null

    private var noticeText: UiText? = null
    private var trimmedOutroTrack: Track? = null

    /** Lagu tidak tersedia yang dilewati berturut-turut tanpa pemutaran sehat di antaranya. */
    private var autoSkips = 0

    init {
        // Event bisa datang di tengah panggilan ke pemutar native; tangani setelah panggilan selesai.
        output.onEvent = { scope.launch { sync() } }
    }

    /** Listener menerima perubahan lagu, status, durasi dan hasil seek, bukan setiap tick posisi. */
    fun addListener(listener: (PlaybackState) -> Unit) {
        listeners += listener
        listener(mutableState.value)
    }

    /** Memulihkan antrean saat controller dibuat, tanpa menyiapkan pemutar native. */
    fun restore(snapshot: QueueSnapshot) {
        queue = snapshot.queue
        snapshot.selectedEntryId?.let(::entry)?.let { player.restorePaused(it, snapshot.positionMs) }
        publish()
    }

    fun persistQueue(store: QueueStore) {
        store.loadSnapshot()?.let(::restore)
        val writer = QueuePersistence(store, scope, ::queueSnapshot)
        persistence = writer
        addListener(writer::onPlaybackChanged)
    }

    fun saveQueueNow() {
        persistence?.saveNow()
    }

    private fun queueSnapshot(): QueueSnapshot {
        val state = mutableState.value
        val entryId = state.currentEntry?.id
        val position = when {
            entryId == null -> 0L
            // Saat memulihkan antrean atau menunggu alamat, pemutar belum memuat entri ini.
            state.audio.selection?.isPending == true -> state.audio.positionMs
            else -> output.positionMs.coerceIn(0L, state.audio.durationMs ?: Long.MAX_VALUE)
        }
        return QueueSnapshot(state.queue, entryId, position)
    }

    fun add(track: Track) = addAll(listOf(track))

    fun addAll(tracks: List<Track>, playlistKey: String? = null) {
        if (tracks.isEmpty()) return
        queue = queue.appendAll(tracks, player.state.selection?.queueEntryId, playlistKey)
        prefetchNext()
        publish()
    }

    fun setRepeatMode(mode: RepeatMode) {
        if (queue.repeatMode == mode) return
        queue = queue.withRepeatMode(mode)
        prefetchNext()
        publish()
    }

    fun setShuffleEnabled(enabled: Boolean) {
        if (queue.shuffleEnabled == enabled) return
        queue = queue.withShuffle(enabled, player.state.selection?.queueEntryId)
        prefetchNext()
        publish()
    }

    fun remove(entryId: Long) {
        if (player.state.selection?.queueEntryId == entryId) {
            preparing?.cancel()
            problemText = null
            retryEntryId = null
            resumeAfterTrackEnd = false
        }
        if (prefetched?.entryId == entryId) dropPrefetch()
        queue = queue.remove(entryId)
        player.onQueueEntryRemoved(entryId)
        prefetchNext()
        publish()
    }

    /** Memindahkan entri ber-ID [entryId] ke [toIndex] tanpa mengganggu pemutaran yang sedang berjalan. */
    fun move(entryId: Long, toIndex: Int) {
        val moved = queue.move(entryId, toIndex)
        if (moved === queue) return
        queue = moved
        prefetchNext()
        publish()
    }

    /** Memutar alamat yang sudah diketahui, misalnya tombol uji audio. */
    fun play(selection: SampleAudioSelection) {
        sleepTimer.expireIfDue()
        clearSkipState()
        val restart = resumeAfterTrackEnd
        resumeAfterTrackEnd = false
        preparing?.cancel()
        problemText = null
        retryEntryId = null
        player.play(selection, forceRestart = restart)
        prefetchNext()
        publish()
    }

    /** Entri yang sedang dipilih dilanjutkan dari posisinya; entri lain, atau yang sudah selesai, diputar dari awal. */
    fun playEntry(entryId: Long) {
        clearSkipState()
        val audio = player.state
        if (audio.selection?.queueEntryId == entryId && audio.status != SampleAudioStatus.Ended && !resumeAfterTrackEnd) {
            resume()
        } else {
            entry(entryId)?.let { start(it) }
        }
    }

    /** Melanjutkan lagu terpilih, atau memulai entri pertama bila belum ada yang dipilih. */
    fun resume() {
        sleepTimer.expireIfDue()
        clearSkipState()
        val audio = player.state
        val selection = audio.selection
        val entry = selection?.queueEntryId?.let(::entry)
        when {
            selection == null -> queue.playOrder.firstOrNull()?.let { start(it) }
            preparing?.isActive == true -> Unit
            // Setelah timer akhir lagu, lanjutkan antrean saat pengguna menekan Putar lagi.
            resumeAfterTrackEnd && entry != null -> {
                val order = queue.playOrder
                start(order.getOrNull(order.indexOf(entry) + 1) ?: entry)
            }
            // Alamat belum ada, gagal, atau kedaluwarsa setelah jeda lama: minta alamat baru, lanjut dari posisi terakhir.
            entry != null && (selection.isPending || audio.status == SampleAudioStatus.Failed || selection.isExpired(now())) ->
                start(entry, resumeAtMs = if (audio.status == SampleAudioStatus.Ended) 0 else audio.positionMs)
            entry != null && audio.status == SampleAudioStatus.Paused && when (selection.source) {
                SampleAudioSource.Offline -> !isDownloaded(entry.track)
                SampleAudioSource.YouTubeMusic -> isDownloaded(entry.track)
                else -> false
            } -> start(entry, resumeAtMs = audio.positionMs)
            else -> {
                play(selection)
                // Alamat masih berlaku tapi jaringan bisa sudah berganti selama jeda.
                if (entry != null && selection.source == SampleAudioSource.YouTubeMusic) retryEntryId = entry.id
            }
        }
    }

    fun pause() {
        resumeAfterInterruption = false
        retryEntryId = null
        preparing?.cancel()
        player.pause()
        publish()
    }

    fun startSleepTimer(minutes: Int) = sleepTimer.start(minutes)

    fun stopAfterCurrentTrack() {
        val audio = player.state
        if (audio.canStopAfterTrack) {
            sleepTimer.stopAfterTrack()
        }
    }

    fun cancelSleepTimer() = sleepTimer.cancel()

    fun dismissNotice() {
        clearNotice()
        publish()
    }

    private fun pauseForSleep() {
        player.refresh()
        if (player.state.status == SampleAudioStatus.Ended) {
            player.pauseAtEnd()
            resumeAfterTrackEnd = true
        }
        pause()
    }

    /** Posisi pemutaran terkini (ms) menurut jam monotonik yang tertambat pada posisi native. */
    fun currentPositionMs(): Long = mutableState.value.audio.positionAt(monotonicNow())

    internal fun monotonicTimeMs(): Long = monotonicNow()

    fun seekTo(positionMs: Long) {
        if (player.state.canSeek) resumeAfterTrackEnd = false
        player.seekTo(positionMs)
        ticker?.cancel()
        ticker = null
        announceNextPublish = true
        publish()
    }

    fun next() {
        clearSkipState()
        queue.adjacentTo(player.state.selection?.queueEntryId, 1)?.let { start(it) }
    }

    /** Mencoba lagi entri yang gagal disiapkan atau diputar, dari posisi terakhirnya. */
    fun retry() {
        clearSkipState()
        val audio = player.state
        val entry = audio.selection?.queueEntryId?.let(::entry) ?: return
        if (audio.status == SampleAudioStatus.Failed) start(entry, resumeAtMs = audio.positionMs)
    }

    /** Seperti pemutar musik umumnya: setelah 3 detik, kembali ke awal lagu yang sama. */
    fun previous() {
        clearSkipState()
        player.refresh()
        val audio = player.state
        val previousEntry = queue.adjacentTo(audio.selection?.queueEntryId, -1)
        when {
            audio.positionMs > RESTART_THRESHOLD_MS || previousEntry == null -> restartCurrent()
            else -> start(previousEntry)
        }
    }

    fun setUiVisible(visible: Boolean) {
        uiVisible = visible
        sync()
    }

    /** iOS: sistem sudah menjeda pemutar karena panggilan masuk atau aplikasi lain. */
    fun onInterruptionBegan() {
        resumeAfterInterruption = resumeAfterInterruption || player.state.isActive
        sync()
    }

    /** Lanjut hanya bila sistem mengizinkan dan audio sedang diputar sebelum interupsi. */
    fun onInterruptionEnded(shouldResume: Boolean) {
        sleepTimer.expireIfDue()
        val resumeNow = shouldResume && resumeAfterInterruption
        resumeAfterInterruption = false
        if (resumeNow) resume() else sync()
    }

    private fun entry(entryId: Long) = queue.entries.firstOrNull { it.id == entryId }

    /** Memutar [entry] dari [resumeAtMs]; percobaan ulang ([isRetry]) tidak dicoba ulang lagi. */
    private fun start(
        entry: QueueItem,
        resumeAtMs: Long = 0,
        isRetry: Boolean = false,
        replay: SampleAudioSelection? = null,
        keepNotice: Boolean = false,
    ) {
        sleepTimer.expireIfDue()
        resumeAfterTrackEnd = false
        preparing?.cancel()
        cancelCrossfade()
        problemText = null
        if (!keepNotice) clearNotice()
        retryEntryId = null
        val early = prefetched?.takeIf { it.entryId == entry.id }?.selection
        if (early != null) prefetched = null else dropPrefetch()

        // Tanpa jeda bila alamat sudah ada, sehingga lanjut otomatis tidak menunggu dispatcher.
        preparing = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            player.prepare(SampleAudioSelection.pending(entry.track.title, entry.id), resumeAtMs)
            publish()

            val selection = try {
                val offline = offlineSelectionFor(entry)
                if (offline != null) {
                    early?.cancel()
                    offline
                } else {
                    // Riwayat mengenali tiap putaran dari objek pilihan baru, meski alamatnya sama.
                    val available = replay?.copy() ?: early?.await()
                    available?.takeUnless { it.source == SampleAudioSource.Offline || it.isExpired(now()) }
                        ?: selectionFor(entry)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                player.failPreparing()
                val text = (e as? CatalogException)?.uiText
                    ?: (e as? LocalAudioException)?.uiText
                    ?: UiText.Resource(Res.string.error_playback_prepare_failed)
                problemText = text
                if (isUnavailable(e) && skipUnavailable() && skipPast(entry)) return@launch
                publish()
                return@launch
            }
            if (player.state.selection?.queueEntryId != entry.id) return@launch
            player.play(selection, startAtMs = resumeAtMs)
            if (!isRetry && selection.source == SampleAudioSource.YouTubeMusic) retryEntryId = entry.id
            prefetchNext()
            publish()
        }
    }

    private fun clearSkipState() {
        autoSkips = 0
        clearNotice()
    }

    private fun clearNotice() {
        noticeText = null
        trimmedOutroTrack = null
    }

    /** Lagu dihapus atau dibatasi, atau file impornya hilang: mencoba ulang tidak akan menolong. */
    private fun isUnavailable(e: Exception) =
        (e as? CatalogException)?.kind == CatalogException.Kind.Unavailable || e is LocalAudioException

    /** Melompat ke entri berikutnya bila masih ada dan anggaran lompatan belum habis. */
    private fun skipPast(entry: QueueItem): Boolean {
        // Pengguna bisa sudah memilih lagu lain selama pengaturan dibaca.
        if (player.state.selection?.queueEntryId != entry.id || autoSkips >= MAX_AUTO_SKIPS) return false
        val next = queue.adjacentTo(entry.id, 1)?.takeIf { it.id != entry.id } ?: return false
        autoSkips++
        trimmedOutroTrack = null
        noticeText = UiText.Resource(Res.string.player_skipped_unavailable, entry.track.title)
        start(next, keepNotice = true)
        return true
    }

    /** Menyiapkan alamat entri setelah lagu yang dipilih, sekali per entri. */
    private fun prefetchNext() {
        val currentId = player.state.selection?.queueEntryId
        val next = queue.afterEnd(currentId)
        retainVocalEnds(currentId, next?.id)
        if (next != null && next.id != currentId) requestVocalEnd(next)
        if (next == null || next.id == currentId || isDownloaded(next.track)) {
            dropPrefetch()
            return
        }
        if (prefetched?.entryId == next.id) return
        dropPrefetch()
        prefetched = Prefetch(
            next.id,
            scope.async {
                // Kegagalan di sini tidak ditampilkan; alamat dicari ulang saat entri diputar.
                try {
                    selectionFor(next).also { if (it.cacheKey != null && it.allowPreload) output.preload(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            },
        )
    }

    private fun dropPrefetch() {
        prefetched?.selection?.cancel()
        prefetched = null
    }

    /** Lirik dan alamat audio diminta terpisah, termasuk untuk lagu unduhan. */
    private fun requestVocalEnd(entry: QueueItem) {
        if (!output.supportsCrossfade || entry.id in vocalEnds) return
        val request = scope.async(start = CoroutineStart.LAZY) {
            try {
                if (crossfadeMs() > 0 && trimOutros(entry.track)) {
                    vocalEndFor(entry.track)
                } else {
                    ensureActive()
                    // Entri berikutnya dapat mulai diputar setelah pengguna mengaktifkan fitur.
                    vocalEnds.remove(entry.id)
                    null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
        vocalEnds[entry.id] = request
        request.invokeOnCompletion { error ->
            if (error == null) {
                scope.launch {
                    if (vocalEnds[entry.id] === request) scheduleCrossfade(player.state)
                }
            }
        }
        request.start()
    }

    private fun retainVocalEnds(currentId: Long?, nextId: Long?) {
        val requests = vocalEnds.iterator()
        while (requests.hasNext()) {
            val (id, request) = requests.next()
            if (id != currentId && id != nextId) {
                requests.remove()
                request.cancel()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun completedVocalEnd(entryId: Long): Long? =
        vocalEnds[entryId]?.takeIf { it.isCompleted && !it.isCancelled }?.getCompleted()

    private fun restartCurrent() {
        val audio = player.state
        if (audio.canSeek) {
            seekTo(0)
        } else {
            audio.selection?.queueEntryId?.let(::entry)?.let { start(it) } ?: audio.selection?.let(this::play)
        }
    }

    private fun sync() {
        if (sleepTimer.expireIfDue()) return
        val nativeDiscontinuity = output.consumeDiscontinuity()
        if (nativeDiscontinuity) announceNextPublish = true
        player.refresh(discontinuity = nativeDiscontinuity)
        val audio = player.state
        val entryId = audio.selection?.queueEntryId
        if (preparing?.isActive != true) {
            if (audio.status == SampleAudioStatus.Ended) {
                autoSkips = 0
                if (sleepTimer.consumeTrackEnd()) {
                    pauseForSleep()
                    return
                }
                val nextEntry = queue.afterEnd(entryId)
                if (nextEntry != null) {
                    start(nextEntry, replay = audio.selection.takeIf { queue.repeatMode == RepeatMode.One })
                    return
                }
            }
            val retry = retryEntryId?.takeIf { it == entryId }?.let(::entry)
            if (audio.status == SampleAudioStatus.Failed && retry != null) {
                start(retry, resumeAtMs = audio.positionMs, isRetry = true)
                return
            }
        }
        publish()
    }

    private fun publish() {
        val audio = player.state
        val previous = mutableState.value.audio
        val currentId = audio.selection?.queueEntryId
        val changedEntry = currentId != previous.selection?.queueEntryId
        if (changedEntry) retainVocalEnds(currentId, queue.afterEnd(currentId)?.id)
        if (audio.status == SampleAudioStatus.Playing && (changedEntry || previous.status != audio.status)) {
            currentId?.let(::entry)?.let(::requestVocalEnd)
        }
        if (audio.status == SampleAudioStatus.Playing && audio.positionMs >= HEALTHY_PLAY_MS) autoSkips = 0
        val activeProblem = problemText?.takeIf { audio.status == SampleAudioStatus.Failed }
        val current = PlaybackState(
            queue = queue,
            audio = audio,
            problem = activeProblem?.resolve(),
            problemText = activeProblem,
            noticeText = noticeText,
            trimmedOutroTrack = trimmedOutroTrack,
        )
        mutableState.value = current

        val announced = current.copy(
            audio = current.audio.copy(positionMs = 0, sampledAtMs = null, discontinuityVersion = 0L),
        )
        if (announceNextPublish || announced != lastAnnounced) {
            announceNextPublish = false
            lastAnnounced = announced
            listeners.forEach { it(current) }
        }
        updateTicker(current.audio)
        scheduleCrossfade(current.audio)
    }

    /**
     * Menjadwalkan crossfade ke entri berikutnya [crossfadeMs] sebelum lagu selesai. Jadwal dibuat ulang
     * saat lagu, status, durasi, kecepatan, posisi (seek), atau waktu akhir vokal berubah.
     */
    private fun scheduleCrossfade(audio: SampleAudioState) {
        val selection = audio.selection
        val entryId = selection?.queueEntryId
        val duration = audio.durationMs
        val key = if (
            output.supportsCrossfade && audio.status == SampleAudioStatus.Playing &&
            entryId != null && duration != null && !selection.isPending
        ) {
            val vocalEnd = completedVocalEnd(entryId)
            CrossfadeKey(
                entryId, audio.discontinuityVersion, duration, audio.playbackSpeed,
                vocalEnd, vocalEnd?.let { output.reportedDurationMs },
            )
        } else null
        if (key == crossfadeKey) return
        cancelCrossfade()
        crossfadeKey = key ?: return
        crossfade = scope.launch {
            val requested = crossfadeMs()
            if (requested <= 0) return@launch
            // Lagu pendek memakai fade yang lebih singkat agar tidak habis dalam transisi.
            val fadeMs = minOf(requested, key.durationMs / MIN_TRACK_TO_FADE_RATIO)
            if (fadeMs < MIN_FADE_MS) return@launch
            val normalAt = key.durationMs - fadeMs
            val track = entry(key.entryId)?.track
            val cutAt = key.vocalEndMs?.let { vocalEnd ->
                key.reportedDurationMs?.let { outroCutAtMs(vocalEnd, track?.durationMs, it) }
            }
            if (track != null && cutAt != null && cutAt < normalAt && output.positionMs < cutAt) {
                waitForFadeAt(cutAt, key.speed)
                if (crossfadeMs() > 0 && trimOutros(track) && crossfadeInto(key.entryId, fadeMs, track)) return@launch
            }
            waitForFadeAt(normalAt, key.speed)
            crossfadeInto(key.entryId, fadeMs, trimmed = null)
        }
    }

    private suspend fun waitForFadeAt(positionMs: Long, speed: Float) {
        val rate = speed.takeIf { it.isFinite() && it > 0f } ?: 1f
        while (true) {
            val remaining = positionMs - output.positionMs
            if (remaining <= 0L) return
            delay((remaining / rate).toLong().coerceAtLeast(1L))
        }
    }

    private fun canCrossfade() = queue.repeatMode != RepeatMode.One &&
        sleepTimer.state.value != SleepTimerState.EndOfTrack && preparing?.isActive != true

    private suspend fun crossfadeInto(currentId: Long, fadeMs: Long, trimmed: Track?): Boolean {
        if (!canCrossfade()) return false
        val next = queue.afterEnd(currentId)?.takeIf { it.id != currentId } ?: return false
        val prefetch = prefetched?.takeIf { it.entryId == next.id }
        val selection = offlineSelectionFor(next)
            ?: prefetch?.selection?.await()?.takeUnless { it.source == SampleAudioSource.Offline || it.isExpired(now()) }
            ?: return false
        // Selama alamat ditunggu, pengguna bisa saja menjeda atau berpindah lagu.
        val audio = player.state
        if (audio.selection?.queueEntryId != currentId || audio.status != SampleAudioStatus.Playing) return false
        if (!canCrossfade() || queue.afterEnd(currentId)?.id != next.id) return false
        if (prefetched === prefetch) prefetched = null
        crossfadeKey = null
        crossfade = null
        resumeAfterTrackEnd = false
        problemText = null
        clearNotice()
        retryEntryId = if (selection.source == SampleAudioSource.YouTubeMusic) next.id else null
        val actuallyTrimmed = trimmed?.takeIf { output.positionMs < (audio.durationMs ?: 0L) - fadeMs }
        player.crossfadeTo(selection, fadeMs)
        if (actuallyTrimmed != null && player.state.status != SampleAudioStatus.Failed) {
            noticeText = UiText.Resource(Res.string.player_outro_trimmed, actuallyTrimmed.title)
            trimmedOutroTrack = actuallyTrimmed
        }
        prefetchNext()
        publish()
        return true
    }

    private fun cancelCrossfade() {
        crossfade?.cancel()
        crossfade = null
        crossfadeKey = null
    }

    /** Posisi hanya dibaca berkala saat layar terlihat atau audio sedang dimuat. */
    private fun updateTicker(audio: SampleAudioState) {
        val needed = audio.isActive && (uiVisible || audio.status == SampleAudioStatus.Loading)
        if (!needed) {
            ticker?.cancel()
            ticker = null
        } else if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    delay(tickMs)
                    sync()
                }
            }
        }
    }

    private class Prefetch(val entryId: Long, val selection: Deferred<SampleAudioSelection?>)

    private data class CrossfadeKey(
        val entryId: Long,
        val discontinuity: Long,
        val durationMs: Long,
        val speed: Float,
        val vocalEndMs: Long?,
        val reportedDurationMs: Long?,
    )

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
        /** Fade paling lama sepertiga panjang lagu. */
        const val MIN_TRACK_TO_FADE_RATIO = 3L
        const val MIN_FADE_MS = 500L

        /** Pemutaran selama ini dianggap sehat dan memulihkan anggaran lompatan otomatis. */
        const val HEALTHY_PLAY_MS = 30_000L
    }
}
