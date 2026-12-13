package senada.app.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import senada.app.CollectionCover
import senada.app.CollectionDownloadController
import senada.app.CollectionDownloadDialogs
import senada.app.CollectionDownloadIconButton
import senada.app.CollectionDownloadStatusCard
import senada.app.CollectionMenuAction
import senada.app.CollectionMenuItem
import senada.app.CollectionMenuSheet
import senada.app.CollectionMeta
import senada.app.accessibleAccent
import senada.app.appString
import senada.app.glass.LocalLiquidState
import senada.app.routeCollectionMenuAction
import senada.app.shell.DetailHeroAnchor
import senada.app.shell.LocalDetailHeroAnchor
import senada.app.shell.SenadaIcons
import senada.app.tabs.rememberResolvedLanjutkanAccent
import senada.app.theme.LocalSenadaLook
import senada.liquid.LiquidState
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.resources.Res
import senada.resources.a11y_open_artist_named
import senada.resources.a11y_open_menu_named
import senada.resources.a11y_pause_track
import senada.resources.a11y_play_track
import senada.resources.a11y_shuffle_play
import senada.resources.action_back
import senada.resources.action_pause
import senada.resources.action_play
import senada.resources.action_shuffle
import senada.resources.profile_back_to

private val TOP_BUTTON_EDGE_PADDING = 12.dp
private val TOP_BUTTON_BAR_CLEARANCE = 56.dp

internal data class CoverHeroModel(
    val title: String,
    val nameLine: String? = null,
    val nameIsAccent: Boolean = false,
    val detail: CollectionMeta?,
    val artworkUrl: String?,
    val placeholderUrl: String? = null,
    val fallbackIcon: ImageVector,
    val favoritesTint: Color? = null,
    val menuItems: List<CollectionMenuItem>,
    val canPlay: Boolean,
    val isPlaying: Boolean = false,
)

internal class HeroTitleTracker {
    var hero: LayoutCoordinates? = null
    var title: LayoutCoordinates? = null

    fun sync(anchor: DetailHeroAnchor?) {
        val h = hero ?: return
        val t = title ?: return
        if (!h.isAttached || !t.isAttached) return
        val bottomPx = h.localPositionOf(t, Offset(0f, t.size.height.toFloat())).y.roundToInt()
        if (bottomPx > 0 && anchor != null && anchor.titleBottomPx != bottomPx) {
            anchor.titleBottomPx = bottomPx
        }
    }
}

@Composable
internal fun rememberScreenHeightDp(fallbackWidth: Dp): Dp {
    val density = LocalDensity.current
    val heightPx = LocalWindowInfo.current.containerSize.height
    return if (heightPx > 0) with(density) { heightPx.toDp() } else fallbackWidth * 2f
}

@Composable
internal fun CoverHero(
    model: CoverHeroModel,
    onMenuAction: (CollectionMenuAction) -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onBack: (() -> Unit)?,
    download: CollectionDownloadController?,
    onNameClick: (() -> Unit)? = null,
    backLabel: String? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val heroLiquid = if (LocalSenadaLook.current.glass) rememberLiquidState() else null
    val accent = rememberResolvedLanjutkanAccent(model.artworkUrl ?: model.placeholderUrl, null)
        ?: model.favoritesTint
    val safeHorizontal = rememberHeroSafeHorizontal()
    val bleed = heroBleedPadding(safeHorizontal.start, safeHorizontal.end)
    val anchor = LocalDetailHeroAnchor.current
    val tracker = remember { HeroTitleTracker() }
    var menuOpen by remember { mutableStateOf(false) }
    SideEffect { anchor?.let { if (it.title != model.title) it.title = model.title } }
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
        CoverHeroTopSection(
            model, accent, heroLiquid, safeHorizontal, onBack, backLabel, download, { menuOpen = true }, onNameClick,
        ) { coords ->
            tracker.title = coords
            tracker.sync(anchor)
        }
        Spacer(Modifier.height(16.dp))
        CoverHeroLowerSection(model, heroLiquid, safeHorizontal, onPlay, onShuffle, download, below)
    }
    CoverHeroOverlays(model, menuOpen, { menuOpen = false }, download, onMenuAction)
}

@Composable
private fun CoverHeroOverlays(
    model: CoverHeroModel,
    menuOpen: Boolean,
    onDismissMenu: () -> Unit,
    download: CollectionDownloadController?,
    onMenuAction: (CollectionMenuAction) -> Unit,
) {
    if (menuOpen) {
        CollectionMenuSheet(
            title = model.title,
            subtitle = model.detail?.display,
            cover = CollectionCover(
                artworkUrl = model.artworkUrl ?: model.placeholderUrl,
                fallbackIcon = model.fallbackIcon,
                containerColor = model.favoritesTint?.copy(alpha = 0.25f),
            ),
            menuItems = model.menuItems,
            onDismiss = onDismissMenu,
            onAction = { action -> routeCollectionMenuAction(action, download, onMenuAction) },
        )
    }
    download?.let { CollectionDownloadDialogs(title = model.title, controller = it) }
}

@Composable
private fun CoverHeroTopSection(
    model: CoverHeroModel,
    accent: Color?,
    heroLiquid: LiquidState?,
    safeHorizontal: HeroBleedPadding,
    onBack: (() -> Unit)?,
    backLabel: String?,
    download: CollectionDownloadController?,
    onOpenMenu: () -> Unit,
    onNameClick: (() -> Unit)?,
    onTitlePositioned: (LayoutCoordinates) -> Unit,
) {
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val topButtonPadding = if (model.favoritesTint != null) TOP_BUTTON_EDGE_PADDING else statusTop + 6.dp

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val screenHeight = rememberScreenHeightDp(maxWidth)
        val wide = heroIsWide(maxWidth, screenHeight)
        val heroHeight = if (model.favoritesTint != null) {
            favoritesHeroHeight(maxWidth)
        } else {
            coverHeroHeight(maxWidth, screenHeight)
        }
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = heroHeight)) {
            HeroBackdrop(
                artworkUrl = model.artworkUrl,
                placeholderUrl = model.placeholderUrl,
                fallbackIcon = model.fallbackIcon,
                height = heroHeight,
                wide = wide,
                accent = accent,
                tint = model.favoritesTint,
                liquidState = heroLiquid,
            )
            CoverHeroTopButtons(
                title = model.title,
                topPadding = topButtonPadding,
                safeHorizontal = safeHorizontal,
                heroLiquid = heroLiquid,
                onBack = onBack,
                backLabel = backLabel,
                download = download,
                hasMenu = model.menuItems.isNotEmpty(),
                onOpenMenu = onOpenMenu,
            )
            CoverHeroTextBlock(
                model = model,
                accent = accent,
                onNameClick = onNameClick,
                onTitlePositioned = onTitlePositioned,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        top = topButtonPadding + TOP_BUTTON_BAR_CLEARANCE,
                        start = safeHorizontal.start + DetailPagePadding,
                        end = safeHorizontal.end + DetailPagePadding,
                    ),
            )
        }
    }
}

@Composable
private fun CoverHeroTopButtons(
    title: String,
    topPadding: Dp,
    safeHorizontal: HeroBleedPadding,
    heroLiquid: LiquidState?,
    onBack: (() -> Unit)?,
    backLabel: String?,
    download: CollectionDownloadController?,
    hasMenu: Boolean,
    onOpenMenu: () -> Unit,
) {
    val backDescription = if (backLabel != null) {
        appString(Res.string.profile_back_to, backLabel)
    } else {
        appString(Res.string.action_back)
    }
    val openMenuDesc = appString(Res.string.a11y_open_menu_named, title)
    CompositionLocalProvider(LocalLiquidState provides heroLiquid) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = topPadding,
                    start = safeHorizontal.start + TOP_BUTTON_EDGE_PADDING,
                    end = safeHorizontal.end + TOP_BUTTON_EDGE_PADDING,
                ),
        ) {
            if (onBack != null) {
                HeroGlassCircle(
                    icon = SenadaIcons.ChevronLeft,
                    contentDescription = backDescription,
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                download?.let {
                    CollectionDownloadIconButton(title = title, controller = it)
                }
                if (hasMenu) {
                    HeroGlassCircle(
                        icon = SenadaIcons.More,
                        contentDescription = openMenuDesc,
                        onClick = onOpenMenu,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoverHeroTextBlock(
    model: CoverHeroModel,
    accent: Color?,
    onNameClick: (() -> Unit)?,
    onTitlePositioned: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = MaterialTheme.colorScheme.background
    val nameLine = model.nameLine?.trim()?.takeIf { it.isNotEmpty() }
    val nameColor = when {
        model.nameIsAccent -> accent?.let { accessibleAccent(it, background) } ?: Color.White.copy(alpha = 0.80f)
        else -> Color.White.copy(alpha = 0.70f)
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = model.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned(onTitlePositioned)
                .semantics { heading() },
        )
        if (nameLine != null) {
            CoverHeroNameLine(nameLine = nameLine, color = nameColor, onClick = onNameClick)
        }
        val detail = model.detail
        if (detail != null && detail.display.isNotEmpty()) {
            Text(
                text = detail.display,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { contentDescription = detail.spoken },
            )
        }
    }
}

@Composable
private fun CoverHeroNameLine(
    nameLine: String,
    color: Color,
    onClick: (() -> Unit)?,
) {
    val openArtistDesc = if (onClick != null) appString(Res.string.a11y_open_artist_named, nameLine) else null
    val clickModifier = if (onClick != null && openArtistDesc != null) {
        Modifier
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = openArtistDesc
            }
            .padding(horizontal = 12.dp, vertical = 4.dp)
    } else {
        Modifier
    }
    Text(
        text = nameLine,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = clickModifier,
    )
}

@Composable
private fun CoverHeroLowerSection(
    model: CoverHeroModel,
    heroLiquid: LiquidState?,
    safeHorizontal: HeroBleedPadding,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    download: CollectionDownloadController?,
    below: (@Composable ColumnScope.() -> Unit)?,
) {
    val background = MaterialTheme.colorScheme.background
    val playText = appString(if (model.isPlaying) Res.string.action_pause else Res.string.action_play)
    val playDesc = appString(if (model.isPlaying) Res.string.a11y_pause_track else Res.string.a11y_play_track, model.title)
    val shuffleText = appString(Res.string.action_shuffle)
    val shuffleDesc = appString(Res.string.a11y_shuffle_play, model.title)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = safeHorizontal.start + DetailPagePadding,
                end = safeHorizontal.end + DetailPagePadding,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (heroLiquid != null) {
                Box(Modifier.matchParentSize().liquefiable(heroLiquid).background(background))
            }
            CompositionLocalProvider(LocalLiquidState provides heroLiquid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroGlassPill(
                        text = playText,
                        icon = if (model.isPlaying) SenadaIcons.Pause else SenadaIcons.Play,
                        contentDescription = playDesc,
                        onClick = onPlay,
                        enabled = model.canPlay,
                        fillWidth = true,
                        modifier = Modifier.weight(1f),
                    )
                    HeroGlassPill(
                        text = shuffleText,
                        icon = SenadaIcons.Shuffle,
                        contentDescription = shuffleDesc,
                        onClick = onShuffle,
                        enabled = model.canPlay,
                        fillWidth = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        download?.let { CollectionDownloadStatusCard(it) }
        below?.invoke(this)
    }
}
