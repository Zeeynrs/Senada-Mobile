package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.LocalAppLanguage
import senada.app.SenadaMark
import senada.app.appString
import senada.app.glass.GlassPanel
import senada.app.glass.LocalLiquidState
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.app.theme.SenadaPalette
import senada.liquid.LiquidState
import senada.liquid.liquefiable
import senada.resources.Res
import senada.resources.a11y_open_now_playing
import senada.resources.home_hero_welcome_reason
import senada.resources.home_hero_welcome_title

private const val SHADE_CLEAR_UNTIL = 0.45f
private const val SHADE_DENSE_AT = 0.82f
private const val TOP_SHADE_ALPHA = 0.35f
private const val TOP_SHADE_END = 0.22f
private val PosterTextPadding = 20.dp

/** Poster Lanjutkan: sampul persegi selebar layar yang memudar ke halaman, teks dan kontrol di atasnya. */
@Composable
internal fun LanjutkanPoster(
    state: LanjutkanState.Resume,
    side: Dp,
    wide: Boolean,
    hidden: FlightHidden,
    liquidState: LiquidState?,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
) {
    val chip = lanjutkanChipLabel(state.source, LocalAppLanguage.current)
    PosterLayout(
        side = side,
        wide = wide,
        liquidState = liquidState,
        art = { PosterCover(state.track.artworkUrl, state.track.title, hidden, onOpen, onSourceBounds) },
        top = { PosterChip(chip) },
        bottom = { LanjutkanPosterDetails(state, onPlayPause) },
    )
}

/** Poster sambutan saat belum ada lagu: gradasi gelap, logo Senada, sambutan, dan kolom cari kaca. */
@Composable
internal fun LanjutkanWelcomePoster(
    side: Dp,
    wide: Boolean,
    liquidState: LiquidState?,
    onSearch: () -> Unit,
) {
    PosterLayout(
        side = side,
        wide = wide,
        liquidState = liquidState,
        art = { WelcomeArt() },
        top = null,
        bottom = { WelcomeDetails(onSearch) },
    )
}

@Composable
private fun PosterLayout(
    side: Dp,
    wide: Boolean,
    liquidState: LiquidState?,
    art: @Composable BoxScope.() -> Unit,
    top: (@Composable () -> Unit)?,
    bottom: @Composable () -> Unit,
) {
    val safeTop = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    if (wide) {
        WidePosterLayout(side, safeTop, liquidState, art, top, bottom)
        return
    }
    Box(modifier = Modifier.fillMaxWidth().height(side)) {
        Box(
            modifier = Modifier
                .size(side)
                .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier),
        ) {
            art()
            PosterShade()
        }
        CompositionLocalProvider(LocalLiquidState provides liquidState) {
            if (top != null) {
                Box(Modifier.align(Alignment.TopStart).padding(start = 18.dp, end = 18.dp, top = safeTop + 10.dp)) { top() }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .posterTextScrim()
                    .padding(start = PosterTextPadding, end = PosterTextPadding, bottom = 4.dp),
            ) { bottom() }
        }
    }
}

/** Layar lebar: sampul dibatasi di kiri, teks dan kontrol kaca di kanan di atas latar tenang. */
@Composable
private fun WidePosterLayout(
    side: Dp,
    safeTop: Dp,
    liquidState: LiquidState?,
    art: @Composable BoxScope.() -> Unit,
    top: (@Composable () -> Unit)?,
    bottom: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(LocalSenadaLook.current.coverRadius)
    val backdrop = Brush.verticalGradient(listOf(SenadaPalette.DarkSurfaceHigh, MaterialTheme.colorScheme.background))
    Box(modifier = Modifier.fillMaxWidth()) {
        // The chip and play button sit beside the cover here, so the glass refracts a quiet backdrop.
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)
                .background(backdrop),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = safeTop + 14.dp, start = PosterTextPadding, end = PosterTextPadding, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(side).clip(shape)) { art() }
            CompositionLocalProvider(LocalLiquidState provides liquidState) {
                Column(modifier = Modifier.weight(1f)) {
                    if (top != null) {
                        top()
                        Spacer(Modifier.height(12.dp))
                    }
                    bottom()
                }
            }
        }
    }
}

@Composable
private fun BoxScope.PosterCover(
    artworkUrl: String?,
    title: String,
    hidden: FlightHidden,
    onOpen: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
) {
    val openLabel = appString(Res.string.a11y_open_now_playing)
    Box(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coords -> coords.unclippedBoundsInWindow()?.let { onSourceBounds(it, it) } }
            .graphicsLayer { alpha = if (hidden != FlightHidden.None) 0f else 1f }
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "$openLabel: $title" },
    ) {
        HomeCover(
            modifier = Modifier.fillMaxSize(),
            icon = SenadaIcons.MusicNote,
            artworkUrl = artworkUrl,
            imageSize = SHARED_COVER_ARTWORK_PX,
            iconSize = 56.dp,
        )
    }
}

/** Gradasi atas untuk status bar dan chip, gradasi bawah agar teks putih terbaca di sampul terang. */
@Composable
internal fun BoxScope.PosterShade(topAlpha: Float = TOP_SHADE_ALPHA, bottomAlpha: Float = 1f) {
    val background = MaterialTheme.colorScheme.background
    val bottomShade = remember(background, bottomAlpha) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            SHADE_CLEAR_UNTIL to Color.Transparent,
            SHADE_DENSE_AT to background.copy(alpha = 0.85f * bottomAlpha),
            1f to background.copy(alpha = bottomAlpha),
        )
    }
    val topShade = remember(topAlpha) {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = topAlpha),
            TOP_SHADE_END to Color.Transparent,
        )
    }
    Box(Modifier.matchParentSize().background(topShade))
    Box(Modifier.matchParentSize().background(bottomShade))
}

@Composable
private fun PosterChip(label: String) {
    GlassPanel(shape = RoundedCornerShape(14.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun BoxScope.WelcomeArt() {
    val background = MaterialTheme.colorScheme.background
    val base = remember(background) {
        Brush.verticalGradient(listOf(SenadaPalette.DarkSurfaceHigh, background))
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(base)
            .background(WelcomeGlowBrush),
    ) {
        SenadaMark(
            modifier = Modifier.align(BiasAlignment(0f, -0.4f)).size(72.dp),
            tint = Color.White,
        )
    }
}

/** Cahaya radial lembut 30% dari atas; jari-jarinya relatif agar sama di semua ukuran. */
private val WelcomeGlowBrush = object : ShaderBrush() {
    override fun createShader(size: Size) =
        RadialGradientShader(
            center = Offset(size.width / 2f, size.height * 0.3f),
            radius = (size.minDimension * 0.6f).coerceAtLeast(1f),
            colors = listOf(SenadaPalette.Decoration.copy(alpha = 0.5f), Color.Transparent),
        )
}

@Composable
private fun WelcomeDetails(onSearch: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            text = appString(Res.string.home_hero_welcome_reason),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 30.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            color = Color.White,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = appString(Res.string.home_hero_welcome_title),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = Color.White.copy(alpha = 0.75f),
        )
        Spacer(Modifier.height(12.dp))
        WelcomeSearchPill(onClick = onSearch)
    }
}

private const val SCRIM_SAMPLES = 6

/** Lapisan gelap yang menempel pada blok teks: memudar masuk di atas teks, lalu tetap di belakangnya. */
@Composable
internal fun Modifier.posterTextScrim(): Modifier {
    val background = MaterialTheme.colorScheme.background
    return drawBehind {
        val lead = POSTER_TEXT_SCRIM_LEAD_DP.dp.toPx()
        val stops = Array(SCRIM_SAMPLES) { i ->
            val f = i / (SCRIM_SAMPLES - 1f)
            f to background.copy(alpha = posterTextScrimAlpha((f - 1f) * POSTER_TEXT_SCRIM_LEAD_DP))
        }
        drawRect(
            brush = Brush.verticalGradient(*stops, startY = -lead, endY = 0f),
            topLeft = Offset(0f, -lead),
            size = Size(size.width, lead),
        )
        drawRect(color = background.copy(alpha = POSTER_TEXT_SCRIM_ALPHA), size = size)
    }
}
