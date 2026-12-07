package senada.share

// Encoder video Android: MediaCodec `video/avc` dengan input Surface, ditulis MediaMuxer ke MP4.
// Tiap bingkai disalin ke satu Bitmap yang dipakai ulang lalu digambar lewat lockHardwareCanvas.
// Codec berjalan dalam mode async (callback di HandlerThread sendiri) supaya keluaran terus dikuras
// ke muxer; dalam mode sinkron, lockHardwareCanvas bisa macet menunggu codec yang menunggu kita.
// Bingkai Canvas tidak bisa membawa timestamp sendiri (Surface memakai jam sistem), jadi
// presentationUs disimpan berurutan dan dipasang ke keluaran sesuai urutannya (AVC tanpa B-frame
// keluar sesuai urutan masuk). Audio AAC disalin tanpa encode ulang dari MediaExtractor, digeser ke
// 0, dan diselipkan di antara bingkai video seperti encoder iOS.

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path

internal actual fun createVideoEncoder(): VideoEncoder? =
    if (avcEncoderName(CARD_WIDTH, CARD_HEIGHT, CARD_FPS) != null) AndroidVideoEncoder() else null

private const val MICROS = 1_000_000L
private const val VIDEO_BIT_RATE = 8_000_000
private const val I_FRAME_INTERVAL_S = 1
private const val AUDIO_BUFFER_BYTES = 256 * 1024

// Ukuran kartu lirik (Global Constraints rencana); dipakai untuk memeriksa dukungan encoder.
private const val CARD_WIDTH = 1080
private const val CARD_HEIGHT = 1920
private const val CARD_FPS = 30

/** Nama encoder AVC yang mendukung ukuran dan fps ini, atau null bila tidak ada. */
private fun avcEncoderName(width: Int, height: Int, fps: Int): String? = runCatching {
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
    format.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
    MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
}.getOrNull()

private class AndroidVideoEncoder : VideoEncoder {
    /** Menjaga semua status di bawah, kecuali saat menggambar ke [surface] (lihat [drawing]). */
    private val lock = Any()

    private var used = false
    private var cancelled = false
    private var finished = false
    private var failure: Throwable? = null

    private var outputFile: File? = null
    private var width = 0
    private var height = 0
    private var frameDurationUs = 0L
    private var lastPresentationUs = -1L

    private var thread: HandlerThread? = null
    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var bitmap: Bitmap? = null
    /** true selama appendFrame menggambar di luar [lock]; surface dan bitmap dilepas setelahnya. */
    private var drawing = false
    /** presentationUs bingkai yang sudah masuk Surface tetapi keluarannya belum ditulis. */
    private val pendingPresentationUs = ArrayDeque<Long>()
    private val drained = CompletableDeferred<Unit>()

    private var muxer: MediaMuxer? = null
    private var muxerStarted = false
    private var videoTrack = -1
    private var lastVideoUs = -1L

    private var extractor: MediaExtractor? = null
    private var audioFormat: MediaFormat? = null
    private var audioTrack = -1
    private var audioStartUs = 0L
    private var audioEndUs = 0L
    private var audioBuffer: ByteBuffer? = null
    private val audioInfo = MediaCodec.BufferInfo()

    override suspend fun start(output: Path, width: Int, height: Int, fps: Int, audio: AudioClip?) {
        require(width > 0 && height > 0 && fps > 0)
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                check(!used && !cancelled) { "Encoder hanya dipakai sekali" }
                used = true
                try {
                    open(output, width, height, fps, audio)
                } catch (e: Throwable) {
                    // Codec dan muxer memegang sumber daya perangkat; jangan menunggu pemanggil membatalkan.
                    cancelLocked()
                    throw e
                }
            }
        }
    }

    /** Dipanggil di dalam [lock]. */
    private fun open(output: Path, width: Int, height: Int, fps: Int, audio: AudioClip?) {
        this.width = width
        this.height = height
        frameDurationUs = MICROS / fps
        val file = output.toFile()
        outputFile = file
        file.parentFile?.mkdirs()
        file.delete()

        // Audio dibuka lebih dulu: file tanpa track audio gagal sebelum codec dibuat.
        if (audio != null) openAudio(audio)

        muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_S)
        }
        val name = avcEncoderName(width, height, fps)
        val newCodec = if (name != null) {
            MediaCodec.createByCodecName(name)
        } else {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        }
        codec = newCodec
        val newThread = HandlerThread("SenadaVideoEncoder").also { it.start() }
        thread = newThread
        newCodec.setCallback(CodecCallback(), Handler(newThread.looper))
        newCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = newCodec.createInputSurface()
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        newCodec.start()
    }

    /** Memilih track audio dan maju ke sampel pertama klip. Dipanggil di dalam [lock]. */
    private fun openAudio(clip: AudioClip) {
        require(clip.endMs > clip.startMs) { "Klip audio kosong" }
        val path = Uri.parse(clip.fileUri).path ?: error("URI audio tidak berisi path: ${clip.fileUri}")
        val newExtractor = MediaExtractor()
        extractor = newExtractor
        newExtractor.setDataSource(path)
        val track = (0 until newExtractor.trackCount).firstOrNull { index ->
            newExtractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("File audio tidak punya track audio")
        val format = newExtractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)
        // MP4 hanya menerima AAC tanpa encode ulang; format lain (mis. MP3 impor) ditolak di sini.
        check(mime == MediaFormat.MIMETYPE_AUDIO_AAC) { "Audio bukan AAC ($mime)" }
        newExtractor.selectTrack(track)

        audioStartUs = clip.startMs * 1_000
        audioEndUs = clip.endMs * 1_000
        newExtractor.seekTo(audioStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        // Sampel sebelum awal klip akan bertimestamp negatif setelah digeser; buang.
        while (newExtractor.sampleTime in 0 until audioStartUs) newExtractor.advance()
        val first = newExtractor.sampleTime
        check(first in audioStartUs until audioEndUs) { "Klip audio tidak berisi sampel" }

        val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } else {
            0
        }
        audioBuffer = ByteBuffer.allocateDirect(maxOf(maxInput, AUDIO_BUFFER_BYTES))
        audioFormat = format
    }

    override suspend fun appendFrame(argb: IntArray, presentationUs: Long) {
        require(argb.size >= width * height) { "Bingkai kurang dari ${width}x$height piksel" }
        withContext(Dispatchers.IO) {
            val (target, pixels) = synchronized(lock) {
                ensureEncoding()
                require(presentationUs > lastPresentationUs) { "presentationUs harus naik" }
                pendingPresentationUs.addLast(presentationUs)
                drawing = true
                checkNotNull(surface) to checkNotNull(bitmap)
            }
            // Di luar lock: lockHardwareCanvas bisa menunggu codec, dan callback codec butuh lock.
            try {
                pixels.setPixels(argb, 0, width, 0, 0, width, height)
                val canvas = target.lockHardwareCanvas()
                try {
                    canvas.drawBitmap(pixels, 0f, 0f, null)
                } finally {
                    target.unlockCanvasAndPost(canvas)
                }
            } catch (e: Exception) {
                synchronized(lock) { check(!cancelled) { "Encoder dibatalkan" } }
                throw e
            } finally {
                synchronized(lock) {
                    drawing = false
                    if (cancelled || finished) releaseSurface()
                }
            }
            synchronized(lock) {
                ensureEncoding()
                lastPresentationUs = presentationUs
                // Selipkan audio sampai bingkai ini supaya MP4 tetap berselang-seling.
                pumpAudio(untilUs = presentationUs, endUs = Long.MAX_VALUE)
            }
        }
    }

    override suspend fun finish() {
        withContext(Dispatchers.IO) {
            val done = synchronized(lock) {
                ensureEncoding()
                check(lastPresentationUs >= 0) { "Belum ada bingkai" }
                checkNotNull(codec).signalEndOfInputStream()
                drained
            }
            done.await()
            synchronized(lock) {
                ensureEncoding()
                check(muxerStarted) { "Encoder tidak menghasilkan bingkai" }
                // Sesi berakhir di bingkai terakhir + 1 bingkai; audio sesudahnya dibuang.
                pumpAudio(untilUs = Long.MAX_VALUE, endUs = lastPresentationUs + frameDurationUs)
                checkNotNull(muxer).stop()
                finished = true
                releaseAll()
            }
        }
    }

    override fun cancel() {
        synchronized(lock) { cancelLocked() }
    }

    /** Idempoten: melepas semua sumber daya lalu menghapus file keluaran. Dipanggil di dalam [lock]. */
    private fun cancelLocked() {
        if (cancelled) return
        cancelled = true
        drained.completeExceptionally(IllegalStateException("Encoder dibatalkan"))
        releaseAll()
        outputFile?.delete()
    }

    private fun ensureEncoding() {
        check(!cancelled) { "Encoder dibatalkan" }
        check(!finished) { "Encoder sudah selesai" }
        checkNotNull(codec) { "Encoder belum dimulai" }
        failure?.let { throw IllegalStateException("Encoder video gagal: ${it.message}", it) }
    }

    /**
     * Menyalin sampel audio yang (setelah digeser) ≤ [untilUs]. Klip dianggap habis pada akhir
     * [AudioClip.endMs] atau bila sampel berikutnya ≥ [endUs]. Dipanggil di dalam [lock].
     */
    private fun pumpAudio(untilUs: Long, endUs: Long) {
        val source = extractor ?: return
        if (!muxerStarted) return
        val out = checkNotNull(muxer)
        val buffer = checkNotNull(audioBuffer)
        while (true) {
            val timeUs = source.sampleTime
            if (timeUs < 0 || timeUs >= audioEndUs) break
            val shiftedUs = timeUs - audioStartUs
            if (shiftedUs >= endUs) break
            if (shiftedUs > untilUs) return
            if (shiftedUs < 0) {
                source.advance()
                continue
            }
            buffer.clear()
            val size = source.readSampleData(buffer, 0)
            if (size < 0) break
            val flags = if ((source.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            audioInfo.set(0, size, shiftedUs, flags)
            out.writeSampleData(audioTrack, buffer, audioInfo)
            source.advance()
        }
        releaseExtractor()
    }

    private fun fail(error: Throwable) {
        if (failure == null) failure = error
        drained.completeExceptionally(error)
    }

    /** Dipanggil di dalam [lock]. */
    private fun releaseAll() {
        val oldCodec = codec
        codec = null
        oldCodec?.let { runCatching { it.stop() }; runCatching { it.release() } }
        thread?.quitSafely()
        thread = null
        val oldMuxer = muxer
        muxer = null
        muxerStarted = false
        // release() memanggil stop() dulu bila muxer berjalan; stop() melempar bila belum ada sampel,
        // dan setelah itu baru release() kedua yang benar-benar melepas muxer.
        oldMuxer?.let { if (runCatching { it.release() }.isFailure) runCatching { it.release() } }
        releaseExtractor()
        pendingPresentationUs.clear()
        if (!drawing) releaseSurface()
    }

    private fun releaseExtractor() {
        extractor?.let { runCatching { it.release() } }
        extractor = null
        audioBuffer = null
    }

    private fun releaseSurface() {
        surface?.release()
        surface = null
        bitmap?.recycle()
        bitmap = null
    }

    private inner class CodecCallback : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
            synchronized(lock) {
                if (codec !== this@AndroidVideoEncoder.codec) return
                try {
                    check(!muxerStarted) { "Format video berubah di tengah encode" }
                    val out = checkNotNull(muxer)
                    videoTrack = out.addTrack(format)
                    // Semua track harus terdaftar sebelum muxer.start().
                    audioFormat?.let { audioTrack = out.addTrack(it) }
                    out.start()
                    muxerStarted = true
                } catch (e: Exception) {
                    fail(e)
                }
            }
        }

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            synchronized(lock) {
                if (codec !== this@AndroidVideoEncoder.codec) return
                try {
                    val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    // Data konfigurasi (SPS/PPS) sudah ikut di format track; jangan ditulis sebagai sampel.
                    if (info.size > 0 && !isConfig) {
                        check(muxerStarted) { "Bingkai video keluar sebelum formatnya diketahui" }
                        val buffer = checkNotNull(codec.getOutputBuffer(index))
                        val presentationUs = pendingPresentationUs.removeFirstOrNull()
                            ?: (lastVideoUs + frameDurationUs)
                        val sample = MediaCodec.BufferInfo()
                        sample.set(info.offset, info.size, presentationUs, info.flags)
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        checkNotNull(muxer).writeSampleData(videoTrack, buffer, sample)
                        lastVideoUs = presentationUs
                    }
                    codec.releaseOutputBuffer(index, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) drained.complete(Unit)
                } catch (e: Exception) {
                    fail(e)
                }
            }
        }

        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
            synchronized(lock) {
                if (codec !== this@AndroidVideoEncoder.codec) return
                fail(e)
            }
        }
    }
}
