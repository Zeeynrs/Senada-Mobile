package senada.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import senada.catalog.CatalogException
import senada.local.LocalAudioException
import senada.epochMillis
import senada.model.Track

internal data class PlaybackState(
    val queue: Queue = Queue(),
    val audio: SampleAudioState = SampleAudioState(),
    /** Penjelasan untuk pengguna saat audio entri terpilih tidak dapat disiapkan. */
    val problem: String? = null,
    /** Kabar singkat yang bukan kegagalan, misalnya lagu yang dilewati otomatis. */
    val notice: String? = null,
    /** Lagu serupa sedang dicari untuk melanjutkan antrean yang hampir habis. */
    val extendingQueue: Boolean = false,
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
 * Lagu yang tidak tersedia dilewati otomatis paling banyak [MAX_AUTO_SKIPS] kali berturut-turut; masalah
 * jaringan tidak memajukan antrean, sehingga pengguna bisa mencoba lagi lagu yang sama. Saat lagu terakhir
 * diputar, [radioFor] boleh menambahkan lagu serupa. Bila [output] adalah [HandoffOutput], lagu berikutnya
 * dimuat lebih awal agar pergantian tanpa jeda, atau memudar silang sesuai pengaturan.
 */
internal class PlaybackController(
    private val output: SampleAudioOutput,
    private val scope: CoroutineScope,
    private val tickMs: Long = 250,
    private val now: () -> Long = ::epochMillis,
    initialSettings: PlaybackSettings = PlaybackSettings(),
    private val radioFor: (suspend (Track) -> List<Track>)? = null,
    private val selectionFor: suspend (QueueItem) -> SampleAudioSelection,
) {
    private val mutableSettings = MutableStateFlow(initialSettings)
    val settings: StateFlow<PlaybackSettings> = mutableSettings.asStateFlow()

    /** Dipanggil setelah pengaturan berubah, misalnya untuk menyimpannya. */
    var onSettingsChanged: ((PlaybackSettings) -> Unit)? = null

    private val player = SampleAudioPlayer(output, ::gainOf)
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
    private var prefetched: Prefetch? = null
    private var problem: String? = null

    /** Entri stream yang boleh dicoba ulang sekali bila pemutar gagal, misalnya karena jaringan berganti. */
    private var retryEntryId: Long? = null

    private var notice: String? = null

    /** Jumlah lagu tidak tersedia yang dilewati berturut-turut tanpa pemutaran sehat di antaranya. */
    private var autoSkips = 0

    private var radio: Job? = null

    /** Lagu terakhir yang dipakai sebagai benih radio, supaya radio yang kosong tidak diminta berulang. */
    private var radioSeedId: String? = null

    private var transitionWatch: Job? = null
    private var watchedSelection: SampleAudioSelection? = null
    private var preloadedEntryId: Long? = null

    init {
        // Event bisa datang di tengah panggilan ke pemutar native; tangani setelah panggilan selesai.
        output.onEvent = { scope.launch { sync() } }
        output.setSpeed(initialSettings.speed)
        output.setSkipSilence(initialSettings.skipSilence)
    }

    fun updateSettings(change: (PlaybackSettings) -> PlaybackSettings) {
        val previous = mutableSettings.value
        val next = change(previous)
        if (next == previous) return
        mutableSettings.value = next
        if (next.speed != previous.speed) output.setSpeed(next.speed)
        if (next.skipSilence != previous.skipSilence) output.setSkipSilence(next.skipSilence)
        if (next.normalizeVolume != previous.normalizeVolume) {
            player.state.selection?.let { (output as? HandoffOutput)?.setGain(gainOf(it)) }
        }
        if (next.autoplay && !previous.autoplay) radioSeedId = null
        onSettingsChanged?.invoke(next)
        restartTransitionWatch()
        publish()
    }

    /** Hanya pemutar Android yang bisa melewati bagian senyap. */
    val supportsSkipSilence get() = output.supportsSkipSilence

    private fun gainOf(selection: SampleAudioSelection) =
        if (mutableSettings.value.normalizeVolume) selection.gain else 1f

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

    fun add(track: Track) {
        queue = queue.append(track, player.state.selection?.queueEntryId)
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
            problem = null
            retryEntryId = null
            resumeAfterTrackEnd = false
        }
        if (prefetched?.entryId == entryId) dropPrefetch()
        queue = queue.remove(entryId)
        player.onQueueEntryRemoved(entryId)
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
        problem = null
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

    private fun pauseForSleep() {
        player.refresh()
        if (player.state.status == SampleAudioStatus.Ended) {
            player.pauseAtEnd()
            resumeAfterTrackEnd = true
        }
        pause()
    }

    fun seekTo(positionMs: Long) {
        if (player.state.canSeek) resumeAfterTrackEnd = false
        player.seekTo(positionMs)
        restartTransitionWatch()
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

    /**
     * Radio dari [track]: lagu itu ditambahkan ke antrean dan diputar segera, lalu lagu serupa dari radio
     * YouTube Music menyusul di belakangnya. Gagal mencari radio tidak menghentikan lagu.
     */
    fun startRadio(track: Track) {
        val radioSource = radioFor ?: return
        clearSkipState()
        // Radio diputar berurutan; mode acak akan menyebar lagu serupa di antara antrean lama.
        queue = queue.withShuffle(false, player.state.selection?.queueEntryId)
            .append(track, player.state.selection?.queueEntryId)
        val seedEntry = queue.entries.last()
        radioSeedId = track.id
        extendWith(seedEntry.id) { radioSource(track) }
        start(seedEntry)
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

    /** Android: aplikasi lain meminta audio sementara; jeda sendiri dan ingat untuk melanjutkan. */
    fun pauseForInterruption() {
        val wasActive = player.state.isActive
        pause()
        resumeAfterInterruption = wasActive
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
        problem = null
        if (!keepNotice) notice = null
        retryEntryId = null
        val early = prefetched?.takeIf { it.entryId == entry.id }?.selection
        if (early != null) prefetched = null else dropPrefetch()

        // Tanpa jeda bila alamat sudah ada, sehingga lanjut otomatis tidak menunggu dispatcher.
        preparing = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            player.prepare(SampleAudioSelection.pending(entry.track.title, entry.id), resumeAtMs)
            publish()

            val selection = try {
                // Riwayat mengenali tiap putaran dari objek pilihan baru, meski alamatnya sama.
                val available = replay?.copy() ?: early?.await()
                available?.takeUnless { it.isExpired(now()) } ?: selectionFor(entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                player.failPreparing()
                problem = (e as? CatalogException)?.userMessage
                    ?: (e as? LocalAudioException)?.userMessage
                    ?: "Audio gagal disiapkan. Coba lagi."
                if (isUnavailable(e) && skipUnavailable(entry)) return@launch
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
        notice = null
    }

    /** Lagu dihapus atau dibatasi: kegagalan ini tidak akan pulih dengan mencoba ulang. */
    private fun isUnavailable(e: Exception) =
        (e as? CatalogException)?.kind == CatalogException.Kind.Unavailable || e is LocalAudioException

    /** Melompat ke entri berikutnya bila diizinkan dan anggaran lompatan belum habis. */
    private fun skipUnavailable(entry: QueueItem): Boolean {
        if (!mutableSettings.value.skipUnavailable || autoSkips >= MAX_AUTO_SKIPS) return false
        val next = queue.adjacentTo(entry.id, 1)?.takeIf { it.id != entry.id } ?: return false
        autoSkips++
        notice = "“${entry.track.title}” dilewati karena tidak tersedia."
        // Pesan kegagalan milik entri yang dilewati, bukan entri berikutnya.
        start(next, keepNotice = true)
        return true
    }

    /** Saat entri terakhir dipilih, tambahkan lagu serupa sekali per lagu benih. */
    private fun maybeExtendQueue() {
        val radioSource = radioFor ?: return
        if (!mutableSettings.value.autoplay || radio?.isActive == true) return
        if (queue.repeatMode != RepeatMode.Off) return
        val currentId = player.state.selection?.queueEntryId ?: return
        if (queue.adjacentTo(currentId, 1) != null) return
        val seed = entry(currentId)?.track ?: return
        if (seed.id == radioSeedId) return
        radioSeedId = seed.id
        extendWith(currentId) { radioSource(seed) }
    }

    private fun extendWith(anchorEntryId: Long, tracks: suspend () -> List<Track>) {
        radio?.cancel()
        radio = scope.launch {
            publish()
            val found = try {
                tracks()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            radio = null
            val known = queue.entries.mapTo(mutableSetOf()) { it.track.id }
            val fresh = found.filter { known.add(it.id) }.take(RADIO_BATCH)
            if (fresh.isEmpty() || entry(anchorEntryId) == null) {
                publish()
                return@launch
            }
            val wasAtEnd = player.state.status == SampleAudioStatus.Ended && preparing?.isActive != true
            fresh.forEach { queue = queue.append(it, player.state.selection?.queueEntryId) }
            // Antrean sudah habis sebelum radio tiba: lanjutkan ke lagu radio pertama.
            if (wasAtEnd && !resumeAfterTrackEnd) {
                queue.afterEnd(player.state.selection?.queueEntryId)?.let {
                    start(it)
                    return@launch
                }
            }
            prefetchNext()
            publish()
        }
    }

    /** Menyiapkan alamat entri setelah lagu yang dipilih, sekali per entri. */
    private fun prefetchNext() {
        val currentId = player.state.selection?.queueEntryId
        val next = queue.afterEnd(currentId)
        if (next == null || next.id == currentId) {
            dropPrefetch()
            return
        }
        if (prefetched?.entryId == next.id) return
        dropPrefetch()
        val request = Prefetch(next.id)
        prefetched = request
        request.selection = scope.async {
            // Kegagalan di sini tidak ditampilkan; alamat dicari ulang saat entri diputar.
            try {
                selectionFor(next).also { request.ready = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun dropPrefetch() {
        prefetched?.selection?.cancel()
        prefetched = null
        preloadedEntryId = null
    }

    private fun restartTransitionWatch() {
        transitionWatch?.cancel()
        transitionWatch = null
        watchedSelection = null
    }

    /**
     * Selama lagu diputar, pantau sisa waktunya: menjelang akhir lagu berikutnya dimuat diam-diam, dan bila
     * crossfade aktif, lagu berikutnya dimulai sambil lagu ini memudar. Berjalan juga saat layar mati.
     */
    private fun updateTransitionWatch(audio: SampleAudioState) {
        val handoff = output as? HandoffOutput
        val wanted = handoff != null && audio.status == SampleAudioStatus.Playing &&
            audio.durationMs != null && preparing?.isActive != true
        if (!wanted) {
            restartTransitionWatch()
            return
        }
        if (transitionWatch?.isActive == true && watchedSelection == audio.selection) return
        transitionWatch?.cancel()
        watchedSelection = audio.selection
        transitionWatch = scope.launch { watchTransition(handoff!!) }
    }

    private suspend fun watchTransition(handoff: HandoffOutput) {
        while (true) {
            val duration = output.durationMs ?: return
            val speed = mutableSettings.value.speed.coerceAtLeast(0.25f)
            val remaining = ((duration - output.positionMs) / speed).toLong()
            val next = transitionTarget()
            val fade = mutableSettings.value.crossfadeMs.takeIf { next != null && duration > it * 2 } ?: 0L
            val ready = next?.let { prefetched?.takeIf { p -> p.entryId == it.id }?.ready }
                ?.takeUnless { it.isExpired(now()) }

            if (next != null && ready != null && remaining <= PRELOAD_LEAD_MS + fade && preloadedEntryId != next.id) {
                handoff.preload(ready.uri, ready.cacheKey, gainOf(ready))
                preloadedEntryId = next.id
            }
            if (next != null && ready != null && fade > 0 && remaining <= fade) {
                crossfadeTo(handoff, next, ready, fade)
                return
            }
            val done = next == null || (ready != null && preloadedEntryId == next.id && fade == 0L)
            if (done && remaining <= PRELOAD_LEAD_MS) return
            val untilAction = when {
                remaining > PRELOAD_LEAD_MS + fade -> remaining - PRELOAD_LEAD_MS - fade
                fade > 0 && remaining > fade -> remaining - fade
                else -> WATCH_STEP_MS
            }
            delay(untilAction.coerceIn(WATCH_STEP_MS / 4, WATCH_STEP_MS * 5))
        }
    }

    /** Entri yang akan menyusul lagu ini, bila pergantiannya boleh disiapkan lebih awal. */
    private fun transitionTarget(): QueueItem? {
        val currentId = player.state.selection?.queueEntryId ?: return null
        if (sleepTimer.state.value == SleepTimerState.EndOfTrack) return null
        return queue.afterEnd(currentId)?.takeIf { it.id != currentId }
    }

    private fun crossfadeTo(handoff: HandoffOutput, entry: QueueItem, selection: SampleAudioSelection, fadeMs: Long) {
        if (sleepTimer.expireIfDue()) return
        resumeAfterTrackEnd = false
        preparing?.cancel()
        problem = null
        notice = null
        prefetched = null
        preloadedEntryId = null
        handoff.handoff(selection.uri, selection.cacheKey, gainOf(selection), fadeMs)
        // Objek pilihan baru, supaya riwayat mencatat putaran ini.
        player.adopt(selection.copy())
        retryEntryId = entry.id.takeIf { selection.source == SampleAudioSource.YouTubeMusic }
        prefetchNext()
        publish()
    }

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
        player.refresh()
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
        if (audio.status == SampleAudioStatus.Playing && audio.positionMs >= HEALTHY_PLAY_MS) autoSkips = 0
        val current = PlaybackState(
            queue,
            audio,
            problem?.takeIf { audio.status == SampleAudioStatus.Failed },
            notice,
            extendingQueue = radio?.isActive == true,
        )
        mutableState.value = current

        val announced = current.copy(audio = current.audio.copy(positionMs = 0))
        if (announceNextPublish || announced != lastAnnounced) {
            announceNextPublish = false
            lastAnnounced = announced
            listeners.forEach { it(current) }
        }
        updateTicker(current.audio)
        updateTransitionWatch(current.audio)
        maybeExtendQueue()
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

    private class Prefetch(val entryId: Long) {
        var selection: Deferred<SampleAudioSelection?>? = null

        /** Alamat yang sudah didapat, untuk dimuat lebih awal tanpa menunggu. */
        var ready: SampleAudioSelection? = null
    }

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L

        /** Pemutaran selama ini dianggap sehat dan memulihkan anggaran lompatan otomatis. */
        const val HEALTHY_PLAY_MS = 30_000L

        /** Lagu berikutnya dimuat diam-diam sejak sisa waktu lagu ini sebanyak ini. */
        const val PRELOAD_LEAD_MS = 20_000L
        const val WATCH_STEP_MS = 1_000L
        const val RADIO_BATCH = 25
    }
}
