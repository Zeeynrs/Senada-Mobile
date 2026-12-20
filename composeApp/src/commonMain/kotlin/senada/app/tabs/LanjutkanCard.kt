package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import senada.app.ArtworkAccentCache
import senada.app.loadArtworkAccent
import senada.app.nowplaying.PlaySourceState
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.liquid.rememberLiquidState
import senada.playback.PlaybackController

private const val ACCENT_ARTWORK_PX = 96
private val lanjutkanAccentCache = ArtworkAccentCache()

/** Mengamati keadaan Lanjutkan dengan pembatasan 1 detik agar shell utama tidak terus recomposition. */
@Composable
internal fun rememberLanjutkanState(
    playback: PlaybackController,
    active: Boolean,
): State<LanjutkanState> {
    val initial = remember(playback) { lanjutkanState(playback.state.value, PlaySourceState.current.value) }
    val flow = remember(playback, active) {
        if (!active) {
            flowOf(lanjutkanState(playback.state.value, PlaySourceState.current.value))
        } else {
            combine(playback.state, PlaySourceState.current, ::lanjutkanState)
                .distinctUntilChanged(::sameLanjutkanDisplay)
        }
    }
    return flow.collectAsState(initial)
}

internal fun sameLanjutkanDisplay(old: LanjutkanState, new: LanjutkanState): Boolean {
    if (old !is LanjutkanState.Resume || new !is LanjutkanState.Resume) return old == new
    return old.track == new.track &&
        old.durationMs == new.durationMs &&
        old.playing == new.playing &&
        old.source == new.source &&
        old.positionMs / 1_000L == new.positionMs / 1_000L
}

/**
 * Scrim tetap di tepi atas Beranda setinggi inset status bar + 24 dp: gradasi vertikal dari
 * warna latar tema (alpha 0.92) ke transparan, hanya muncul setelah kartu Lanjutkan mulai tergulir.
 */
@Composable
internal fun HomeTopScrim(
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val safeTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val totalHeight = safeTop + HOME_TOP_SCRIM_EXTRA_HEIGHT_DP.dp
    val holdFraction = if (totalHeight > 0.dp) (safeTop / totalHeight).coerceIn(0f, 0.85f) else 0f
    val background = MaterialTheme.colorScheme.background
    val brush = remember(background, holdFraction) {
        Brush.verticalGradient(
            0f to background.copy(alpha = HOME_TOP_SCRIM_MAX_ALPHA),
            holdFraction to background.copy(alpha = HOME_TOP_SCRIM_MAX_ALPHA),
            1f to background.copy(alpha = 0f),
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .graphicsLayer { alpha = progress() }
            .background(brush),
    )
}

/** Bagian Lanjutkan paling atas di Beranda: poster sampul lagu terakhir, atau poster sambutan. */
@Composable
internal fun LanjutkanCard(
    state: LanjutkanState,
    hidden: FlightHidden,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    onSearch: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liquidState = if (LocalSenadaLook.current.glass) rememberLiquidState() else null
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val side = posterArtworkSide(maxWidth)
        val wide = lanjutkanWide(maxWidth)
        when (state) {
            is LanjutkanState.Resume -> LanjutkanPoster(
                state = state,
                side = side,
                wide = wide,
                hidden = hidden,
                liquidState = liquidState,
                onPlayPause = onPlayPause,
                onOpen = onOpen,
                onSourceBounds = onSourceBounds,
            )
            LanjutkanState.Welcome -> LanjutkanWelcomePoster(side, wide, liquidState, onSearch)
        }
    }
}

@Composable
internal fun rememberResolvedLanjutkanAccent(artworkUrl: String?, externalAccent: Color?): Color? {
    val context = LocalPlatformContext.current
    var loaded by remember(artworkUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(artworkUrl, externalAccent, context) {
        if (externalAccent == null && !artworkUrl.isNullOrBlank()) {
            loaded = lanjutkanAccentCache.get(artworkUrl) {
                loadArtworkAccent(context, resizeGoogleArtwork(artworkUrl, ACCENT_ARTWORK_PX))
            }
        }
    }
    return externalAccent ?: loaded
}
