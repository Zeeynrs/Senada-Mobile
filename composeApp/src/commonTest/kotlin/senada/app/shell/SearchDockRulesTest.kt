package senada.app.shell

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchDockRulesTest {
    @Test
    fun searchRootIsSearchMode() {
        assertTrue(dockSearchMode(AppDestination.Search, catalogDepth = 0))
    }

    @Test
    fun catalogPageIsNotSearchMode() {
        assertFalse(dockSearchMode(AppDestination.Search, catalogDepth = 1))
        assertFalse(dockSearchMode(AppDestination.Search, catalogDepth = 2))
    }

    @Test
    fun otherTabsAreNotSearchMode() {
        assertFalse(dockSearchMode(AppDestination.Home, catalogDepth = 0))
        assertFalse(dockSearchMode(AppDestination.Library, catalogDepth = 0))
        assertFalse(dockSearchMode(AppDestination.Profile, catalogDepth = 0))
        assertFalse(dockSearchMode(AppDestination.Home, catalogDepth = 1))
    }

    @Test
    fun returnTabFollowsPrimaryTabs() {
        assertEquals(
            AppDestination.Library,
            nextReturnTab(previous = AppDestination.Home, newDestination = AppDestination.Library),
        )
        assertEquals(
            AppDestination.Profile,
            nextReturnTab(previous = AppDestination.Library, newDestination = AppDestination.Profile),
        )
        assertEquals(
            AppDestination.Home,
            nextReturnTab(previous = AppDestination.Profile, newDestination = AppDestination.Home),
        )
    }

    @Test
    fun returnTabIgnoresNonPrimary() {
        assertEquals(
            AppDestination.Library,
            nextReturnTab(previous = AppDestination.Library, newDestination = AppDestination.Search),
        )
        assertEquals(
            AppDestination.Home,
            nextReturnTab(previous = AppDestination.Home, newDestination = AppDestination.Search),
        )
    }

    @Test
    fun searchBackGoesToReturnTabOnRoot() {
        assertEquals(
            AppDestination.Library,
            searchBackTarget(searchRoot = true, returnTab = AppDestination.Library),
        )
        assertEquals(
            AppDestination.Profile,
            searchBackTarget(searchRoot = true, returnTab = AppDestination.Profile),
        )
    }

    @Test
    fun backOutsideRootIsNull() {
        assertNull(searchBackTarget(searchRoot = false, returnTab = AppDestination.Library))
        assertNull(searchBackTarget(searchRoot = false, returnTab = AppDestination.Home))
    }

    @Test
    fun filtersFloatOnlyWithKeyboardInSearchMode() {
        assertTrue(filtersFloatAboveField(searchMode = true, imeVisible = true))
        assertFalse(filtersFloatAboveField(searchMode = true, imeVisible = false))
        assertFalse(filtersFloatAboveField(searchMode = false, imeVisible = true))
        assertFalse(filtersFloatAboveField(searchMode = false, imeVisible = false))
    }

    @Test
    fun miniPlayerHiddenWhileTyping() {
        assertTrue(searchMiniPlayerVisible(hasQueue = true, imeVisible = false))
        assertFalse(searchMiniPlayerVisible(hasQueue = true, imeVisible = true))
        assertFalse(searchMiniPlayerVisible(hasQueue = false, imeVisible = false))
        assertFalse(searchMiniPlayerVisible(hasQueue = false, imeVisible = true))
    }

    @Test
    fun searchModeOverlayKeepsDockVisibleWithKeyboardAndReservesBottomSpace() {
        val openKeyboard = bottomOverlayVisibility(
            imeVisible = true,
            profileDetail = false,
            miniPlayerVisible = true,
            searchMode = true,
        )
        assertTrue(openKeyboard.showNavBar)
        assertFalse(openKeyboard.showMiniPlayer)
        assertTrue(openKeyboard.visible)

        val closedKeyboard = bottomOverlayVisibility(
            imeVisible = false,
            profileDetail = false,
            miniPlayerVisible = true,
            searchMode = true,
        )
        assertTrue(closedKeyboard.showNavBar)
        assertTrue(closedKeyboard.showMiniPlayer)

        val openPadding = shellBottomPadding(
            imeVisible = true,
            paddingOverlay = openKeyboard,
            safeBottom = 24.dp,
            dockBottomInset = 24.dp,
            dockHeight = 56.dp,
            searchMode = true,
        )
        assertEquals(SearchImeDockGap + 56.dp + DockRowGap + FloatingFiltersHeight + 16.dp, openPadding)

        val closedWithPlayerPadding = shellBottomPadding(
            imeVisible = false,
            paddingOverlay = closedKeyboard,
            safeBottom = 24.dp,
            dockBottomInset = 24.dp,
            dockHeight = 56.dp,
            searchMode = true,
        )
        assertEquals(24.dp + 56.dp * 2 + DockRowGap + 16.dp, closedWithPlayerPadding)

        val largeFontPadding = shellBottomPadding(
            imeVisible = true,
            paddingOverlay = openKeyboard,
            safeBottom = 24.dp,
            dockBottomInset = 24.dp,
            dockHeight = 56.dp,
            searchMode = true,
            floatingFiltersHeight = 72.dp,
        )
        assertEquals(SearchImeDockGap + 56.dp + DockRowGap + 72.dp + 16.dp, largeFontPadding)
    }

    @Test
    fun leavingSearchModeResetsFocused() {
        val navigator = AppNavigator(destination = AppDestination.Library)
        val imeVisible = mutableStateOf(false)
        var clearFocusCalls = 0
        val state = ShellSearchDockState(
            navigator = navigator,
            imeVisibleState = imeVisible,
            clearFocus = { clearFocusCalls++ },
        )

        // Syncing on Library tracks returnTab and does not clear unrelated focus.
        state.syncState()
        assertEquals(AppDestination.Library, state.returnTab)
        assertEquals(0, clearFocusCalls)

        // Enter Search root and focus the search field.
        navigator.select(AppDestination.Search)
        imeVisible.value = true
        state.syncState()
        state.onFocusChange(true)
        assertTrue(state.searchMode)
        assertTrue(state.focused)

        // Open a catalog page: searchMode ends, focused resets immediately and stays false on return.
        navigator.openArtist("artist-1", "Tulus")
        assertFalse(state.searchMode)
        assertFalse(state.focused)
        state.syncState()
        assertEquals(1, clearFocusCalls)

        navigator.back()
        state.syncState()
        assertTrue(state.searchMode)
        assertFalse(state.focused)

        // Focus again, then switch to another primary tab directly.
        state.onFocusChange(true)
        assertTrue(state.focused)
        navigator.select(AppDestination.Home)
        assertFalse(state.focused)
        state.syncState()
        assertEquals(2, clearFocusCalls)

        navigator.select(AppDestination.Search)
        state.syncState()
        assertFalse(state.focused)

        // Closing the keyboard while focused in Search also resets focused and clears focus.
        state.onFocusChange(true)
        assertTrue(state.focused)
        imeVisible.value = false
        state.syncState()
        assertFalse(state.focused)
        assertEquals(3, clearFocusCalls)

        // Return button clears focus and navigates to returnTab (Home).
        state.onFocusChange(true)
        state.onReturn()
        assertFalse(state.focused)
        assertEquals(AppDestination.Home, navigator.destination)
        assertEquals(4, clearFocusCalls)

        // Measuring floating filters updates height and ignores non-positive measurements.
        assertEquals(FloatingFiltersHeight, state.floatingFiltersHeight)
        state.onFloatingFiltersHeightChange(68.dp)
        assertEquals(68.dp, state.floatingFiltersHeight)
        state.onFloatingFiltersHeightChange(0.dp)
        assertEquals(68.dp, state.floatingFiltersHeight)
    }

    @Test
    fun computeDockPlacementTableCoversSearchProgressWithAndWithoutInlinePlayer() {
        data class Case(
            val name: String,
            val width: Int,
            val showMiniPlayer: Boolean,
            val scrollProgress: Float,
            val searchProgress: Float,
            val expected: DockPlacement,
        )

        val rowHeightPx = 60
        val gap = 8
        val minTarget = 48
        val minSizePx = 56
        val controlInsetPx = 3
        val minInlinePlayerPx = 144

        fun prePrPlacement(width: Int, showMiniPlayer: Boolean, scrollProgress: Float): DockPlacement {
            val tabsMinWidth = 3 * minTarget + 2 * controlInsetPx
            val buttonWidth = minOf(minSizePx, (width - 2 * gap) / 3, (width - gap - tabsMinWidth).coerceAtLeast(minTarget))
            val expandedTabsWidth = width - buttonWidth - gap
            val inlinePlayer = showMiniPlayer && width - 2 * (buttonWidth + gap) >= minInlinePlayerPx
            val compactTabsX = if (inlinePlayer) 0 else (width - 2 * buttonWidth - gap) / 2
            val expandedSearchX = width - buttonWidth
            val compactSearchX = if (inlinePlayer) expandedSearchX else compactTabsX + buttonWidth + gap
            val narrow = (scrollProgress * 2f).coerceIn(0f, 1f)
            val lower = (scrollProgress * 2f - 1f).coerceIn(0f, 1f)
            val playerX = if (inlinePlayer) lerp(0, buttonWidth + gap, narrow) else 0
            val stackedHeight = if (showMiniPlayer) rowHeightPx + gap else 0
            val tabsY = if (inlinePlayer) lerp(stackedHeight, 0, lower) else stackedHeight
            return DockPlacement(
                tabsX = lerp(0, compactTabsX, narrow),
                tabsWidth = lerp(expandedTabsWidth, buttonWidth, narrow),
                tabsHeight = lerp(rowHeightPx, buttonWidth, narrow),
                searchX = lerp(expandedSearchX, compactSearchX, narrow),
                searchWidth = buttonWidth,
                searchHeight = buttonWidth,
                playerX = playerX,
                playerHeight = rowHeightPx,
                tabsY = tabsY,
                totalHeight = tabsY + rowHeightPx,
            )
        }

        // Inline player fits: width=400, buttonWidth=56, expandedTabsWidth=336, stackedHeight=68.
        // Without inline player: (a) showMiniPlayer=false width=400 (compactTabsX=140, stackedHeight=0),
        // (b) narrow width=250 with showMiniPlayer=true (buttonWidth=56, expandedTabsWidth=186, compactTabsX=65, stackedHeight=68).
        val cases = listOf(
            Case(
                name = "inline player, expanded scroll, search=0",
                width = 400, showMiniPlayer = true, scrollProgress = 0f, searchProgress = 0f,
                expected = prePrPlacement(width = 400, showMiniPlayer = true, scrollProgress = 0f),
            ),
            Case(
                name = "inline player, expanded scroll, search=0.5",
                width = 400, showMiniPlayer = true, scrollProgress = 0f, searchProgress = 0.5f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 196, tabsHeight = 58,
                    searchX = 204, searchWidth = 196, searchHeight = 58,
                    playerX = 0, playerHeight = 60, tabsY = 68, totalHeight = 128,
                ),
            ),
            Case(
                name = "inline player, expanded scroll, search=1",
                width = 400, showMiniPlayer = true, scrollProgress = 0f, searchProgress = 1f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 64, searchWidth = 336, searchHeight = 60,
                    playerX = 0, playerHeight = 60, tabsY = 68, totalHeight = 128,
                ),
            ),
            Case(
                name = "inline player, compact scroll, search=0",
                width = 400, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 0f,
                expected = prePrPlacement(width = 400, showMiniPlayer = true, scrollProgress = 1f),
            ),
            Case(
                name = "inline player, compact scroll, search=0.5",
                width = 400, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 0.5f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 204, searchWidth = 196, searchHeight = 58,
                    playerX = 32, playerHeight = 60, tabsY = 34, totalHeight = 94,
                ),
            ),
            Case(
                name = "inline player, compact scroll, search=1",
                width = 400, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 1f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 64, searchWidth = 336, searchHeight = 60,
                    playerX = 0, playerHeight = 60, tabsY = 68, totalHeight = 128,
                ),
            ),
            Case(
                name = "no player, expanded scroll, search=0",
                width = 400, showMiniPlayer = false, scrollProgress = 0f, searchProgress = 0f,
                expected = prePrPlacement(width = 400, showMiniPlayer = false, scrollProgress = 0f),
            ),
            Case(
                name = "no player, expanded scroll, search=0.5",
                width = 400, showMiniPlayer = false, scrollProgress = 0f, searchProgress = 0.5f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 196, tabsHeight = 58,
                    searchX = 204, searchWidth = 196, searchHeight = 58,
                    playerX = 0, playerHeight = 60, tabsY = 0, totalHeight = 60,
                ),
            ),
            Case(
                name = "no player, expanded scroll, search=1",
                width = 400, showMiniPlayer = false, scrollProgress = 0f, searchProgress = 1f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 64, searchWidth = 336, searchHeight = 60,
                    playerX = 0, playerHeight = 60, tabsY = 0, totalHeight = 60,
                ),
            ),
            Case(
                name = "no player, compact scroll, search=0",
                width = 400, showMiniPlayer = false, scrollProgress = 1f, searchProgress = 0f,
                expected = prePrPlacement(width = 400, showMiniPlayer = false, scrollProgress = 1f),
            ),
            Case(
                name = "no player, compact scroll, search=0.5",
                width = 400, showMiniPlayer = false, scrollProgress = 1f, searchProgress = 0.5f,
                expected = DockPlacement(
                    tabsX = 70, tabsWidth = 56, tabsHeight = 56,
                    searchX = 134, searchWidth = 196, searchHeight = 58,
                    playerX = 0, playerHeight = 60, tabsY = 0, totalHeight = 60,
                ),
            ),
            Case(
                name = "no player, compact scroll, search=1",
                width = 400, showMiniPlayer = false, scrollProgress = 1f, searchProgress = 1f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 64, searchWidth = 336, searchHeight = 60,
                    playerX = 0, playerHeight = 60, tabsY = 0, totalHeight = 60,
                ),
            ),
            Case(
                name = "stacked player (too narrow for inline), compact scroll, search=0",
                width = 250, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 0f,
                expected = prePrPlacement(width = 250, showMiniPlayer = true, scrollProgress = 1f),
            ),
            Case(
                name = "stacked player (too narrow for inline), compact scroll, search=0.5",
                width = 250, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 0.5f,
                expected = DockPlacement(
                    tabsX = 33, tabsWidth = 56, tabsHeight = 56,
                    searchX = 97, searchWidth = 121, searchHeight = 58,
                    playerX = 0, playerHeight = 60, tabsY = 68, totalHeight = 128,
                ),
            ),
            Case(
                name = "stacked player (too narrow for inline), compact scroll, search=1",
                width = 250, showMiniPlayer = true, scrollProgress = 1f, searchProgress = 1f,
                expected = DockPlacement(
                    tabsX = 0, tabsWidth = 56, tabsHeight = 56,
                    searchX = 64, searchWidth = 186, searchHeight = 60,
                    playerX = 0, playerHeight = 60, tabsY = 68, totalHeight = 128,
                ),
            ),
        )

        for (case in cases) {
            val actual = computeDockPlacement(
                width = case.width,
                rowHeightPx = rowHeightPx,
                gap = gap,
                minTarget = minTarget,
                minSizePx = minSizePx,
                controlInsetPx = controlInsetPx,
                minInlinePlayerPx = minInlinePlayerPx,
                showMiniPlayer = case.showMiniPlayer,
                scrollProgress = case.scrollProgress,
                searchProgress = case.searchProgress,
            )
            assertEquals(case.expected, actual, case.name)
            if (case.searchProgress == 1f) {
                assertEquals(0, actual.tabsX, "${case.name}: tabsX")
                assertEquals(minSizePx, actual.tabsWidth, "${case.name}: tabsWidth")
            }
        }
    }

    @Test
    fun stackedMiniPlayerIsSmallerThanTheTabBar() {
        fun place(scroll: Float, search: Float = 0f) = computeDockPlacement(
            width = 400, rowHeightPx = 60, gap = 8, minTarget = 48, minSizePx = 56, controlInsetPx = 3,
            minInlinePlayerPx = 144, showMiniPlayer = true, scrollProgress = scroll, searchProgress = search,
            stackedPlayerInsetPx = 16, stackedPlayerHeightPx = 48,
        )
        val expanded = place(0f)
        assertEquals(16, expanded.playerX)
        assertEquals(48, expanded.playerHeight)
        assertEquals(56, expanded.tabsY)
        assertEquals(116, expanded.totalHeight)

        val compact = place(1f)
        assertEquals(64, compact.playerX)
        assertEquals(60, compact.playerHeight)
        assertEquals(0, compact.tabsY)

        val search = place(1f, search = 1f)
        assertEquals(16, search.playerX)
        assertEquals(48, search.playerHeight)
        assertEquals(56, search.tabsY)
    }
}
