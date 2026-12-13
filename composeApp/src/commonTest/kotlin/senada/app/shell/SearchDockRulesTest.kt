package senada.app.shell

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
}
