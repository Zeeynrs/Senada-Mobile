package senada.playback

internal class FakeAudioOutput : SampleAudioOutput {
    val restarts = mutableListOf<Boolean>()
    /** Titik mulai setiap kali audio dimuat ulang. */
    val startPositions = mutableListOf<Long>()
    val seeks = mutableListOf<Long>()
    var pauseCount = 0
    override var volume = 1f
    val volumesAtPause = mutableListOf<Float>()
    var emitEventOnPlay = false
    override var status = SampleAudioStatus.Playing
    override var positionMs = 0L
    override var durationMs: Long? = null
    override var onEvent: (() -> Unit)? = null

    /** Alamat, kunci cache dan gain setiap kali audio dimuat ulang. */
    val loads = mutableListOf<Triple<String, String?, Float>>()
    var appliedSpeed = 1f
    var silenceSkipped = false

    override fun play(uri: String, restart: Boolean, startAtMs: Long, cacheKey: String?, gain: Float) {
        if (restart) loads += Triple(uri, cacheKey, gain)
        restarts += restart
        status = SampleAudioStatus.Playing
        if (restart) {
            startPositions += startAtMs
            positionMs = startAtMs
        }
        if (emitEventOnPlay) emitEvent()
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

    override fun setSpeed(speed: Float) {
        appliedSpeed = speed
    }

    override fun setSkipSilence(enabled: Boolean) {
        silenceSkipped = enabled
    }

    fun emitEvent() {
        onEvent?.invoke()
    }
}
