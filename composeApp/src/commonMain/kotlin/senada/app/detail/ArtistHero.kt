package senada.app.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.glass.LocalLiquidState
import senada.app.shell.LocalDetailHeroAnchor
import senada.app.shell.SenadaIcons
import senada.app.tabs.artistFollowControlState
import senada.app.tabs.rememberResolvedLanjutkanAccent
import senada.app.theme.LocalSenadaLook
import senada.liquid.LiquidState
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.resources.Res
import senada.resources.action_back
import senada.resources.catalog_artist_play_top_a11y
import senada.resources.catalog_artist_shuffle_top_a11y
import senada.resources.profile_back_to

private const val LARGE_FONT_SCALE = 1.5f
private val ARTIST_TOP_EDGE_PADDING = 12.dp
private val ARTIST_TOP_BAR_CLEARANCE = 56.dp
private val ARTIST_PLAY_BUTTON_SIZE = 56.dp
private val ARTIST_SHUFFLE_BUTTON_SIZE = 40.dp
private val ARTIST_FOLLOW_PILL_HEIGHT = 40.dp

@Composable
internal fun ArtistHero(
    name: String,
    monthlyListeners: String?,
    artworkUrl: String?,
    placeholderUrl: String?,
    canPlay: Boolean,
    followed: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onToggleFollow: () -> Unit,
    onBack: () -> Unit,
    backLabel: String? = null,
) {
    val heroLiquid = if (LocalSenadaLook.current.glass) rememberLiquidState() else null
    val accent = rememberResolvedLanjutkanAccent(artworkUrl ?: placeholderUrl, null)
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    val safeHorizontal = rememberHeroSafeHorizontal()
    val bleed = heroBleedPadding(safeHorizontal.start, safeHorizontal.end)
    val anchor = LocalDetailHeroAnchor.current
    val tracker = remember { HeroTitleTracker() }
    SideEffect { anchor?.let { if (it.title != name) it.title = name } }
    DisposableEffect(anchor) { onDispose { anchor?.reset() } }

    Column(
        modifier = Modifier
            .heroBleed(bleed.start, bleed.end)
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                tracker.hero = coords
                tracker.sync(anchor)
            },
    ) {
        ArtistHeroTopSection(
            name, monthlyListeners, artworkUrl, placeholderUrl, accent, canPlay, largeFont, safeHorizontal, heroLiquid, onPlay, onBack, backLabel,
        ) { coords ->
            tracker.title = coords
            tracker.sync(anchor)
        }
        Spacer(Modifier.height(14.dp))
        ArtistHeroActionRow(name, canPlay, followed, largeFont, safeHorizontal, heroLiquid, onPlay, onShuffle, onToggleFollow)
    }
}

@Composable
private fun ArtistHeroTopSection(
    name: String,
    monthlyListeners: String?,
    artworkUrl: String?,
    placeholderUrl: String?,
    accent: Color?,
    canPlay: Boolean,
    largeFont: Boolean,
    safeHorizontal: HeroBleedPadding,
    heroLiquid: LiquidState?,
    onPlay: () -> Unit,
    onBack: () -> Unit,
    backLabel: String?,
    onTitlePositioned: (LayoutCoordinates) -> Unit,
) {
    val statusTop = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val topPadding = statusTop + 6.dp
    val backDescription = if (backLabel != null) appString(Res.string.profile_back_to, backLabel) else appString(Res.string.action_back)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val screenHeight = rememberScreenHeightDp(maxWidth)
        val wide = heroIsWide(maxWidth, screenHeight)
        val heroHeight = artistHeroHeight(maxWidth, screenHeight)
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
            HeroBackdrop(
                artworkUrl, placeholderUrl, SenadaIcons.Person, heroHeight, wide, accent,
                imageAlignment = Alignment.TopCenter, liquidState = heroLiquid,
            )
            CompositionLocalProvider(LocalLiquidState provides heroLiquid) {
                HeroGlassCircle(
                    icon = SenadaIcons.ChevronLeft,
                    contentDescription = backDescription,
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = topPadding, start = safeHorizontal.start + ARTIST_TOP_EDGE_PADDING),
                )
            }
            ArtistHeroIdentityBar(
                name, monthlyListeners, !largeFont, canPlay, safeHorizontal, heroLiquid, onPlay, onTitlePositioned,
                topClearance = topPadding + ARTIST_TOP_BAR_CLEARANCE,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun ArtistHeroIdentityBar(
    name: String,
    monthlyListeners: String?,
    showInlinePlay: Boolean,
    canPlay: Boolean,
    safeHorizontal: HeroBleedPadding,
    heroLiquid: LiquidState?,
    onPlay: () -> Unit,
    onTitlePositioned: (LayoutCoordinates) -> Unit,
    topClearance: Dp,
    modifier: Modifier = Modifier,
) {
    val playTopDesc = appString(Res.string.catalog_artist_play_top_a11y, name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                top = topClearance,
                start = safeHorizontal.start + DetailPagePadding,
                end = safeHorizontal.end + DetailPagePadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.onGloballyPositioned(onTitlePositioned).semantics { heading() },
            )
            monthlyListeners?.takeIf { it.isNotBlank() }?.let { listeners ->
                Text(
                    text = listeners,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showInlinePlay) {
            CompositionLocalProvider(LocalLiquidState provides heroLiquid) {
                HeroGlassCircle(SenadaIcons.Play, playTopDesc, onPlay, size = ARTIST_PLAY_BUTTON_SIZE, enabled = canPlay)
            }
        }
    }
}

@Composable
private fun ArtistHeroActionRow(
    name: String,
    canPlay: Boolean,
    followed: Boolean,
    largeFont: Boolean,
    safeHorizontal: HeroBleedPadding,
    heroLiquid: LiquidState?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    val followControl = artistFollowControlState(name, followed, LocalAppLanguage.current)
    val playTopDesc = appString(Res.string.catalog_artist_play_top_a11y, name)
    val shuffleTopDesc = appString(Res.string.catalog_artist_shuffle_top_a11y, name)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = safeHorizontal.start + DetailPagePadding,
                end = safeHorizontal.end + DetailPagePadding,
            ),
    ) {
        if (heroLiquid != null) {
            Box(Modifier.matchParentSize().liquefiable(heroLiquid).background(background))
        }
        CompositionLocalProvider(LocalLiquidState provides heroLiquid) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroGlassPill(
                    text = followControl.label,
                    icon = if (followControl.followed) SenadaIcons.Check else null,
                    contentDescription = followControl.accessibilityLabel,
                    onClick = onToggleFollow,
                    height = ARTIST_FOLLOW_PILL_HEIGHT,
                    stateDescription = followControl.stateLabel,
                    modifier = Modifier.weight(1f, fill = false),
                )
                HeroGlassCircle(
                    icon = SenadaIcons.Shuffle,
                    contentDescription = shuffleTopDesc,
                    onClick = onShuffle,
                    size = ARTIST_SHUFFLE_BUTTON_SIZE,
                    enabled = canPlay,
                )
                if (largeFont) {
                    Spacer(Modifier.weight(1f))
                    HeroGlassCircle(
                        icon = SenadaIcons.Play,
                        contentDescription = playTopDesc,
                        onClick = onPlay,
                        size = ARTIST_PLAY_BUTTON_SIZE,
                        enabled = canPlay,
                    )
                }
            }
        }
    }
}
