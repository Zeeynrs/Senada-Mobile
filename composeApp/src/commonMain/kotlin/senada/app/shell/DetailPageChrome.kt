package senada.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.appString
import senada.app.detail.detailTitleBarVisible
import senada.app.detail.glassFocusOverlay
import senada.app.glass.GlassKind
import senada.app.glass.GlassPanel
import senada.app.glass.LocalLiquidState
import senada.app.glass.glassIconShadow
import senada.app.tabs.LibraryFilter
import senada.app.theme.LocalSenadaLook
import senada.library.Playlist
import senada.library.PlaylistSummary
import senada.liquid.liquefiable
import senada.resources.Res
import senada.resources.action_back
import senada.resources.playlist_back_all
import senada.resources.profile_back_to

private const val STATUS_SCRIM_ALPHA = 0.35f
private const val TITLE_BAR_SCRIM_ALPHA = 0.92f
private const val TITLE_BAR_FADE_MS = 180
private val STATUS_SCRIM_EXTRA = 24.dp
private val TITLE_BAR_HOLD_BELOW_STATUS = 56.dp
private val TITLE_BAR_SCRIM_FADE = 24.dp
private val TITLE_BAR_TOP_OFFSET = 6.dp
private val TITLE_BAR_EDGE_PADDING = 12.dp
private val TITLE_BAR_BUTTON_SIZE = 44.dp
private val TITLE_BAR_TOUCH_SIZE = 48.dp

internal fun detailTitleBarScrimHeight(statusTop: Dp): Dp =
    statusTop.coerceAtLeast(0.dp) + TITLE_BAR_HOLD_BELOW_STATUS + TITLE_BAR_SCRIM_FADE

internal fun detailTitleBarScrimStops(statusTop: Dp): List<Pair<Float, Float>> {
    val safeTop = statusTop.coerceAtLeast(0.dp)
    val hold = safeTop + TITLE_BAR_HOLD_BELOW_STATUS
    val total = hold + TITLE_BAR_SCRIM_FADE
    val holdFraction = (hold / total).coerceIn(0f, 1f)
    return listOf(
        0f to TITLE_BAR_SCRIM_ALPHA,
        holdFraction to TITLE_BAR_SCRIM_ALPHA,
        1f to 0f,
    )
}

internal enum class DetailPageKind {
    None,
    Catalog,
    LibraryPlaylist,
    Favorites,
}

internal fun detailPageKind(
    destination: AppDestination,
    catalogRoute: CatalogRoute?,
    openedPlaylistId: String?,
    librarySection: LibraryFilter,
    playlistLoaded: Boolean = true,
): DetailPageKind = when {
    catalogRoute is CatalogRoute.Artist ||
        catalogRoute is CatalogRoute.Album ||
        catalogRoute is CatalogRoute.Playlist ||
        catalogRoute is CatalogRoute.DailyMix -> DetailPageKind.Catalog
    catalogRoute != null -> DetailPageKind.None
    destination == AppDestination.Library && openedPlaylistId != null && playlistLoaded -> DetailPageKind.LibraryPlaylist
    destination == AppDestination.Library && openedPlaylistId != null -> DetailPageKind.None
    destination == AppDestination.Library && librarySection == LibraryFilter.Favorites -> DetailPageKind.Favorites
    else -> DetailPageKind.None
}

internal val DetailPageKind.edgeToEdge: Boolean
    get() = this == DetailPageKind.Catalog || this == DetailPageKind.LibraryPlaylist

@Stable
internal class DetailHeroAnchor {
    var titleBottomPx by mutableIntStateOf(0)
    var title by mutableStateOf<String?>(null)

    fun reset() {
        titleBottomPx = 0
        title = null
    }
}

internal val LocalDetailHeroAnchor = staticCompositionLocalOf<DetailHeroAnchor?> { null }

@Composable
internal fun rememberDetailTitleBarVisible(
    detailKind: DetailPageKind,
    listState: LazyListState,
    heroAnchor: DetailHeroAnchor,
    safeTop: Dp,
): State<Boolean> {
    val barBottomPx = with(LocalDensity.current) { (safeTop + 56.dp).roundToPx() }
    return remember(detailKind, listState, heroAnchor, barBottomPx) {
        derivedStateOf {
            detailKind.edgeToEdge && detailTitleBarVisible(
                heroVisible = listState.firstVisibleItemIndex == 0,
                heroScrollPx = listState.firstVisibleItemScrollOffset,
                titleBottomPx = heroAnchor.titleBottomPx,
                barBottomPx = barBottomPx,
            )
        }
    }
}

internal fun detailBarTitle(
    kind: DetailPageKind,
    catalogRoute: CatalogRoute?,
    openedPlaylist: Playlist?,
    playlists: List<PlaylistSummary>,
    openedPlaylistId: String?,
    language: AppLanguage,
    heroTitle: String? = null,
): String {
    if (kind == DetailPageKind.Favorites || kind == DetailPageKind.None) return ""
    heroTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    return when (kind) {
        DetailPageKind.Catalog -> catalogRoute?.label(language).orEmpty()
        DetailPageKind.LibraryPlaylist -> openedPlaylist?.name
            ?: playlists.firstOrNull { it.id == openedPlaylistId }?.name.orEmpty()
        DetailPageKind.Favorites, DetailPageKind.None -> ""
    }
}

internal fun detailBarBackLabel(
    kind: DetailPageKind,
    navigator: AppNavigator,
    language: AppLanguage,
): String? = when (kind) {
    DetailPageKind.Catalog -> navigator.previousCatalogLabel(language)
    DetailPageKind.LibraryPlaylist -> AppStrings.get(Res.string.playlist_back_all, language)
    DetailPageKind.Favorites, DetailPageKind.None -> null
}

@Composable
internal fun BoxScope.DetailStatusScrim(visible: Boolean) {
    if (!visible) return
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val brush = remember {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = STATUS_SCRIM_ALPHA),
            1f to Color.Transparent,
        )
    }
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(statusTop + STATUS_SCRIM_EXTRA)
            .background(brush),
    )
}

@Composable
internal fun BoxScope.DetailTitleBar(
    visible: Boolean,
    title: String,
    onBack: () -> Unit,
    backLabel: String? = null,
) {
    val instant = LocalSenadaLook.current.animationScale == 0f
    AnimatedVisibility(
        visible = visible,
        enter = if (instant) EnterTransition.None else fadeIn(tween(TITLE_BAR_FADE_MS)),
        exit = if (instant) ExitTransition.None else fadeOut(tween(TITLE_BAR_FADE_MS)),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
    ) {
        val statusTop = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
        val backDescription = if (backLabel != null) {
            appString(Res.string.profile_back_to, backLabel)
        } else {
            appString(Res.string.action_back)
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            DetailTitleBarScrim(statusTop = statusTop)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(
                        top = statusTop + TITLE_BAR_TOP_OFFSET,
                        start = TITLE_BAR_EDGE_PADDING,
                        end = TITLE_BAR_EDGE_PADDING,
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailBarBackButton(contentDescription = backDescription, onClick = onBack)
                if (title.isNotBlank()) {
                    DetailBarTitlePill(title = title, modifier = Modifier.weight(1f, fill = false))
                }
            }
        }
    }
}

@Composable
private fun DetailTitleBarScrim(statusTop: Dp) {
    val background = MaterialTheme.colorScheme.background
    val liquidState = LocalLiquidState.current
    val totalHeight = detailTitleBarScrimHeight(statusTop)
    val brush = remember(background, statusTop) {
        Brush.verticalGradient(
            *detailTitleBarScrimStops(statusTop)
                .map { (at, alpha) -> at to background.copy(alpha = alpha) }
                .toTypedArray(),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeight)
            .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)
            .background(brush),
    )
}

@Composable
private fun DetailBarBackButton(contentDescription: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(TITLE_BAR_TOUCH_SIZE)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(shape = CircleShape, modifier = Modifier.size(TITLE_BAR_BUTTON_SIZE), kind = GlassKind.Lens) {
            Box(Modifier.fillMaxSize().glassFocusOverlay(focused, CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = SenadaIcons.ChevronLeft,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).glassIconShadow(SenadaIcons.ChevronLeft),
                )
            }
        }
    }
}

@Composable
private fun DetailBarTitlePill(title: String, modifier: Modifier = Modifier) {
    GlassPanel(shape = RoundedCornerShape(50), modifier = modifier, kind = GlassKind.Panel) {
        Box(
            modifier = Modifier
                .heightIn(min = TITLE_BAR_BUTTON_SIZE)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = LocalTextStyle.current.shadow,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
