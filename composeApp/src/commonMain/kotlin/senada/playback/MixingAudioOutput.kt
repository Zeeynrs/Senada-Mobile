package senada.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dua pemutar native yang tampil sebagai satu pemutar. Satu jalur berbunyi ([active]), jalur lain
 * menunggu lagu berikutnya. Volume akhir tiap jalur = [volume] × gain lagu × kurva pudar, sehingga
 * timer tidur, normalisasi dan crossfade tidak saling menimpa.
 *
 * Event dan status hanya diteruskan dari jalur yang berbunyi; jalur yang sedang memudar keluar
 * atau dimuat diam-diam tidak memengaruhi controller.
 */
internal class MixingAudioOutput(
    first: SampleAudioOutput,
    second: SampleAudioOutput,
    private val scope: CoroutineScope,
    private val stepMs: Long = 50,
) : HandoffOutput {
    private var active = first
    private var standby = second
    private var activeGain = 1f
    private var standbyGain = 1f

    /** Alamat yang sudah dimuat di [standby] dan menunggu diputar. */
    private var preloaded: String? = null

    /** Jalur lama yang sedang memudar keluar selama crossfade. */
    private var outgoing: SampleAudioOutput? = null
    private var outgoingGain = 1f
    private var fadeProgress = 1f
    private var fading: Job? = null

    override var onEvent: (() -> Unit)? = null

    init {
        first.onEvent = { if (active === first) onEvent?.invoke() }
        second.onEvent = { if (active === second) onEvent?.invoke() }
        first.volume = 1f
        second.volume = 0f
    }

    override val status get() = active.status
    override val positionMs get() = active.positionMs
    override val durationMs get() = active.durationMs
    override val supportsSkipSilence get() = active.supportsSkipSilence

    override var volume: Float = 1f
        set(value) {
            field = value
            applyVolumes()
        }

    val isFading get() = outgoing != null

    override fun play(uri: String, restart: Boolean, startAtMs: Long, cacheKey: String?, gain: Float) {
        finishFade()
        if (!restart) {
            active.play(uri, restart = false)
            return
        }
        if (preloaded == uri && startAtMs == 0L) {
            // Lagu berikutnya sudah dimuat: tukar jalur tanpa memuat ulang, sehingga tidak ada jeda.
            val previous = active
            swap()
            preloaded = null
            activeGain = gain
            applyVolumes()
            previous.pause()
            active.play(uri, restart = false)
        } else {
            activeGain = gain
            applyVolumes()
            active.play(uri, restart = true, startAtMs = startAtMs, cacheKey = cacheKey)
        }
    }

    override fun preload(uri: String, cacheKey: String?, gain: Float) {
        if (preloaded == uri || isFading) return
        standbyGain = gain
        standby.volume = 0f
        standby.play(uri, restart = true, cacheKey = cacheKey)
        standby.pause()
        preloaded = uri
    }

    override fun handoff(uri: String, cacheKey: String?, gain: Float, fadeMs: Long) {
        finishFade()
        if (fadeMs <= 0) {
            play(uri, restart = true, cacheKey = cacheKey, gain = gain)
            return
        }
        val previous = active
        val previousGain = activeGain
        val ready = preloaded == uri
        swap()
        preloaded = null
        activeGain = gain
        outgoing = previous
        outgoingGain = previousGain
        fadeProgress = 0f
        applyVolumes()
        active.play(uri, restart = !ready, cacheKey = cacheKey)

        fading = scope.launch {
            var elapsed = 0L
            while (elapsed < fadeMs) {
                delay(stepMs)
                elapsed += stepMs
                fadeProgress = (elapsed.toFloat() / fadeMs).coerceAtMost(1f)
                applyVolumes()
            }
            fading = null
            finishFade()
        }
    }

    override fun setGain(gain: Float) {
        activeGain = gain
        applyVolumes()
    }

    override fun pause() {
        finishFade()
        active.pause()
    }

    override fun seekTo(positionMs: Long) {
        finishFade()
        active.seekTo(positionMs)
    }

    override fun setSpeed(speed: Float) {
        active.setSpeed(speed)
        standby.setSpeed(speed)
    }

    override fun setSkipSilence(enabled: Boolean) {
        active.setSkipSilence(enabled)
        standby.setSkipSilence(enabled)
    }

    override fun release() {
        fading?.cancel()
        active.release()
        standby.release()
    }

    /** Menghentikan pudar yang sedang berjalan: jalur lama dijeda dan jalur baru langsung penuh. */
    private fun finishFade() {
        fading?.cancel()
        fading = null
        val previous = outgoing ?: return
        outgoing = null
        fadeProgress = 1f
        previous.pause()
        previous.volume = 0f
        applyVolumes()
    }

    private fun swap() {
        val previous = active
        active = standby
        standby = previous
    }

    /** Kurva daya setara: jumlah energi kedua jalur tetap sama sepanjang crossfade. */
    private fun applyVolumes() {
        val angle = fadeProgress * PI.toFloat() / 2
        active.volume = (volume * activeGain * if (outgoing != null) sin(angle) else 1f).coerceIn(0f, 1f)
        outgoing?.let { it.volume = (volume * outgoingGain * cos(angle)).coerceIn(0f, 1f) }
        if (outgoing == null && standby !== active) standby.volume = 0f
    }
}
