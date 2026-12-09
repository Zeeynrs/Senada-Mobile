package senada.app.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import senada.app.FullViewTheme
import senada.app.LocalArtworkAccent
import senada.app.rememberOfflineArtwork
import senada.app.tabs.FlightHidden
import senada.app.tabs.HomeCover
import senada.app.tabs.VINYL_LABEL_RADIUS_RATIO
import senada.app.tabs.drawVinylDisc
import senada.app.tabs.rememberResolvedLanjutkanAccent
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.offline.OfflineDownloads
import senada.playback.PlaybackState

private const val TURNTABLE_LABEL_RADIUS_RATIO = 0.39f
private const val TURNTABLE_LABEL_ARTWORK_PX = 384
private const val CLASSIC_COVER_ARTWORK_PX = 960

internal enum class FlightKind { Disc, Cover }

internal fun flightKindFor(theme: FullViewTheme): FlightKind =
    if (theme == FullViewTheme.Vinyl) FlightKind.Disc else FlightKind.Cover

/**
 * State bersama untuk animasi terbang dari kartu Lanjutkan ke Sedang diputar.
 * Layar Sedang diputar (termasuk perombakan masa depan) wajib terus memanggil [reportTarget].
 */
@Stable
internal class NowPlayingTargetState(kind: FlightKind = FlightKind.Cover) {
    var kind by mutableStateOf(kind)
    var source by mutableStateOf<Rect?>(null)
        private set
    var target by mutableStateOf<Rect?>(null)
        private set
    var window by mutableStateOf(Rect.Zero)
    var suppressed by mutableStateOf(false)
    private var lastDisc: Rect? = null
    private var lastSleeve: Rect? = null

    fun setSource(disc: Rect, sleeve: Rect) {
        source = when (kind) {
            FlightKind.Disc -> disc
            FlightKind.Cover -> sleeve
        }
    }

    fun updateHomeBounds(disc: Rect, sleeve: Rect) {
        lastDisc = disc
        lastSleeve = sleeve
        if (source != null) setSource(disc, sleeve)
    }

    fun armFromHome() {
        val disc = lastDisc
        val sleeve = lastSleeve
        if (disc != null && sleeve != null) setSource(disc, sleeve)
    }

    fun updateKind(next: FlightKind) {
        if (kind == next) return
        kind = next
        clearTarget()
        clearSource()
    }

    fun onPanelVisibilityChanged(visible: Boolean) {
        if (!visible) {
            clearSource()
            clearTarget()
            suppressed = false
        }
    }

    fun clearSource() {
        source = null
    }

    fun clearTarget() {
        target = null
    }

    fun reportTarget(measured: Rect, progress: Float, panelHeightPx: Float) {
        target = restingTarget(measured, progress, panelHeightPx)
    }

    fun isActive(progress: Float, motionEnabled: Boolean): Boolean =
        !suppressed && flightActive(source, target, progress, motionEnabled, window)
}

internal val LocalNowPlayingTarget = staticCompositionLocalOf<NowPlayingTargetState?> { null }

/** Menghapus pergeseran vertikal panel (`translationY`) agar posisi istirahat target tepat di akhir buka. */
internal fun restingTarget(measured: Rect, progress: Float, panelHeightPx: Float): Rect {
    val shiftUp = (1f - progress.coerceIn(0f, 1f)) * panelHeightPx
    return measured.translate(0f, -shiftUp)
}

/** Menginterpolasi kotak terbang secara linier antara [source] dan [target]; easing sudah dari panel. */
internal fun flightFrame(source: Rect, target: Rect, progress: Float): Rect {
    val t = progress.coerceIn(0f, 1f)
    return Rect(
        left = lerp(source.left, target.left, t),
        top = lerp(source.top, target.top, t),
        right = lerp(source.right, target.right, t),
        bottom = lerp(source.bottom, target.bottom, t),
    )
}

/** Benar hanya saat sumber dan target siap, panel sedang bergerak, gerak aktif, dan sumber masih di jendela. */
internal fun flightActive(
    source: Rect?,
    target: Rect?,
    progress: Float,
    motionEnabled: Boolean,
    window: Rect,
): Boolean {
    if (source == null || target == null) return false
    if (!motionEnabled) return false
    if (progress <= 0f || progress >= 1f) return false
    if (window.width <= 0f || window.height <= 0f) return false
    return source.overlaps(window)
}

@Composable
internal fun rememberNowPlayingTargetState(
    theme: FullViewTheme,
    panelVisible: Boolean,
): NowPlayingTargetState {
    val kind = flightKindFor(theme)
    val state = remember { NowPlayingTargetState(kind) }
    SideEffect { state.updateKind(kind) }
    LaunchedEffect(panelVisible) { state.onPanelVisibilityChanged(panelVisible) }
    return state
}

internal fun NowPlayingTargetState.hiddenHomePart(
    progress: Float,
    motionEnabled: Boolean,
): FlightHidden {
    if (!isActive(progress, motionEnabled)) return FlightHidden.None
    return when (kind) {
        FlightKind.Disc -> FlightHidden.Disc
        FlightKind.Cover -> FlightHidden.Sleeve
    }
}

/** Mengembalikan State agar hanya item Lanjutkan yang membaca perubahan awal/akhir terbang, bukan AppShell. */
@Composable
internal fun rememberHomeFlightHidden(
    state: NowPlayingTargetState,
    panel: NowPlayingPanelState,
    motionEnabled: Boolean,
): State<FlightHidden> = remember(state, panel, motionEnabled) {
    derivedStateOf { state.hiddenHomePart(panel.progress, motionEnabled) }
}

/** Benar saat panel Sedang diputar menutup penuh Beranda sehingga piringan di bawahnya berhenti berputar. */
@Composable
internal fun rememberHomeCoveredByPanel(panel: NowPlayingPanelState): State<Boolean> =
    remember(panel) { derivedStateOf { panel.progress >= 1f } }

/** Pembungkus sempit: membaca panel.progress hanya dalam derivedStateOf boolean dan fase gambar/layer. */
@Composable
internal fun ShellVinylFlightOverlay(
    state: NowPlayingTargetState,
    panel: NowPlayingPanelState,
    playbackState: PlaybackState,
    downloads: OfflineDownloads?,
) {
    if (!panel.visible) return
    val motionEnabled = LocalSenadaLook.current.animationScale > 0f
    val active by remember(state, panel, motionEnabled) {
        derivedStateOf { state.isActive(panel.progress, motionEnabled) }
    }
    if (!active) return
    val track = if (playbackState.audio.selection == null) {
        playbackState.queue.playOrder.firstOrNull()?.track
    } else {
        playbackState.currentEntry?.track
    }
    val artwork = rememberOfflineArtwork(track?.id, downloads) ?: track?.artworkUrl
    val resolvedAccent = rememberResolvedLanjutkanAccent(artwork, LocalArtworkAccent.current)
    VinylFlightOverlay(state = state, progress = { panel.progress }, artwork = artwork, accent = resolvedAccent)
}

/** Menggambar salinan piringan atau sampul berukuran tetap yang digerakkan sepenuhnya di graphicsLayer. */
@Composable
internal fun VinylFlightOverlay(
    state: NowPlayingTargetState,
    progress: () -> Float,
    artwork: String?,
    accent: Color?,
) {
    val source = state.source ?: return
    val target = state.target ?: return
    if (source.width <= 0f || source.height <= 0f || target.width <= 0f || target.height <= 0f) return
    val density = LocalDensity.current
    val widthDp = with(density) { target.width.toDp() }
    val heightDp = with(density) { target.height.toDp() }

    Box(
        modifier = Modifier
            .size(width = widthDp, height = heightDp)
            .graphicsLayer {
                val frame = flightFrame(source, target, progress())
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = frame.left - state.window.left
                translationY = frame.top - state.window.top
                scaleX = frame.width / target.width
                scaleY = frame.height / target.height
            },
    ) {
        when (state.kind) {
            FlightKind.Disc -> FlyingDisc(
                progress = progress,
                labelRatio = { lerp(VINYL_LABEL_RADIUS_RATIO, TURNTABLE_LABEL_RADIUS_RATIO, progress().coerceIn(0f, 1f)) },
                artwork = artwork,
                accent = accent,
            )
            FlightKind.Cover -> FlyingCover(artwork = artwork)
        }
    }
}

@Composable
private fun FlyingDisc(
    progress: () -> Float,
    labelRatio: () -> Float,
    artwork: String?,
    accent: Color?,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val radius = minOf(size.width, size.height) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val bodyBrush = if (radius > 0f) {
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF29282C), Color(0xFF101014), Color(0xFF1D1C21)),
                            center = center,
                            radius = radius,
                        )
                    } else null
                    val grooveStroke = Stroke(0.65.dp.toPx())
                    val rimStroke = Stroke(1.dp.toPx())
                    onDrawBehind {
                        drawVinylDisc(
                            accent = accent,
                            center = center,
                            radius = radius,
                            labelRadiusRatio = labelRatio(),
                            bodyBrush = bodyBrush,
                            grooveStroke = grooveStroke,
                            rimStroke = rimStroke,
                        )
                    }
                },
        )
        FlyingDiscLabel(progress = progress, labelRatio = labelRatio, artwork = artwork)
    }
}

@Composable
private fun FlyingDiscLabel(
    progress: () -> Float,
    labelRatio: () -> Float,
    artwork: String?,
) {
    Box(
        modifier = Modifier
            .fillMaxSize(TURNTABLE_LABEL_RADIUS_RATIO)
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                val ratioScale = labelRatio() / TURNTABLE_LABEL_RADIUS_RATIO
                scaleX = ratioScale
                scaleY = ratioScale
                alpha = p
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color(0xFF343038)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SenadaIcons.Album,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxSize(0.34f),
            )
            val model = remember(artwork) {
                artwork?.takeIf(String::isNotBlank)?.let { resizeGoogleArtwork(it, TURNTABLE_LABEL_ARTWORK_PX) }
            }
            if (model != null) {
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(Modifier.size(10.dp).shadow(2.dp, CircleShape).background(Color(0xFFD8D9DD), CircleShape))
        Box(Modifier.size(4.dp).background(Color(0xFF25272C), CircleShape))
    }
}

@Composable
private fun FlyingCover(artwork: String?) {
    val shape = RoundedCornerShape(LocalSenadaLook.current.coverRadius)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(
                elevation = 22.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.48f),
                spotColor = Color.Black.copy(alpha = 0.48f),
            )
            .clip(shape),
    ) {
        HomeCover(
            modifier = Modifier.fillMaxSize(),
            icon = SenadaIcons.MusicNote,
            artworkUrl = artwork,
            imageSize = CLASSIC_COVER_ARTWORK_PX,
            iconSize = 48.dp,
        )
    }
}
