package senada.app.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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

@Composable
internal fun dockRowHeight(): Dp {
    val typography = MaterialTheme.typography
    return with(LocalDensity.current) {
        maxOf(DockMinimumSize, typography.titleSmall.lineHeight.toDp() + typography.bodySmall.lineHeight.toDp() + 8.dp)
    }
}

internal class DockScrollState {
    var compact by mutableStateOf(false)
        private set
    private var travel = 0f

    /** Positive travel moves toward later items. Count movement consumed by the list. */
    fun onScroll(deltaDp: Float, atStart: Boolean) {
        if (atStart) {
            expand()
            return
        }
        travel = (travel + if (compact) -deltaDp else deltaDp).coerceAtLeast(0f)
        if (travel >= 28f) {
            compact = !compact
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
) {
    val look = LocalSenadaLook.current
    val progress = animateFloatAsState(
        targetValue = if (dock.compact) 1f else 0f,
        animationSpec = look.tweenOrSnap(300),
        label = "Bottom dock",
    )
    val compactTabs by remember(progress) { derivedStateOf { progress.value >= 0.24f } }
    val compactPlayer by remember(progress) { derivedStateOf { progress.value >= 0.10f } }

    Layout(
        modifier = Modifier.widthIn(max = DockMaxWidth).fillMaxWidth().selectableGroup(),
        content = {
            FloatingNavBar(current, onSelect, profileName, profilePhoto, compactTabs, dock::expand)
            DockSearchButton(current == AppDestination.Search) { onSelect(AppDestination.Search) }
            Box { if (showMiniPlayer) miniPlayer(compactPlayer) }
        },
    ) { (tabs, search, player), constraints ->
        val width = constraints.maxWidth
        val rowHeightPx = rowHeight.roundToPx()
        val gap = minOf(DockRowGap.roundToPx(), width / 8)
        val minTarget = DockMinimumTouchTarget.roundToPx()
        val tabsMinWidth = 3 * minTarget + 2 * DockControlInset.roundToPx()
        val buttonWidth = minOf(
            DockMinimumSize.roundToPx(),
            (width - 2 * gap) / 3,
            (width - gap - tabsMinWidth).coerceAtLeast(minTarget),
        )
        val expandedTabsWidth = width - buttonWidth - gap
        val inlinePlayer = showMiniPlayer && width - 2 * (buttonWidth + gap) >= MinimumInlinePlayerWidth.roundToPx()
        val compactTabsX = if (inlinePlayer) 0 else (width - 2 * buttonWidth - gap) / 2
        val expandedSearchX = width - buttonWidth
        val compactSearchX = if (inlinePlayer) expandedSearchX else compactTabsX + buttonWidth + gap

        // Make room horizontally before dropping the player between the two buttons.
        val narrow = (progress.value * 2f).coerceIn(0f, 1f)
        val lower = (progress.value * 2f - 1f).coerceIn(0f, 1f)
        val playerX = if (inlinePlayer) lerp(0, buttonWidth + gap, narrow) else 0
        val stackedHeight = if (showMiniPlayer) rowHeightPx + gap else 0
        val tabsY = if (inlinePlayer) lerp(stackedHeight, 0, lower) else stackedHeight
        val tabsWidth = lerp(expandedTabsWidth, buttonWidth, narrow)
        val tabsHeight = lerp(rowHeightPx, buttonWidth, narrow)
        val tabsPlaceable = tabs.measure(Constraints.fixed(tabsWidth, tabsHeight))
        val searchPlaceable = search.measure(Constraints.fixed(buttonWidth, buttonWidth))
        val playerPlaceable = player.measure(Constraints.fixed(width - 2 * playerX, rowHeightPx))

        layout(width, constraints.constrainHeight(tabsY + rowHeightPx)) {
            if (showMiniPlayer) playerPlaceable.placeRelative(playerX, 0)
            tabsPlaceable.placeRelative(lerp(0, compactTabsX, narrow), tabsY + (rowHeightPx - tabsHeight) / 2)
            searchPlaceable.placeRelative(lerp(expandedSearchX, compactSearchX, narrow), tabsY + (rowHeightPx - buttonWidth) / 2)
        }
    }
}
