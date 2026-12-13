package senada.app.shell

import kotlin.test.Test
import kotlin.test.assertEquals
import senada.app.tabs.LibraryFilter

class ShellBackActionTest {
    @Test
    fun clearsFocusFirstWhenImeIsVisible() {
        assertEquals(
            ShellBackAction.ClearFocus,
            shellBackAction(imeVisible = true, libraryBack = null),
        )
        assertEquals(
            ShellBackAction.ClearFocus,
            shellBackAction(imeVisible = true, libraryBack = LibraryFilter.All),
        )
    }

    @Test
    fun selectsLibraryTargetWhenImeHiddenAndLibraryBackPresent() {
        assertEquals(
            ShellBackAction.SelectLibrary(LibraryFilter.All),
            shellBackAction(imeVisible = false, libraryBack = LibraryFilter.All),
        )
    }

    @Test
    fun navigatesBackWhenImeHiddenAndNoLibraryBackTarget() {
        assertEquals(
            ShellBackAction.NavigateBack,
            shellBackAction(imeVisible = false, libraryBack = null),
        )
    }

    @Test
    fun selectsSearchReturnTabWhenNoLibraryBack() {
        assertEquals(
            ShellBackAction.SelectTab(AppDestination.Library),
            shellBackAction(imeVisible = false, libraryBack = null, searchBack = AppDestination.Library),
        )
    }

    @Test
    fun keyboardStillWinsOverSearchReturnTab() {
        assertEquals(
            ShellBackAction.ClearFocus,
            shellBackAction(imeVisible = true, libraryBack = null, searchBack = AppDestination.Home),
        )
    }
}
