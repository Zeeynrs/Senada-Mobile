package senada.share

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import senada.epochMillis
import senada.model.Track

/** Kecepatan bingkai video kartu lirik. */
internal const val CARD_FPS = 30

/** Ukuran kartu dalam piksel: 360×640 dp pada `Density(3f)`. */
private const val CARD_WIDTH_PX = 1080
private const val CARD_HEIGHT_PX = 1920

private const val MICROS_PER_SECOND = 1_000_000L
private const val MILLIS_PER_SECOND = 1_000L

/** Sumber bingkai kartu: menggambar kartu pada waktu lirik [timeMs] dan mengembalikan pikselnya. */
internal fun interface FrameSource {
    suspend fun capture(timeMs: Long): ImageBitmap
}

/** Hasil ekspor kartu lirik. */
internal sealed interface ExportResult {
    /**
     * Kartu tersimpan di [file]. [audioMissing] true bila video diminta dengan suara tetapi dibuat tanpa suara,
     * misalnya lagu belum diunduh saat offline; UI menampilkan pesan, bukan error.
     */
    data class Done(val file: Path, val mimeType: String, val audioMissing: Boolean = false) : ExportResult

    /** Ekspor gagal; tidak ada file yang tersisa. */
    data object Failed : ExportResult
}

/**
 * Menyusun ekspor kartu lirik sebagai gambar PNG atau video MP4 di [outDir].
 *
 * Bingkai diambil dari [frames] di konteks pemanggil (sheet memanggil dari Main, tempat panggung kartu hidup),
 * sedangkan encode PNG dan pekerjaan [VideoEncoder] berjalan di [Dispatchers.Default]. [encoder] membuat
 * encoder baru setiap dipanggil karena encoder hanya sekali pakai. Pembatalan coroutine membatalkan encoder,
 * menghapus file keluaran yang belum jadi, dan file audio sementara selalu dihapus.
 */
internal class LyricCardExporter(
    private val frames: FrameSource,
    private val encoder: () -> VideoEncoder?,
    private val audio: CardAudio,
    private val outDir: Path,
    private val encodePng: (ImageBitmap) -> ByteArray,
) {
    private val files = FileSystem.SYSTEM

    /** Kartu gambar pada [imageTimeMs], saat sorotan baris terakhir sedang berjalan. */
    suspend fun image(spec: LyricCardSpec): ExportResult {
        val output = outDir / "senada-lyrics-${epochMillis()}.png"
        return try {
            val bitmap = frames.capture(spec.imageTimeMs())
            withContext(Dispatchers.Default) {
                val png = encodePng(bitmap)
                files.createDirectories(outDir)
                files.write(output) { write(png) }
            }
            ExportResult.Done(output, mimeType = "image/png")
        } catch (e: CancellationException) {
            deleteQuietly(output)
            throw e
        } catch (_: Exception) {
            deleteQuietly(output)
            ExportResult.Failed
        }
    }

    /**
     * Kartu video sepanjang klip [spec], satu bingkai tiap 1/[CARD_FPS] detik. Dengan [withSound], potongan lagu
     * sesuai [audioRange] untuk [offsetMs] ikut disalin; bila suara tidak bisa diambil atau ditolak encoder,
     * video dibuat tanpa suara dengan `audioMissing = true`. [progress] menerima 0..1 di konteks pemanggil.
     */
    suspend fun video(
        spec: LyricCardSpec,
        track: Track,
        withSound: Boolean,
        offsetMs: Int,
        progress: (Float) -> Unit,
    ): ExportResult {
        if (!spec.videoAvailable || spec.durationMs <= 0) return ExportResult.Failed
        var current = encoder() ?: return ExportResult.Failed
        val output = outDir / "senada-lyrics-${epochMillis()}.mp4"
        var located: CardAudioResult? = null
        var finished = false
        try {
            files.createDirectories(outDir)
            located = if (withSound) audio.locate(track) else null
            val range = spec.audioRange(offsetMs)
            val clip = (located as? CardAudioResult.Ready)?.let { AudioClip(it.fileUri, range.first, range.last) }
            var audioMissing = withSound && clip == null

            try {
                withContext(Dispatchers.Default) {
                    current.start(output, CARD_WIDTH_PX, CARD_HEIGHT_PX, CARD_FPS, clip)
                }
            } catch (e: IllegalStateException) {
                // CancellationException juga IllegalStateException; pembatalan tidak boleh dianggap audio gagal.
                if (e is CancellationException || clip == null) throw e
                // File audio tanpa track audio atau reader gagal: encoder sekali pakai, jadi buat yang baru
                // dan ulangi tanpa suara.
                current.cancel()
                deleteQuietly(output)
                current = encoder() ?: return ExportResult.Failed
                withContext(Dispatchers.Default) {
                    current.start(output, CARD_WIDTH_PX, CARD_HEIGHT_PX, CARD_FPS, audio = null)
                }
                audioMissing = true
            }

            val frameCount = cardFrameCount(spec.durationMs)
            val pixels = IntArray(CARD_WIDTH_PX * CARD_HEIGHT_PX)
            progress(0f)
            for (index in 0 until frameCount) {
                val bitmap = frames.capture(spec.clipStartMs + index * MILLIS_PER_SECOND / CARD_FPS)
                check(bitmap.width == CARD_WIDTH_PX && bitmap.height == CARD_HEIGHT_PX) {
                    "Bingkai ${bitmap.width}×${bitmap.height}, seharusnya ${CARD_WIDTH_PX}×$CARD_HEIGHT_PX"
                }
                bitmap.readPixels(pixels)
                val encoding = current
                withContext(Dispatchers.Default) {
                    encoding.appendFrame(pixels, index * MICROS_PER_SECOND / CARD_FPS)
                }
                progress((index + 1).toFloat() / frameCount)
            }
            val encoding = current
            withContext(Dispatchers.Default) { encoding.finish() }
            finished = true
            progress(1f)
            return ExportResult.Done(output, mimeType = "video/mp4", audioMissing = audioMissing)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return ExportResult.Failed
        } finally {
            if (!finished) {
                runCatching { current.cancel() }
                deleteQuietly(output)
            }
            (located as? CardAudioResult.Ready)?.temporary?.let(::deleteQuietly)
        }
    }

    /** Menghapus semua file di [outDir]; dipanggil saat sheet ditutup dan saat aplikasi dibuka. */
    fun clear() {
        val children = runCatching { files.listOrNull(outDir) }.getOrNull() ?: return
        children.forEach { child -> runCatching { files.deleteRecursively(child, mustExist = false) } }
    }

    private fun deleteQuietly(path: Path) {
        runCatching { files.delete(path, mustExist = false) }
    }
}

/** Jumlah bingkai untuk klip [durationMs] pada [CARD_FPS], dibulatkan ke atas agar akhir klip tetap terisi. */
internal fun cardFrameCount(durationMs: Long): Int =
    ((durationMs * CARD_FPS + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
