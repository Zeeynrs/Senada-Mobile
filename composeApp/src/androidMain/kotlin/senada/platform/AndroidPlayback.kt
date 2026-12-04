package senada.platform

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import senada.app.createPlaybackController
import senada.playback.MixingAudioOutput
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.QueueStore
import senada.playback.RepeatMode as QueueRepeatMode
import senada.playback.SampleAudioOutput
import senada.playback.SampleAudioStatus

/** Pemutar dan controller hidup selama proses aplikasi, terpisah dari Activity. */
internal object AndroidPlayback {
    class Components(
        val controller: PlaybackController,
        val sessionPlayer: SessionPlayer,
        val position: () -> Long,
    )

    private var components: Components? = null

    fun get(context: Context): Components = components ?: create(context.applicationContext).also { components = it }

    private fun create(context: Context): Components {
        // Dua pemutar: lagu berikutnya dimuat lebih awal agar berganti tanpa jeda atau memudar silang.
        val output = MixingAudioOutput(ExoAudioOutput(context), ExoAudioOutput(context), MainScope())
        val controller = createPlaybackController(output, AndroidQueueStore(context), AndroidLocalAudioFiles(context), context)
        val position = { output.positionMs }
        val sessionPlayer = SessionPlayer(controller, position)
        val focus = AndroidAudioFocus(context, controller)
        controller.addListener {
            sessionPlayer.refresh()
            focus.onPlaybackChanged(it)
        }
        // Kecepatan putar ikut dilaporkan ke notifikasi dan layar kunci.
        MainScope().launch { controller.settings.collect { sessionPlayer.refresh() } }
        return Components(controller, sessionPlayer, position)
    }
}

/**
 * Audio focus diatur di sini, bukan oleh ExoPlayer: dengan dua pemutar, masing-masing akan merebut
 * focus dari yang lain saat crossfade. Kehilangan sementara (panggilan, navigasi) menjeda lalu
 * melanjutkan; kehilangan permanen (aplikasi musik lain) hanya menjeda. Peredaman suara diserahkan
 * ke sistem.
 */
private class AndroidAudioFocus(context: Context, private val controller: PlaybackController) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var held = false
    private var pausedTransiently = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(::onFocusChange, handler)
        .build()

    fun onPlaybackChanged(state: PlaybackState) {
        if (state.audio.isActive) {
            pausedTransiently = false
            if (!held) {
                held = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                // Misalnya saat telepon berlangsung; jeda setelah listener selesai.
                if (!held) handler.post { controller.pause() }
            }
        } else if (held && !pausedTransiently && state.audio.status != SampleAudioStatus.Loading) {
            audioManager.abandonAudioFocusRequest(request)
            held = false
        }
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                held = true
                if (pausedTransiently) {
                    pausedTransiently = false
                    controller.onInterruptionEnded(shouldResume = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedTransiently = controller.state.value.audio.isActive
                controller.pauseForInterruption()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                held = false
                pausedTransiently = false
                audioManager.abandonAudioFocusRequest(request)
                controller.pause()
            }
        }
    }
}

/** Cache audio stream bersama kedua pemutar; hanya satu SimpleCache boleh membuka foldernya. */
@OptIn(UnstableApi::class)
internal object AndroidAudioCache {
    private const val MAX_BYTES = 512L * 1024 * 1024
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache = cache ?: SimpleCache(
        File(context.applicationContext.cacheDir, "audio-cache"),
        LeastRecentlyUsedCacheEvictor(MAX_BYTES),
        StandaloneDatabaseProvider(context.applicationContext),
    ).also { cache = it }

    fun size(context: Context): Long = get(context).cacheSpace

    fun clear(context: Context) {
        val cache = get(context)
        for (key in cache.keys.toList()) {
            // Bagian yang sedang dibaca pemutar tetap ada sampai dilepas.
            runCatching { cache.removeResource(key) }
        }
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
private class ExoAudioOutput(context: Context) : SampleAudioOutput {
    // Stream HTTPS lewat cache; file lokal dibaca langsung tanpa disalin ke cache.
    private val dataSource = DefaultDataSource.Factory(
        context,
        CacheDataSource.Factory()
            .setCache(AndroidAudioCache.get(context))
            .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR),
    )

    private val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ false,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    override var onEvent: (() -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                onEvent?.invoke()
            }
        })
    }

    override val status: SampleAudioStatus
        get() = when {
            player.playerError != null -> SampleAudioStatus.Failed
            player.playbackState == Player.STATE_ENDED -> SampleAudioStatus.Ended
            player.isPlaying -> SampleAudioStatus.Playing
            !player.playWhenReady && player.playbackState == Player.STATE_READY -> SampleAudioStatus.Paused
            else -> SampleAudioStatus.Loading
        }

    override val positionMs get() = player.currentPosition

    override val durationMs get() = player.duration.takeIf { it > 0 }

    override var volume: Float
        get() = player.volume
        set(value) { player.volume = value }

    override fun play(uri: String, restart: Boolean, startAtMs: Long, cacheKey: String?, gain: Float) {
        if (restart) {
            val item = MediaItem.Builder().setUri(uri).setCustomCacheKey(cacheKey).build()
            player.setMediaItem(item, startAtMs)
            player.prepare()
        }
        player.play()
    }

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun release() = player.release()

    override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    override fun setSkipSilence(enabled: Boolean) {
        player.skipSilenceEnabled = enabled
    }

    override val supportsSkipSilence get() = true
}

/**
 * Wajah antrean Senada bagi MediaSession: notifikasi, layar kunci dan tombol Bluetooth.
 * Semua perintah diteruskan ke [PlaybackController]; ExoPlayer tetap menjadi pemutar internal.
 */
@OptIn(UnstableApi::class)
internal class SessionPlayer(
    private val playback: PlaybackController,
    private val positionMs: () -> Long,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    fun refresh() = invalidateState()

    override fun getState(): SimpleBasePlayer.State {
        val state = playback.state.value
        val items = sessionItems(state)
        val builder = SimpleBasePlayer.State.Builder()
            .setAvailableCommands(if (state.canGoNext) SESSION_COMMANDS_WITH_NEXT else SESSION_COMMANDS)
            .setRepeatMode(when (state.queue.repeatMode) {
                QueueRepeatMode.Off -> Player.REPEAT_MODE_OFF
                QueueRepeatMode.All -> Player.REPEAT_MODE_ALL
                QueueRepeatMode.One -> Player.REPEAT_MODE_ONE
            })
            .setShuffleModeEnabled(state.queue.shuffleEnabled)
            .setPlaybackParameters(PlaybackParameters(playback.settings.value.speed))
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
            builder.setPlayerError(
                PlaybackException("Audio gagal diputar", null, PlaybackException.ERROR_CODE_UNSPECIFIED),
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
