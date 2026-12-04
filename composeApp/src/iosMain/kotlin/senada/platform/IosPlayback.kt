@file:OptIn(ExperimentalForeignApi::class)

package senada.platform

import coil3.PlatformContext
import kotlin.math.roundToLong
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionModeDefault
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import platform.AVFoundation.AVAudioTimePitchAlgorithmSpectral
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerTimeControlStatusPaused
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.setAudioTimePitchAlgorithm
import platform.AVFoundation.setDefaultRate
import platform.AVFoundation.setRate
import platform.AVFoundation.setVolume
import platform.AVFoundation.timeControlStatus
import platform.AVFoundation.volume
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataTaskWithURL
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusCommandFailed
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIImage
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import senada.app.createPlaybackController
import senada.playback.MixingAudioOutput
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.QueueStore
import senada.playback.SampleAudioOutput
import senada.playback.SampleAudioStatus

/** Pemutar dan controller hidup selama proses aplikasi, terpisah dari layar Compose. */
internal object IosPlayback {
    val controller: PlaybackController by lazy(::create)

    // Dua pemutar: lagu berikutnya dimuat lebih awal agar berganti tanpa jeda atau memudar silang.
    private val output by lazy { MixingAudioOutput(AvAudioOutput(), AvAudioOutput(), MainScope()) }

    fun position(): Long = output.positionMs

    // Nilai dari AVAudioSessionInterruptionType dan AVAudioSessionInterruptionOptions.
    private const val INTERRUPTION_BEGAN = 1uL
    private const val INTERRUPTION_SHOULD_RESUME = 1uL

    private val observers = mutableListOf<Any>()

    /** Sampul lagu terakhir yang sudah diunduh; layar kunci hanya memakai sampul lagu yang sedang dipilih. */
    private var artwork: Pair<String, MPMediaItemArtwork>? = null
    private var artworkLoading: String? = null
    private var refreshNowPlaying: () -> Unit = {}

    /** Dibaca lewat fungsi karena [controller] masih dibuat saat listener pertama dipanggil. */
    private var playbackSpeed: () -> Float = { 1f }

    private fun create(): PlaybackController {
        // Kategori playback membuat audio tetap berjalan saat layar terkunci (bersama UIBackgroundModes audio).
        AVAudioSession.sharedInstance().setCategory(
            category = AVAudioSessionCategoryPlayback,
            mode = AVAudioSessionModeDefault,
            options = 0u,
            error = null,
        )
        val controller = createPlaybackController(output, IosQueueStore(), IosLocalAudioFiles(), PlatformContext.INSTANCE)
        for (name in listOf(UIApplicationDidEnterBackgroundNotification, UIApplicationWillTerminateNotification)) {
            observers += NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) {
                controller.saveQueueNow()
            }
        }
        observeInterruptions(controller)
        registerRemoteCommands(controller)
        playbackSpeed = { controller.settings.value.speed }
        controller.addListener(::updateNowPlaying)
        // Sampul tiba belakangan; posisi diambil langsung dari pemutar karena status bisa sudah lama.
        refreshNowPlaying = {
            val state = controller.state.value
            val position = if (state.audio.selection?.isPending == false && state.audio.isActive) {
                output.positionMs
            } else {
                state.audio.positionMs
            }
            updateNowPlaying(state.copy(audio = state.audio.copy(positionMs = position)))
        }
        // Kecepatan putar ikut dilaporkan ke layar kunci.
        MainScope().launch { controller.settings.drop(1).collect { refreshNowPlaying() } }
        return controller
    }

    private fun observeInterruptions(controller: PlaybackController) {
        observers += NSNotificationCenter.defaultCenter.addObserverForName(
            name = AVAudioSessionInterruptionNotification,
            `object` = AVAudioSession.sharedInstance(),
            queue = NSOperationQueue.mainQueue,
        ) { notification ->
            val info = notification?.userInfo
            val type = (info?.get(AVAudioSessionInterruptionTypeKey) as? NSNumber)?.unsignedLongValue
            if (type == INTERRUPTION_BEGAN) {
                controller.onInterruptionBegan()
            } else if (type != null) {
                val options = (info?.get(AVAudioSessionInterruptionOptionKey) as? NSNumber)?.unsignedLongValue ?: 0uL
                controller.onInterruptionEnded(shouldResume = options and INTERRUPTION_SHOULD_RESUME != 0uL)
            }
        }
    }

    private fun registerRemoteCommands(controller: PlaybackController) {
        val commands = MPRemoteCommandCenter.sharedCommandCenter()
        commands.playCommand.addTargetWithHandler { _ ->
            controller.resume()
            MPRemoteCommandHandlerStatusSuccess
        }
        commands.pauseCommand.addTargetWithHandler { _ ->
            controller.pause()
            MPRemoteCommandHandlerStatusSuccess
        }
        commands.togglePlayPauseCommand.addTargetWithHandler { _ ->
            if (controller.state.value.audio.isActive) controller.pause() else controller.resume()
            MPRemoteCommandHandlerStatusSuccess
        }
        commands.nextTrackCommand.addTargetWithHandler { _ ->
            controller.next()
            MPRemoteCommandHandlerStatusSuccess
        }
        commands.previousTrackCommand.addTargetWithHandler { _ ->
            controller.previous()
            MPRemoteCommandHandlerStatusSuccess
        }
        commands.changePlaybackPositionCommand.addTargetWithHandler { event ->
            val position = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime
            if (position == null) {
                MPRemoteCommandHandlerStatusCommandFailed
            } else {
                controller.seekTo((position * 1_000).roundToLong())
                MPRemoteCommandHandlerStatusSuccess
            }
        }
    }

    /** Dipanggil saat lagu, status, durasi atau posisi hasil seek berubah, bukan setiap tick. */
    private fun updateNowPlaying(state: PlaybackState) {
        val center = MPNowPlayingInfoCenter.defaultCenter()
        val selection = state.audio.selection
        MPRemoteCommandCenter.sharedCommandCenter().nextTrackCommand.enabled = state.canGoNext
        if (selection == null) {
            center.nowPlayingInfo = null
            return
        }

        val track = state.currentEntry?.track
        val info = linkedMapOf<String, Any>(
            MPMediaItemPropertyTitle to (track?.title ?: selection.title),
            MPNowPlayingInfoPropertyElapsedPlaybackTime to NSNumber(double = state.audio.positionMs / 1_000.0),
            MPNowPlayingInfoPropertyPlaybackRate to NSNumber(
                double = if (state.audio.status == SampleAudioStatus.Playing) playbackSpeed().toDouble() else 0.0,
            ),
        )
        track?.artists?.joinToString()?.takeIf { it.isNotEmpty() }?.let { info[MPMediaItemPropertyArtist] = it }
        state.audio.durationMs?.let { info[MPMediaItemPropertyPlaybackDuration] = NSNumber(double = it / 1_000.0) }
        artworkFor(track?.artworkUrl)?.let { info[MPMediaItemPropertyArtwork] = it }
        // Kirim NSDictionary asli; Map Kotlin dibungkus kelas Kotlin yang bisa ditolak saat dikirim ke sistem.
        val dictionary = NSMutableDictionary()
        info.forEach { (key, value) -> dictionary.setObject(value, forKey = key as NSString) }
        @Suppress("UNCHECKED_CAST")
        center.nowPlayingInfo = dictionary as Map<Any?, *>
    }

    /** Sampul yang sudah siap, atau null sambil mengunduhnya lalu memperbarui layar kunci. */
    private fun artworkFor(url: String?): MPMediaItemArtwork? {
        if (url == null) return null
        artwork?.let { (loadedUrl, loaded) -> if (loadedUrl == url) return loaded }
        if (artworkLoading == url) return null
        val nsUrl = NSURL.URLWithString(url) ?: return null

        artworkLoading = url
        NSURLSession.sharedSession.dataTaskWithURL(nsUrl) { data, _, _ ->
            val image = data?.let { UIImage.imageWithData(it) }
            dispatch_async(dispatch_get_main_queue()) {
                // Lagu bisa sudah berganti dan sampul lain sedang diunduh.
                if (artworkLoading != url) return@dispatch_async
                artworkLoading = null
                if (image != null) {
                    artwork = url to MPMediaItemArtwork(boundsSize = image.size) { _ -> image }
                    refreshNowPlaying()
                }
            }
        }.resume()
        return null
    }
}

private class IosQueueStore : QueueStore {
    private fun filePath(): String? = NSFileManager.defaultManager.URLForDirectory(
        NSApplicationSupportDirectory,
        NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )?.path?.let { "$it/playback-queue.json" }

    override fun load(): String? = filePath()?.let { path ->
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
    }

    override fun save(text: String) {
        val path = checkNotNull(filePath())
        check((text as NSString).writeToFile(path, true, NSUTF8StringEncoding, null))
    }
}

private class AvAudioOutput : SampleAudioOutput {
    private val player = AVPlayer()
    private var pendingSeek: PendingSeek? = null
    private var reachedEnd = false
    private var speed = 1f
    private val observers = mutableListOf<Any>()

    override var onEvent: (() -> Unit)? = null

    init {
        val center = NSNotificationCenter.defaultCenter
        for (name in listOf(AVPlayerItemDidPlayToEndTimeNotification, AVPlayerItemFailedToPlayToEndTimeNotification)) {
            observers += center.addObserverForName(name, null, NSOperationQueue.mainQueue) { notification ->
                if (notification?.`object` == player.currentItem()) {
                    if (name == AVPlayerItemDidPlayToEndTimeNotification && pendingSeek == null) reachedEnd = true
                    onEvent?.invoke()
                }
            }
        }
        // AVPlayer juga memanggil blok ini saat audio mulai atau berhenti, misalnya saat headset dilepas.
        observers += player.addPeriodicTimeObserverForInterval(CMTimeMake(5, 1), dispatch_get_main_queue()) { _ ->
            onEvent?.invoke()
        }
    }

    override val status: SampleAudioStatus
        get() {
            val item = player.currentItem() ?: return SampleAudioStatus.Failed
            if (item.status == AVPlayerItemStatusFailed) return SampleAudioStatus.Failed
            if (reachedEnd) return SampleAudioStatus.Ended
            return when (player.timeControlStatus()) {
                AVPlayerTimeControlStatusPlaying -> SampleAudioStatus.Playing
                AVPlayerTimeControlStatusPaused -> {
                    val duration = durationMs
                    when {
                        pendingSeek != null -> SampleAudioStatus.Loading
                        duration != null && positionMs >= duration - 20 -> SampleAudioStatus.Ended
                        else -> SampleAudioStatus.Paused
                    }
                }
                else -> SampleAudioStatus.Loading
            }
        }

    override val positionMs: Long
        get() = pendingSeek?.positionMs ?: run {
            val seconds = CMTimeGetSeconds(player.currentTime())
            if (seconds.isFinite()) (seconds * 1_000).roundToLong() else 0
        }

    override val durationMs: Long?
        get() = player.currentItem()?.let { CMTimeGetSeconds(it.duration()) }
            ?.takeIf { it.isFinite() && it > 0 }
            ?.let { (it * 1_000).roundToLong() }

    override var volume: Float
        get() = player.volume()
        set(value) { player.setVolume(value) }

    override fun play(uri: String, restart: Boolean, startAtMs: Long, cacheKey: String?, gain: Float) {
        if (restart) {
            pendingSeek = null
            reachedEnd = false
            player.pause()
            val url = NSURL.URLWithString(uri)
            val item = url?.let { AVPlayerItem.playerItemWithURL(it) }
            // Algoritme spektral menjaga nada musik tetap jernih saat kecepatan diubah.
            item?.setAudioTimePitchAlgorithm(AVAudioTimePitchAlgorithmSpectral)
            player.replaceCurrentItemWithPlayerItem(item)
            // AVPlayer menahan permintaan seek sampai item baru siap diputar.
            if (startAtMs > 0 && player.currentItem() != null) seekTo(startAtMs)
        }
        if (player.currentItem() != null) {
            player.play()
            if (speed != 1f) player.setRate(speed)
        }
    }

    /** `play()` memakai `defaultRate`, sehingga kecepatan bertahan setelah jeda. */
    override fun setSpeed(speed: Float) {
        this.speed = speed
        player.setDefaultRate(speed)
        if (player.timeControlStatus() != AVPlayerTimeControlStatusPaused) player.setRate(speed)
    }

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) {
        reachedEnd = false
        val request = PendingSeek(positionMs)
        pendingSeek = request
        val zeroTolerance = CMTimeMake(0, 1_000)
        player.seekToTime(CMTimeMake(positionMs, 1_000), zeroTolerance, zeroTolerance) { _ ->
            dispatch_async(dispatch_get_main_queue()) {
                if (pendingSeek === request) pendingSeek = null
                onEvent?.invoke()
            }
        }
    }

    override fun release() {
        pendingSeek = null
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
    }

    private class PendingSeek(val positionMs: Long)
}
