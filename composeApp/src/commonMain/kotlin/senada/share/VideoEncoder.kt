package senada.share

/**
 * Potongan audio yang disalin ke video tanpa encode ulang.
 *
 * [fileUri] berupa URI file lokal (`file://...`); [startMs] dan [endMs] memakai waktu audio lagu.
 * Di video, sampel audio digeser sehingga [startMs] jatuh di detik 0.
 */
internal data class AudioClip(val fileUri: String, val startMs: Long, val endMs: Long)

/** Encoder MP4 (H.264 + AAC passthrough) per platform untuk kartu lirik video. */
internal interface VideoEncoder {
    /** Membuka file keluaran; audio null = video tanpa suara. */
    suspend fun start(output: okio.Path, width: Int, height: Int, fps: Int, audio: AudioClip?)
    /** argb: width*height piksel ARGB_8888 (urutan ImageBitmap.readPixels). */
    suspend fun appendFrame(argb: IntArray, presentationUs: Long)
    suspend fun finish()
    fun cancel()
}

/** null bila platform belum bisa membuat video; pilihan Video lalu disembunyikan. */
internal expect fun createVideoEncoder(): VideoEncoder?
