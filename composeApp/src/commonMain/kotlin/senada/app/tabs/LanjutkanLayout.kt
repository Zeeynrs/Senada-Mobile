package senada.app.tabs

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.nowplaying.PlaySource
import senada.app.nowplaying.label
import senada.app.playbackTime
import senada.resources.Res
import senada.resources.home_continue_label

internal const val LANJUTKAN_REF_WIDTH_DP = 360f
internal const val LANJUTKAN_REF_SLEEVE_DP = 178f
internal const val LANJUTKAN_MAX_SLEEVE_DP = 220f
internal const val LANJUTKAN_WIDE_MIN_DP = 600f
internal const val LANJUTKAN_POSTER_MAX_SIDE_DP = 420f
internal const val VINYL_TURN_MS = 1_800
internal const val HOME_TOP_SCRIM_FADE_START_DP = 200f
internal const val HOME_TOP_SCRIM_FADE_END_DP = 280f
internal const val HOME_TOP_SCRIM_EXTRA_HEIGHT_DP = 24
internal const val HOME_TOP_SCRIM_MAX_ALPHA = 0.92f

internal enum class FlightHidden { None, Disc, Sleeve }

internal fun lanjutkanSleeveSize(contentWidth: Dp): Dp {
    val scaled = (contentWidth.value.coerceAtLeast(0f) * LANJUTKAN_REF_SLEEVE_DP / LANJUTKAN_REF_WIDTH_DP)
        .coerceAtMost(LANJUTKAN_MAX_SLEEVE_DP)
    return scaled.dp
}

internal fun lanjutkanWide(contentWidth: Dp): Boolean =
    contentWidth.value >= LANJUTKAN_WIDE_MIN_DP

internal fun vinylSpins(playing: Boolean, motionEnabled: Boolean, covered: Boolean = false): Boolean =
    playing && motionEnabled && !covered

/**
 * Progres kemunculan scrim atas Beranda (0f..1f): tetap 0 saat di atas hingga 200 dp,
 * lalu memudar naik sampai 1f di 280 dp (atau saat item Lanjutkan sudah lewat).
 */
internal fun homeTopScrimProgress(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffsetDp: Float,
): Float {
    if (firstVisibleItemIndex > 0) return 1f
    if (firstVisibleItemScrollOffsetDp <= HOME_TOP_SCRIM_FADE_START_DP) return 0f
    val span = (HOME_TOP_SCRIM_FADE_END_DP - HOME_TOP_SCRIM_FADE_START_DP).coerceAtLeast(1f)
    return ((firstVisibleItemScrollOffsetDp - HOME_TOP_SCRIM_FADE_START_DP) / span).coerceIn(0f, 1f)
}

/** Sisi persegi sampul poster: selebar layar di layar sempit, dibatasi 420 dp di layar lebar. */
internal fun posterArtworkSide(contentWidth: Dp): Dp =
    if (lanjutkanWide(contentWidth)) LANJUTKAN_POSTER_MAX_SIDE_DP.dp else contentWidth.coerceAtLeast(0.dp)

/** Teks chip poster, misalnya "LANJUTKAN · DAILY MIX 3", atau "LANJUTKAN" saja tanpa sumber. */
internal fun lanjutkanChipLabel(source: PlaySource?, language: AppLanguage): String {
    val label = AppStrings.get(Res.string.home_continue_label, language)
    val name = when (source) {
        is PlaySource.Playlist -> source.name
        is PlaySource.Artist -> source.name
        is PlaySource.Album -> source.title
        else -> source.label(language)
    }
    return if (name.isNullOrBlank()) label else "$label \u00B7 ${name.uppercase()}"
}

/** Sisa waktu dengan tanda minus (U+2212), atau null bila durasi belum diketahui. */
internal fun lanjutkanRemainingTime(positionMs: Long, durationMs: Long?): String? {
    val duration = durationMs?.takeIf { it > 0L } ?: return null
    return "\u2212" + playbackTime((duration - positionMs).coerceAtLeast(0L))
}
