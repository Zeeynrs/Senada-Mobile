package senada.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** Kepadatan panggung: [CARD_WIDTH_DP] dp menjadi [CARD_WIDTH_PX] px. */
private val STAGE_DENSITY = CARD_WIDTH_PX.toFloat() / CARD_WIDTH_DP

/** Batas tunggu bingkai sebelum [LyricCardStage.capture] menyerah karena panggung tidak pernah digambar. */
private const val MAX_WAIT_FRAMES = 60

/**
 * Panggung tersembunyi yang menggambar [LyricCard] berukuran [CARD_WIDTH_PX]×[CARD_HEIGHT_PX] px ke `GraphicsLayer`
 * dan menangkapnya sebagai bingkai pada waktu lirik tertentu.
 *
 * Dibuat dengan [rememberLyricCardStage]; composable yang sama wajib memasang [LyricCardStageHost] di pohon UI.
 * Waktu kartu diatur oleh [capture], bukan jam nyata, sehingga bingkai video tetap rapi walau tiap bingkai lambat.
 */
internal class LyricCardStage internal constructor(
    spec: LyricCardSpec,
    accent: Color,
    artwork: Painter?,
    internal val layer: GraphicsLayer,
    private val frameContext: CoroutineContext,
) {
    internal var spec by mutableStateOf(spec)
    internal var accent by mutableStateOf(accent)
    internal var artwork by mutableStateOf(artwork)

    /** Waktu lirik yang sedang digambar panggung. */
    internal val timeMs: MutableLongState = mutableLongStateOf(spec.imageTimeMs())

    /** Waktu yang terakhir benar-benar direkam ke [layer]; ditulis saat menggambar, di utas UI. */
    internal var recordedTimeMs = Long.MIN_VALUE

    /**
     * Menggambar kartu pada waktu lirik [timeMs] dan mengembalikan bingkainya.
     *
     * Berjalan di dispatcher dan jam bingkai komposisi panggung, apa pun dispatcher pemanggil. Menunggu sampai
     * waktu itu benar-benar direkam (paling sedikit dua bingkai, agar tata letak teks yang baru ikut tergambar).
     * Melempar [IllegalStateException] bila [LyricCardStageHost] tidak terpasang.
     */
    suspend fun capture(timeMs: Long): ImageBitmap = withContext(frameContext) {
        this@LyricCardStage.timeMs.longValue = timeMs
        var frames = 0
        while (frames < 2 || recordedTimeMs != timeMs) {
            check(frames < MAX_WAIT_FRAMES) { "LyricCardStageHost belum dipasang di pohon UI" }
            withFrameNanos { }
            frames++
        }
        layer.toImageBitmap()
    }
}

/**
 * Membuat [LyricCardStage] untuk [spec]. Perubahan [spec], [accent], atau [artwork] (misalnya sampul yang baru
 * selesai dimuat) diteruskan ke panggung yang sama, jadi pemegang panggung tidak perlu menggantinya.
 */
@Composable
internal fun rememberLyricCardStage(spec: LyricCardSpec, accent: Color, artwork: Painter?): LyricCardStage {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val stage = remember(layer, scope) {
        // Tanpa Job: pembatalan tetap mengikuti pemanggil capture, bukan umur komposisi.
        LyricCardStage(spec, accent, artwork, layer, scope.coroutineContext.minusKey(Job))
    }
    SideEffect {
        stage.spec = spec
        stage.accent = accent
        stage.artwork = artwork
    }
    return stage
}

/**
 * Tempat [LyricCardStage] menggambar. Kartu direkam ke `GraphicsLayer` panggung tanpa pernah digambar ke layar,
 * sehingga tidak terlihat, tidak memakan tempat (0×0 dp), dan disembunyikan dari pembaca layar.
 */
@Composable
internal fun LyricCardStageHost(stage: LyricCardStage, modifier: Modifier = Modifier) {
    Box(modifier.size(0.dp).clearAndSetSemantics { }) {
        CompositionLocalProvider(LocalDensity provides Density(STAGE_DENSITY)) {
            LyricCard(
                stage.spec,
                stage.accent,
                stage.artwork,
                stage.timeMs,
                // wrapContentSize(unbounded) memberi kartu ukuran penuhnya walau kotak induk 0×0,
                // sehingga rekaman berukuran CARD_WIDTH_PX×CARD_HEIGHT_PX.
                Modifier
                    .wrapContentSize(unbounded = true)
                    .drawWithContent {
                        // Dibaca di sini agar setiap capture merekam ulang seluruh kartu.
                        val time = stage.timeMs.longValue
                        stage.layer.record { this@drawWithContent.drawContent() }
                        stage.recordedTimeMs = time
                    },
            )
        }
    }
}
