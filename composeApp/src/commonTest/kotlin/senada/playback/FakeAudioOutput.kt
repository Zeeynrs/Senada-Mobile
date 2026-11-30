package senada.playback

internal class FakeAudioOutput : SampleAudioOutput {
    val restarts = mutableListOf<Boolean>()
    /** Titik mulai setiap kali audio dimuat ulang. */
    val startPositions = mutableListOf<Long>()
    val seeks = mutableListOf<Long>()
    /** Akhir audio yang diteruskan setiap kali audio dimuat ulang. */
    val endPositions = mutableListOf<Long?>()
    var pauseCount = 0
    override var volume = 1f
    val volumesAtPause = mutableListOf<Float>()
    var emitEventOnPlay = false
    var discontinuityPending = false
    override var playbackRate = 1f
    override var status = SampleAudioStatus.Playing
    override var positionMs = 0L
    override var durationMs: Long? = null
    override var onEvent: (() -> Unit)? = null

    override fun consumeDiscontinuity(): Boolean {
        val had = discontinuityPending
        discontinuityPending = false
        return had
    }

    override fun play(uri: String, restart: Boolean, startAtMs: Long, endAtMs: Long?) {
        restarts += restart
        status = SampleAudioStatus.Playing
        if (restart) {
            startPositions += startAtMs
            endPositions += endAtMs
            positionMs = startAtMs
        }
        if (emitEventOnPlay) emitEvent()
    }

    override var supportsCrossfade = false
    /** Lagu dan lama fade setiap kali crossfade diminta, beserta volume saat itu. */
    val crossfades = mutableListOf<Pair<SampleAudioSelection, Long>>()
    val volumesAtCrossfade = mutableListOf<Float>()

    override fun crossfade(selection: SampleAudioSelection, fadeMs: Long) {
        crossfades += selection to fadeMs
        volumesAtCrossfade += volume
        status = SampleAudioStatus.Playing
        positionMs = 0
    }

    val preloads = mutableListOf<SampleAudioSelection>()

    override fun preload(selection: SampleAudioSelection) {
        preloads += selection
    }

    override fun pause() {
        pauseCount++
        volumesAtPause += volume
        status = SampleAudioStatus.Paused
    }

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
        this.positionMs = positionMs
    }

    override fun release() = Unit

    fun emitEvent() {
        onEvent?.invoke()
    }
}
