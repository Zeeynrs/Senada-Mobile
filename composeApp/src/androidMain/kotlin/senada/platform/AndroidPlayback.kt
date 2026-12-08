package senada.platform

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import senada.app.createPlayback
import senada.audio.AudioEffects
import senada.audio.AudioEffectsController
import senada.audio.SenadaEffectsAudioProcessor
import senada.audio.audioEffectsStore
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.QueueStore
import senada.playback.RepeatMode as QueueRepeatMode
import senada.playback.SampleAudioOutput
import senada.playback.SampleAudioSelection
import senada.playback.SampleAudioStatus
import senada.app.AppStrings
import senada.platform.widget.HomeWidgets
import senada.resources.Res
import senada.resources.playback_audio_failed

/** Pemutar dan controller hidup selama proses aplikasi, terpisah dari Activity. */
internal object AndroidPlayback {
    class Components(
        val controller: PlaybackController,
        val sessionPlayer: SessionPlayer,
        val position: () -> Long,
        val audioEffects: AudioEffectsController,
    )

    private var components: Components? = null

    fun get(context: Context): Components = components ?: create(context.applicationContext).also { components = it }

    private fun create(context: Context): Components {
        val audioEffects = AudioEffectsController(audioEffectsStore(context))
        AudioCache.warmUp(context)
        val output = ExoAudioOutput(context, audioEffects.effects.value)
        val controller = createPlayback(
            output, AndroidQueueStore(context), AndroidLocalAudioFiles(context), context, audioEffects,
        ).controller
        val position = { output.positionMs }
        val sessionPlayer = SessionPlayer(controller, position) { output.playbackParameters }
        controller.addListener { sessionPlayer.refresh() }
        MainScope().launch {
            audioEffects.effects.collect { effects ->
                if (output.updateEffects(effects)) sessionPlayer.refresh()
            }
        }
        MainScope().launch {
            senada.app.AppStrings.languageFlow.collect {
                sessionPlayer.refresh()
            }
        }
        HomeWidgets.start(context, controller)
        return Components(controller, sessionPlayer, position, audioEffects)
    }
}

private class AndroidQueueStore(context: Context) : QueueStore {
    private val file = AtomicFile(File(context.filesDir, "playback-queue.json"))

    override fun load(): String = file.readFully().decodeToString(throwOnInvalidSequence = true)

    override fun save(text: String) {
        val stream = file.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }
}

@OptIn(UnstableApi::class)
private class ExoAudioOutput(private val context: Context, initialEffects: AudioEffects) : SampleAudioOutput {
    private val cachedSources by lazy { ProgressiveMediaSource.Factory(AudioCache.dataSourceFactory(context)) }

    /**
     * Dua pemutar bergantian: yang aktif dilaporkan ke controller, yang lain hanya memudarkan
     * akhir lagu sebelumnya saat crossfade. Masing-masing punya prosesor efeknya sendiri.
     */
    private val decks = listOf(Deck(handleAudioFocus = true), Deck(handleAudioFocus = false))
    private var activeIndex = 0
    private val active get() = decks[activeIndex]
    private val player get() = active.player

    /** Volume yang diminta controller (normalisasi dan timer tidur), sebelum kurva fade. */
    private var requestedVolume = 1f
    private var fade: Fade? = null
    private val fadeScope = MainScope()

    override var onEvent: (() -> Unit)? = null
    private var discontinuityPending = false

    init {
        updateEffects(initialEffects)
    }

    val playbackParameters: PlaybackParameters get() = player.playbackParameters
    override val playbackRate: Float get() = player.playbackParameters.speed

    override fun consumeDiscontinuity(): Boolean {
        val had = discontinuityPending
        discontinuityPending = false
        return had
    }

    fun updateEffects(effects: AudioEffects): Boolean {
        decks.forEach {
            it.effects.update(effects)
            it.player.skipSilenceEnabled = effects.skipSilence
        }
        val parameters = PlaybackParameters(effects.speed, if (effects.pitchLock) 1f else effects.speed)
        if (parameters == playbackParameters) return false
        decks.forEach { it.player.playbackParameters = parameters }
        return true
    }

    override val status: SampleAudioStatus
        get() = when {
            player.playerError != null -> SampleAudioStatus.Failed
            player.playbackState == Player.STATE_ENDED -> SampleAudioStatus.Ended
            player.isPlaying -> SampleAudioStatus.Playing
            !player.playWhenReady && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) ->
                SampleAudioStatus.Paused
            else -> SampleAudioStatus.Loading
        }

    override val positionMs get() = player.currentPosition

    override val durationMs get() = player.duration.takeIf { it > 0 }

    override var volume: Float
        get() = requestedVolume
        set(value) {
            requestedVolume = value
            // Selama crossfade, langkah fade berikutnya memakai volume baru ini.
            if (fade == null) player.volume = value
        }

    override val supportsCrossfade get() = true

    // ExoPlayer membaca durasi MP4 YouTube dengan tepat, jadi endAtMs tidak diperlukan di sini.
    override fun play(uri: String, restart: Boolean, startAtMs: Long, endAtMs: Long?) {
        if (restart) {
            finishFade()
            player.setMediaItem(MediaItem.fromUri(uri), startAtMs)
            player.prepare()
        }
        player.play()
    }

    override fun play(selection: SampleAudioSelection, startAtMs: Long) {
        finishFade()
        load(player, selection, startAtMs)
    }

    /** Lagu baru dimuat di pemutar cadangan, lalu kedua pemutar bertukar peran dan volumenya bersilang. */
    override fun crossfade(selection: SampleAudioSelection, fadeMs: Long) {
        finishFade()
        val outgoing = active
        activeIndex = 1 - activeIndex
        val incoming = active
        // Hanya satu pemutar yang memegang fokus audio; permintaan dari pemutar baru tidak menjeda yang lama.
        outgoing.setHandlesAudioFocus(false)
        incoming.setHandlesAudioFocus(true)
        incoming.player.volume = 0f
        load(incoming.player, selection, startAtMs = 0)
        discontinuityPending = true
        val step = Fade(outgoing, outgoing.player.volume, fadeMs)
        fade = step
        step.job = fadeScope.launch { runFade(step, incoming) }
    }

    private suspend fun runFade(step: Fade, incoming: Deck) {
        // Kurva dimulai saat lagu baru benar-benar berbunyi, agar tidak ada jeda senyap saat memuat.
        var waitedMs = 0L
        while (!incoming.player.isPlaying && waitedMs < MAX_LOAD_WAIT_MS) {
            delay(FADE_STEP_MS)
            waitedMs += FADE_STEP_MS
        }
        val startedAt = SystemClock.elapsedRealtime()
        while (true) {
            val progress = ((SystemClock.elapsedRealtime() - startedAt).toFloat() / step.durationMs).coerceIn(0f, 1f)
            // Kurva daya setara: kerasnya gabungan dua lagu tetap, tanpa lubang di tengah transisi.
            step.outgoing.player.volume = step.outgoingVolume * cos(progress * HALF_PI)
            incoming.player.volume = requestedVolume * sin(progress * HALF_PI)
            if (progress >= 1f) break
            delay(FADE_STEP_MS)
        }
        finishFade()
    }

    /** Menghentikan lagu yang memudar segera dan mengembalikan volume penuh ke pemutar aktif. */
    private fun finishFade() {
        val current = fade ?: return
        fade = null
        current.job?.cancel()
        current.outgoing.player.stop()
        current.outgoing.player.clearMediaItems()
        player.volume = requestedVolume
    }

    /** Stream dengan kunci cache dibaca lewat [AudioCache]; file lokal dan unduhan tetap langsung. */
    private fun load(target: ExoPlayer, selection: SampleAudioSelection, startAtMs: Long) {
        val key = selection.cacheKey
        if (key == null) {
            target.setMediaItem(MediaItem.fromUri(selection.uri), startAtMs)
        } else {
            val item = MediaItem.Builder().setUri(selection.uri).setCustomCacheKey(key).build()
            target.setMediaSource(cachedSources.createMediaSource(item), startAtMs)
        }
        target.prepare()
        target.play()
    }

    override fun preload(selection: SampleAudioSelection) = AudioCache.preload(context, selection)

    override fun pause() {
        finishFade()
        player.pause()
    }

    override fun seekTo(positionMs: Long) {
        finishFade()
        player.seekTo(positionMs)
    }

    override fun release() {
        finishFade()
        fadeScope.cancel()
        decks.forEach { it.player.release() }
    }

    private inner class Deck(handleAudioFocus: Boolean) {
        val effects = SenadaEffectsAudioProcessor()
        private val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                // The float output path in Media3 1.7.1 skips the custom processor chain.
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(effects))
                .build()
        }
        val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(MUSIC_ATTRIBUTES, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        init {
            player.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    // Pemutar yang sedang memudar tidak lagi mewakili lagu terpilih.
                    if (this@Deck !== active) return
                    if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                        discontinuityPending = true
                    }
                    onEvent?.invoke()
                }
            })
        }

        fun setHandlesAudioFocus(handle: Boolean) = player.setAudioAttributes(MUSIC_ATTRIBUTES, handle)
    }

    private class Fade(val outgoing: Deck, val outgoingVolume: Float, val durationMs: Long) {
        var job: Job? = null
    }

    private companion object {
        val MUSIC_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        const val FADE_STEP_MS = 40L
        const val MAX_LOAD_WAIT_MS = 4_000L
        const val HALF_PI = (PI / 2).toFloat()
    }
}

/**
 * Wajah antrean Senada bagi MediaSession: notifikasi, layar kunci dan tombol Bluetooth.
 * Semua perintah diteruskan ke [PlaybackController]; ExoPlayer tetap menjadi pemutar internal.
 */
@OptIn(UnstableApi::class)
internal class SessionPlayer(
    private val playback: PlaybackController,
    private val positionMs: () -> Long,
    private val playbackParameters: () -> PlaybackParameters,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    fun refresh() = invalidateState()

    override fun getState(): SimpleBasePlayer.State {
        val state = playback.state.value
        val items = sessionItems(state)
        val builder = SimpleBasePlayer.State.Builder()
            .setAvailableCommands(if (state.canGoNext) SESSION_COMMANDS_WITH_NEXT else SESSION_COMMANDS)
            .setPlaybackParameters(playbackParameters())
            .setRepeatMode(when (state.queue.repeatMode) {
                QueueRepeatMode.Off -> Player.REPEAT_MODE_OFF
                QueueRepeatMode.All -> Player.REPEAT_MODE_ALL
                QueueRepeatMode.One -> Player.REPEAT_MODE_ONE
            })
            .setShuffleModeEnabled(state.queue.shuffleEnabled)
            .setPlaylist(items.map { it.toMediaItemData() })
        if (items.isNotEmpty()) {
            builder.setCurrentMediaItemIndex(currentIndex(state, items))
            when {
                // Media3 perlu membandingkan nilai tetap sebelum dan sesudah seek saat dijeda.
                state.audio.status == SampleAudioStatus.Paused || state.audio.selection?.isPending == true ->
                    builder.setContentPositionMs(state.audio.positionMs)
                state.audio.selection == null -> builder.setContentPositionMs(0)
                else -> builder.setContentPositionMs(SimpleBasePlayer.PositionSupplier { positionMs() })
            }
        }

        val (playbackState, playWhenReady) = when (state.audio.status) {
            SampleAudioStatus.Idle -> Player.STATE_IDLE to false
            SampleAudioStatus.Loading -> Player.STATE_BUFFERING to true
            SampleAudioStatus.Playing -> Player.STATE_READY to true
            SampleAudioStatus.Paused -> Player.STATE_READY to false
            SampleAudioStatus.Ended -> Player.STATE_ENDED to false
            SampleAudioStatus.Failed -> Player.STATE_IDLE to false
        }
        builder.setPlaybackState(if (items.isEmpty()) Player.STATE_IDLE else playbackState)
            .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        if (state.audio.status == SampleAudioStatus.Failed) {
            val errorText = state.problemText?.resolve()
                ?: AppStrings.get(Res.string.playback_audio_failed)
            builder.setPlayerError(
                PlaybackException(errorText, null, PlaybackException.ERROR_CODE_UNSPECIFIED),
            )
        }
        return builder.build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) playback.resume() else playback.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        playback.setRepeatMode(when (repeatMode) {
            Player.REPEAT_MODE_ALL -> QueueRepeatMode.All
            Player.REPEAT_MODE_ONE -> QueueRepeatMode.One
            else -> QueueRepeatMode.Off
        })
        return Futures.immediateVoidFuture()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        playback.setShuffleEnabled(shuffleModeEnabled)
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> playback.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> playback.previous()
            else -> seekToItem(mediaItemIndex, positionMs)
        }
        return Futures.immediateVoidFuture()
    }

    private fun seekToItem(mediaItemIndex: Int, positionMs: Long) {
        val state = playback.state.value
        val items = sessionItems(state)
        val target = items.getOrNull(mediaItemIndex)
        when {
            target == null -> Unit
            state.audio.selection == null || mediaItemIndex != currentIndex(state, items) ->
                target.entryId?.let(playback::playEntry)
            positionMs != C.TIME_UNSET -> playback.seekTo(positionMs)
        }
    }

    private fun SessionItem.toMediaItemData(): SimpleBasePlayer.MediaItemData {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artists.joinToString().ifEmpty { null })
            // MediaSession mengunduh gambarnya sendiri untuk notifikasi dan layar kunci.
            .setArtworkUri(artworkUrl?.let(Uri::parse))
            .build()
        return SimpleBasePlayer.MediaItemData.Builder(uid)
            .setMediaItem(MediaItem.Builder().setMediaId(uid).setMediaMetadata(metadata).build())
            .setDurationUs(durationMs?.let { it * 1_000 } ?: C.TIME_UNSET)
            .setIsSeekable(durationMs != null)
            .build()
    }
}

private class SessionItem(
    val uid: String,
    val entryId: Long?,
    val title: String,
    val artists: List<String>,
    val durationMs: Long?,
    val artworkUrl: String? = null,
)

private val SESSION_COMMANDS: Player.Commands = Player.Commands.Builder().addAll(
    Player.COMMAND_PLAY_PAUSE,
    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
    Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
    Player.COMMAND_SEEK_TO_MEDIA_ITEM,
    Player.COMMAND_SEEK_TO_PREVIOUS,
    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
    Player.COMMAND_SET_REPEAT_MODE,
    Player.COMMAND_SET_SHUFFLE_MODE,
    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
    Player.COMMAND_GET_TIMELINE,
    Player.COMMAND_GET_METADATA,
).build()

private val SESSION_COMMANDS_WITH_NEXT = SESSION_COMMANDS.buildUpon()
    .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
    .build()

/** Antrean menjadi playlist sesi; sampel uji di luar antrean tampil sebagai satu item. */
private fun sessionItems(state: PlaybackState): List<SessionItem> {
    val selection = state.audio.selection
    if (selection != null && selection.queueEntryId == null) {
        return listOf(SessionItem("sample:${selection.source}", null, selection.title, emptyList(), state.audio.durationMs))
    }
    return state.queue.playOrder.map { entry ->
        val isCurrent = entry.id == selection?.queueEntryId
        SessionItem(
            uid = "entry:${entry.id}",
            entryId = entry.id,
            title = entry.track.title,
            artists = entry.track.artists,
            durationMs = if (isCurrent) state.audio.durationMs ?: entry.track.durationMs else entry.track.durationMs,
            artworkUrl = entry.track.artworkUrl,
        )
    }
}

private fun currentIndex(state: PlaybackState, items: List<SessionItem>): Int {
    val entryId = state.audio.selection?.queueEntryId ?: return 0
    return items.indexOfFirst { it.entryId == entryId }.coerceAtLeast(0)
}
