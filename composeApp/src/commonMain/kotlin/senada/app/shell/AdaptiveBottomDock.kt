package senada.app.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import senada.app.theme.LocalSenadaLook

private val DockMinimumSize = 56.dp
private val DockMinimumTouchTarget = 48.dp
private val MinimumInlinePlayerWidth = 144.dp
internal val DockControlInset = 3.dp
internal val DockRowGap = 8.dp
internal val DockMaxWidth = 540.dp
private val StackedPlayerInset = 0.dp
private val StackedPlayerHeight = 48.dp

@Composable
internal fun dockRowHeight(): Dp {
    val typography = MaterialTheme.typography
    return with(LocalDensity.current) {
        maxOf(DockMinimumSize, typography.titleSmall.lineHeight.toDp() + typography.bodySmall.lineHeight.toDp() + 8.dp)
    }
}

private const val CompactTravelDp = 28f

internal class DockScrollState {
    var compact by mutableStateOf(false)
        private set
    var locked by mutableStateOf(false)
    private var travel = 0f

    /**
     * Positive travel moves toward later items. Count movement consumed by the list.
     * Once compact, the dock stays compact while scrolling back and opens only at the top of the list.
     */
    fun onScroll(deltaDp: Float, atStart: Boolean) {
        if (locked) return
        if (atStart) {
            expand()
            return
        }
        if (compact) return
        travel = (travel + deltaDp).coerceAtLeast(0f)
        if (travel >= CompactTravelDp) {
            compact = true
            finishGesture()
        }
    }

    fun finishGesture() {
        travel = 0f
    }

    fun expand() {
        compact = false
        finishGesture()
    }
}

@Composable
internal fun rememberDockScrollConnection(dock: DockScrollState, list: LazyListState): NestedScrollConnection {
    val density = LocalDensity.current.density
    return remember(dock, list, density) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atStart = !list.canScrollBackward
                if (atStart || source == NestedScrollSource.UserInput) dock.onScroll(-consumed.y / density, atStart)
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                dock.finishGesture()
                return Velocity.Zero
            }
        }
    }
}

internal data class DockPlacement(
    val tabsX: Int,
    val tabsWidth: Int,
    val tabsHeight: Int,
    val searchX: Int,
    val searchWidth: Int,
    val searchHeight: Int,
    val playerX: Int,
    val playerHeight: Int,
    val tabsY: Int,
    val totalHeight: Int,
)

internal fun computeDockPlacement(
    width: Int,
    rowHeightPx: Int,
    gap: Int,
    minTarget: Int,
    minSizePx: Int,
    controlInsetPx: Int,
    minInlinePlayerPx: Int,
    showMiniPlayer: Boolean,
    scrollProgress: Float,
    searchProgress: Float,
    stackedPlayerInsetPx: Int = 0,
    stackedPlayerHeightPx: Int = rowHeightPx,
): DockPlacement {
    val tabsMinWidth = 3 * minTarget + 2 * controlInsetPx
    val buttonWidth = minOf(minSizePx, (width - 2 * gap) / 3, (width - gap - tabsMinWidth).coerceAtLeast(minTarget))
    val expandedTabsWidth = width - buttonWidth - gap
    val inlinePlayer = showMiniPlayer && width - 2 * (buttonWidth + gap) >= minInlinePlayerPx
    val compactTabsX = if (inlinePlayer) 0 else (width - 2 * buttonWidth - gap) / 2
    val expandedSearchX = width - buttonWidth
    val compactSearchX = if (inlinePlayer) expandedSearchX else compactTabsX + buttonWidth + gap

    // Make room horizontally before dropping the player between the two buttons.
    val narrow = (scrollProgress * 2f).coerceIn(0f, 1f)
    val lower = (scrollProgress * 2f - 1f).coerceIn(0f, 1f)
    val searchT = searchProgress.coerceIn(0f, 1f)
    // Stacked above the tabs, the mini player spans the dock but is slimmer than the tab bar, like Apple Music.
    val stackedHeight = if (showMiniPlayer) stackedPlayerHeightPx + gap else 0

    val normalPlayerX = if (inlinePlayer) lerp(stackedPlayerInsetPx, buttonWidth + gap, narrow) else stackedPlayerInsetPx
    val normalPlayerHeight = if (inlinePlayer) lerp(stackedPlayerHeightPx, rowHeightPx, narrow) else stackedPlayerHeightPx
    val normalTabsY = if (inlinePlayer) lerp(stackedHeight, 0, lower) else stackedHeight
    val tabsY = lerp(normalTabsY, stackedHeight, searchT)

    return DockPlacement(
        tabsX = lerp(lerp(0, compactTabsX, narrow), 0, searchT),
        tabsWidth = lerp(lerp(expandedTabsWidth, buttonWidth, narrow), buttonWidth, searchT),
        tabsHeight = lerp(lerp(rowHeightPx, buttonWidth, narrow), buttonWidth, searchT),
        searchX = lerp(lerp(expandedSearchX, compactSearchX, narrow), buttonWidth + gap, searchT),
        searchWidth = lerp(buttonWidth, expandedTabsWidth, searchT),
        searchHeight = lerp(buttonWidth, rowHeightPx, searchT),
        playerX = lerp(normalPlayerX, stackedPlayerInsetPx, searchT),
        playerHeight = lerp(normalPlayerHeight, stackedPlayerHeightPx, searchT),
        tabsY = tabsY,
        totalHeight = tabsY + rowHeightPx,
    )
}

private data class DockMorphState(
    val progress: State<Float>,
    val searchProgress: State<Float>,
    val compactTabs: Boolean,
    val compactPlayer: Boolean,
    val showReturnTab: Boolean,
    val showSearchField: Boolean,
)

@Composable
private fun rememberDockMorphState(compact: Boolean, searchMode: Boolean): DockMorphState {
    val look = LocalSenadaLook.current
    val progress = animateFloatAsState(if (compact) 1f else 0f, look.tweenOrSnap(300), label = "Bottom dock")
    val searchProgress = animateFloatAsState(if (searchMode) 1f else 0f, look.tweenOrSnap(300), label = "Search dock")
    val compactTabs by remember(progress, searchProgress) {
        derivedStateOf { progress.value >= 0.24f || searchProgress.value >= 0.24f }
    }
    val compactPlayer by remember(progress, searchProgress) {
        derivedStateOf { progress.value >= 0.10f && searchProgress.value < 0.24f }
    }
    val showReturnTab by remember(searchMode, searchProgress) {
        derivedStateOf { searchMode || searchProgress.value >= 0.24f }
    }
    val showSearchField by remember(searchMode, searchProgress) {
        derivedStateOf { searchMode || searchProgress.value > 0.01f }
    }
    return DockMorphState(progress, searchProgress, compactTabs, compactPlayer, showReturnTab, showSearchField)
}

@Composable
internal fun AdaptiveBottomDock(
    dock: DockScrollState,
    rowHeight: Dp,
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    profileName: String,
    profilePhoto: Any?,
    showMiniPlayer: Boolean,
    miniPlayer: @Composable (compact: Boolean) -> Unit,
    searchMode: Boolean = false,
    returnTab: AppDestination = AppDestination.Home,
    onReturn: () -> Unit = {},
    searchField: @Composable (Modifier) -> Unit = {},
    floatingFilters: (@Composable () -> Unit)? = null,
) {
    val morph = rememberDockMorphState(dock.compact, searchMode)
    Column(
        modifier = Modifier.widthIn(max = DockMaxWidth).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DockRowGap),
    ) {
        if (floatingFilters != null) floatingFilters()
        // No white press highlight on the tabs, the search button or the mini player.
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            AdaptiveDockRowLayout(
                rowHeight = rowHeight,
                showMiniPlayer = showMiniPlayer,
                progress = morph.progress,
                searchProgress = morph.searchProgress,
                tabsContent = {
                    FloatingNavBar(
                        current = current,
                        onSelect = onSelect,
                        profileName = profileName,
                        profilePhoto = profilePhoto,
                        compact = morph.compactTabs,
                        compactTab = if (morph.showReturnTab) returnTab else null,
                        onCompactClick = if (morph.showReturnTab) onReturn else null,
                    )
                },
                searchContent = {
                    if (morph.showSearchField) searchField(Modifier.fillMaxSize())
                    else DockSearchButton(current == AppDestination.Search) { onSelect(AppDestination.Search) }
                },
                playerContent = { Box { if (showMiniPlayer) miniPlayer(morph.compactPlayer) } },
            )
        }
    }
}

@Composable
private fun AdaptiveDockRowLayout(
    rowHeight: Dp,
    showMiniPlayer: Boolean,
    progress: State<Float>,
    searchProgress: State<Float>,
    tabsContent: @Composable () -> Unit,
    searchContent: @Composable () -> Unit,
    playerContent: @Composable () -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        content = {
            tabsContent()
            searchContent()
            playerContent()
        },
    ) { (tabs, search, player), constraints ->
        val width = constraints.maxWidth
        val rowHeightPx = rowHeight.roundToPx()
        val p = computeDockPlacement(
            width = width,
            rowHeightPx = rowHeightPx,
            gap = minOf(DockRowGap.roundToPx(), width / 8),
            minTarget = DockMinimumTouchTarget.roundToPx(),
            minSizePx = DockMinimumSize.roundToPx(),
            controlInsetPx = DockControlInset.roundToPx(),
            minInlinePlayerPx = MinimumInlinePlayerWidth.roundToPx(),
            showMiniPlayer = showMiniPlayer,
            scrollProgress = progress.value,
            searchProgress = searchProgress.value,
            stackedPlayerInsetPx = StackedPlayerInset.roundToPx(),
            stackedPlayerHeightPx = minOf(StackedPlayerHeight.roundToPx(), rowHeightPx),
        )
        val tabsPlaceable = tabs.measure(Constraints.fixed(p.tabsWidth, p.tabsHeight))
        val searchPlaceable = search.measure(Constraints.fixed(p.searchWidth, p.searchHeight))
        val playerPlaceable = player.measure(Constraints.fixed(width - 2 * p.playerX, p.playerHeight))

        layout(width, constraints.constrainHeight(p.totalHeight)) {
            if (showMiniPlayer) playerPlaceable.placeRelative(p.playerX, 0)
            tabsPlaceable.placeRelative(p.tabsX, p.tabsY + (rowHeightPx - p.tabsHeight) / 2)
            searchPlaceable.placeRelative(p.searchX, p.tabsY + (rowHeightPx - p.searchHeight) / 2)
        }
    }
}
