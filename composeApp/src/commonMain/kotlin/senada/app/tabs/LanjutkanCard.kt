package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.ArtworkAccentCache
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.glass.GlassIconButton
import senada.app.glass.GlassPanel
import senada.app.glass.LocalLiquidState
import senada.app.glass.glassIconShadow
import senada.app.loadArtworkAccent
import senada.app.minTouchTarget
import senada.app.nowplaying.PlaySource
import senada.app.nowplaying.PlaySourceState
import senada.app.nowplaying.label
import senada.app.playbackTime
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.liquid.LiquidState
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.playback.PlaybackController
import senada.resources.Res
import senada.resources.action_pause
import senada.resources.action_play
import senada.resources.home_continue_from
import senada.resources.home_continue_label
import senada.resources.home_hero_welcome_reason
import senada.resources.home_hero_welcome_title
import senada.resources.offline_find_songs

private const val GLOW_SAMPLE_PX = 12

/** How far the cover glow reaches below the card, behind the next section, so it melts into the page. */
internal const val LANJUTKAN_GLOW_OVERFLOW_DP = 160

/** Page-colour alpha down the cover glow, eased so the glow fades into the page instead of ending on a line. */
internal fun lanjutkanGlowFadeStops(): List<Pair<Float, Float>> = listOf(
    0f to 0.18f,
    0.3f to 0.3f,
    0.5f to 0.48f,
    0.65f to 0.64f,
    0.78f to 0.8f,
    0.9f to 0.93f,
    1f to 1f,
)

private fun Modifier.extendBelow(extra: Dp): Modifier = layout { measurable, constraints ->
    val height = constraints.maxHeight + extra.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}
private const val ACCENT_ARTWORK_PX = 96
private val LanjutkanHorizontalPadding = 20.dp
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

/** Bagian Lanjutkan paling atas di Beranda: piringan hitam + sampul, kontrol putar kaca, dan latar cahaya. */
@Composable
internal fun LanjutkanCard(
    state: LanjutkanState,
    accent: Color?,
    hidden: FlightHidden,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    onSearch: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
    modifier: Modifier = Modifier,
    covered: Boolean = false,
) {
    val artworkUrl = (state as? LanjutkanState.Resume)?.track?.artworkUrl
    val resolvedAccent = rememberResolvedLanjutkanAccent(artworkUrl, accent)
    val look = LocalSenadaLook.current
    val cardLiquidState = if (look.glass) rememberLiquidState() else null
    val density = LocalDensity.current
    val topPadding = maxOf(with(density) { WindowInsets.safeDrawing.getTop(this).toDp() } + 14.dp, 50.dp)
    Box(modifier = modifier.fillMaxWidth()) {
        LanjutkanCoverGlow(
            artworkUrl = artworkUrl,
            liquidState = cardLiquidState,
            modifier = Modifier.matchParentSize().extendBelow(LANJUTKAN_GLOW_OVERFLOW_DP.dp),
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = topPadding, start = LanjutkanHorizontalPadding, end = LanjutkanHorizontalPadding, bottom = 12.dp),
        ) {
            LanjutkanCardBody(
                state = state,
                accent = resolvedAccent,
                sleeveSize = lanjutkanSleeveSize(maxWidth),
                wide = lanjutkanWide(maxWidth),
                motionEnabled = look.animationScale > 0f,
                covered = covered,
                hidden = hidden,
                cardLiquidState = cardLiquidState,
                onPlayPause = onPlayPause,
                onOpen = onOpen,
                onSearch = onSearch,
                onSourceBounds = onSourceBounds,
            )
        }
    }
}

@Composable
private fun LanjutkanCardBody(
    state: LanjutkanState,
    accent: Color?,
    sleeveSize: Dp,
    wide: Boolean,
    motionEnabled: Boolean,
    covered: Boolean,
    hidden: FlightHidden,
    cardLiquidState: LiquidState?,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    onSearch: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
) {
    when (state) {
        is LanjutkanState.Resume -> LanjutkanResumeContent(
            state = state,
            accent = accent,
            sleeveSize = sleeveSize,
            wide = wide,
            spinning = vinylSpins(state.playing, motionEnabled, covered),
            hidden = hidden,
            cardLiquidState = cardLiquidState,
            onPlayPause = onPlayPause,
            onOpen = onOpen,
            onSourceBounds = onSourceBounds,
        )
        LanjutkanState.Welcome -> LanjutkanWelcomeContent(
            sleeveSize = sleeveSize,
            wide = wide,
            cardLiquidState = cardLiquidState,
            onSearch = onSearch,
        )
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

@Composable
private fun LanjutkanCoverGlow(
    artworkUrl: String?,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    val background = MaterialTheme.colorScheme.background
    val fadeBrush = remember(background) {
        Brush.verticalGradient(
            *lanjutkanGlowFadeStops().map { (at, alpha) -> at to background.copy(alpha = alpha) }.toTypedArray(),
        )
    }
    Box(
        modifier = modifier
            .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)
            .background(background),
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            val request = remember(context, artworkUrl) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(GLOW_SAMPLE_PX)
                    .precision(Precision.EXACT)
                    .scale(Scale.FILL)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f },
            )
        }
        Box(Modifier.fillMaxSize().background(fadeBrush))
    }
}

@Composable
private fun LanjutkanSectionLabel() {
    Text(
        text = appString(Res.string.home_continue_label),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
        ),
        color = Color.White.copy(alpha = 0.75f),
    )
}

@Composable
private fun LanjutkanResumeContent(
    state: LanjutkanState.Resume,
    accent: Color?,
    sleeveSize: Dp,
    wide: Boolean,
    spinning: Boolean,
    hidden: FlightHidden,
    cardLiquidState: LiquidState?,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
) {
    val sleeve: @Composable () -> Unit = {
        VinylSleeve(state.track.artworkUrl, accent, sleeveSize, spinning, hidden, onOpen, onSourceBounds)
    }
    if (wide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sleeve()
            Column(modifier = Modifier.weight(1f)) {
                LanjutkanSectionLabel()
                Spacer(Modifier.height(6.dp))
                LanjutkanDetails(state, cardLiquidState, onPlayPause, Modifier.fillMaxWidth())
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            LanjutkanSectionLabel()
            Spacer(Modifier.height(12.dp))
            sleeve()
            Spacer(Modifier.height(16.dp))
            LanjutkanDetails(state, cardLiquidState, onPlayPause, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LanjutkanDetails(
    state: LanjutkanState.Resume,
    cardLiquidState: LiquidState?,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fromLabel = lanjutkanSourceLabel(state.source, LocalAppLanguage.current)
    val subtitle = lanjutkanSubtitle(state.track, fromLabel)
    Column(modifier = modifier) {
        Text(
            text = state.track.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = Color.White.copy(alpha = 0.70f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LanjutkanProgress(state = state, modifier = Modifier.weight(1f))
            LanjutkanPlayPauseButton(state.playing, cardLiquidState, onPlayPause)
        }
    }
}

@Composable
private fun LanjutkanPlayPauseButton(
    playing: Boolean,
    cardLiquidState: LiquidState?,
    onPlayPause: () -> Unit,
) {
    val playPauseLabel = appString(if (playing) Res.string.action_pause else Res.string.action_play)
    val playPauseIcon = if (playing) SenadaIcons.Pause else SenadaIcons.Play
    CompositionLocalProvider(LocalLiquidState provides cardLiquidState) {
        GlassIconButton(onClick = onPlayPause, contentDescription = playPauseLabel, size = 60.dp) {
            Icon(
                imageVector = playPauseIcon,
                contentDescription = null,
                modifier = Modifier.size(24.dp).glassIconShadow(playPauseIcon),
            )
        }
    }
}

@Composable
private fun LanjutkanProgress(
    state: LanjutkanState.Resume,
    modifier: Modifier = Modifier,
) {
    val fraction = state.fraction
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.22f))
                .drawBehind {
                    val fillWidth = size.width * fraction
                    if (fillWidth > 0f) {
                        val radius = size.height / 2f
                        drawRoundRect(
                            color = Color.White,
                            size = Size(fillWidth, size.height),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    }
                },
        )
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LanjutkanTimeLabel(state.positionMs)
            state.durationMs?.takeIf { it > 0L }?.let { LanjutkanTimeLabel(it) }
        }
    }
}

@Composable
private fun LanjutkanTimeLabel(timeMs: Long) {
    Text(
        text = playbackTime(timeMs),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
        color = Color.White.copy(alpha = 0.70f),
    )
}

@Composable
private fun LanjutkanWelcomeContent(
    sleeveSize: Dp,
    wide: Boolean,
    cardLiquidState: LiquidState?,
    onSearch: () -> Unit,
) {
    val discSize = sleeveSize * 0.86f
    val disc: @Composable () -> Unit = {
        VinylDisc(accent = null, spinning = false, modifier = Modifier.size(discSize))
    }
    if (wide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            disc()
            LanjutkanWelcomeBody(cardLiquidState, onSearch, Modifier.weight(1f))
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            disc()
            Spacer(Modifier.height(16.dp))
            LanjutkanWelcomeBody(cardLiquidState, onSearch, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LanjutkanWelcomeBody(
    cardLiquidState: LiquidState?,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = appString(Res.string.home_hero_welcome_reason),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
            ),
            color = Color.White.copy(alpha = 0.75f),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = appString(Res.string.home_hero_welcome_title),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 26.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            color = Color.White,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(14.dp))
        CompositionLocalProvider(LocalLiquidState provides cardLiquidState) {
            WelcomeSearchPill(onClick = onSearch)
        }
    }
}

@Composable
private fun WelcomeSearchPill(onClick: () -> Unit) {
    val label = appString(Res.string.offline_find_songs)
    val pillShape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .minTouchTarget()
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(shape = pillShape) {
            Row(
                modifier = Modifier.heightIn(min = 38.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    SenadaIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).glassIconShadow(SenadaIcons.Search),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = LocalTextStyle.current.shadow,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

internal fun lanjutkanSourceLabel(source: PlaySource?, language: AppLanguage): String? = when (source) {
    is PlaySource.Playlist -> AppStrings.get(Res.string.home_continue_from, language, source.name)
    is PlaySource.Artist -> AppStrings.get(Res.string.home_continue_from, language, source.name)
    is PlaySource.Album -> AppStrings.get(Res.string.home_continue_from, language, source.title)
    null -> null
    else -> source.label(language)?.replaceFirstChar { it.lowercaseChar() }
}
