package senada.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.tabs.SearchFilter
import senada.app.tabs.SearchFilterChips
import senada.app.tabs.SearchTabState
import senada.app.theme.SenadaLook
import senada.playback.PlaybackController
import senada.playback.PlaybackState

/** Ruang kosong di atas navigasi dan mini player yang mengambang setelah baris terakhir isi tab. */
private val BelowContentGap = 16.dp
internal val SearchImeDockGap = 8.dp
internal val FloatingFiltersHeight = 48.dp

internal data class BottomOverlayVisibility(
    val showNavBar: Boolean,
    val showMiniPlayer: Boolean,
) {
    val visible: Boolean get() = showNavBar || showMiniPlayer
}

internal fun bottomOverlayVisibility(
    imeVisible: Boolean,
    profileDetail: Boolean,
    miniPlayerVisible: Boolean,
    searchMode: Boolean = false,
): BottomOverlayVisibility = when {
    searchMode -> BottomOverlayVisibility(
        showNavBar = true,
        showMiniPlayer = searchMiniPlayerVisible(miniPlayerVisible, imeVisible),
    )
    imeVisible -> BottomOverlayVisibility(showNavBar = false, showMiniPlayer = false)
    else -> BottomOverlayVisibility(showNavBar = !profileDetail, showMiniPlayer = miniPlayerVisible)
}

internal fun shellBottomPadding(
    imeVisible: Boolean,
    paddingOverlay: BottomOverlayVisibility,
    safeBottom: Dp,
    dockBottomInset: Dp,
    dockHeight: Dp,
    searchMode: Boolean = false,
): Dp = when {
    searchMode && imeVisible -> SearchImeDockGap + dockHeight + DockRowGap + FloatingFiltersHeight + BelowContentGap
    imeVisible -> BelowContentGap
    !paddingOverlay.visible -> maxOf(40.dp, safeBottom)
    // Reserve the expanded footprint so hiding the mini player or shrinking the dock can't move the list while scrolling.
    paddingOverlay.showNavBar && paddingOverlay.showMiniPlayer -> dockBottomInset + dockHeight * 2 + DockRowGap + BelowContentGap
    else -> dockBottomInset + dockHeight + BelowContentGap
}

internal data class ShellDockConfig(
    val scroll: DockScrollState,
    val height: Dp,
    val bottomInset: Dp,
    val profileName: String,
    val profilePhoto: Any?,
)

@Stable
internal class ShellSearchDockState(
    val searchMode: Boolean,
    val returnTab: AppDestination,
    val backTarget: AppDestination?,
    val focused: Boolean,
    val filtersFloat: Boolean,
    val moodsExpanded: Boolean,
    val focusRequester: FocusRequester,
    val onFocusChange: (Boolean) -> Unit,
    val onReturn: () -> Unit,
    val onToggleMoods: () -> Unit,
    val onClearFocus: () -> Unit,
)

@Composable
internal fun rememberShellSearchDockState(
    navigator: AppNavigator,
    dockScroll: DockScrollState,
    imeVisible: Boolean,
): ShellSearchDockState {
    var returnTab by rememberSaveable { mutableStateOf(AppDestination.Home) }
    LaunchedEffect(navigator.destination) { returnTab = nextReturnTab(returnTab, navigator.destination) }
    val searchMode = dockSearchMode(navigator.destination, navigator.catalogStack.size)
    var focused by remember { mutableStateOf(false) }
    var moodsExpanded by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    SearchDockEffects(dockScroll, searchMode, imeVisible, focused, focusManager::clearFocus)
    val backTarget = searchBackTarget(searchRoot = searchMode && !navigator.nowPlayingOpen, returnTab = returnTab)
    PlatformBackHandler(enabled = backTarget != null) { backTarget?.let(navigator::select) }
    return ShellSearchDockState(
        searchMode = searchMode,
        returnTab = returnTab,
        backTarget = backTarget,
        focused = focused,
        filtersFloat = filtersFloatAboveField(searchMode, imeVisible),
        moodsExpanded = moodsExpanded,
        focusRequester = focusRequester,
        onFocusChange = { focused = it },
        onReturn = {
            focusManager.clearFocus()
            navigator.select(returnTab)
        },
        onToggleMoods = { moodsExpanded = !moodsExpanded },
        onClearFocus = { focusManager.clearFocus() },
    )
}

@Composable
private fun SearchDockEffects(
    dockScroll: DockScrollState,
    searchMode: Boolean,
    imeVisible: Boolean,
    focused: Boolean,
    clearFocus: () -> Unit,
) {
    dockScroll.locked = searchMode
    LaunchedEffect(dockScroll, searchMode) {
        dockScroll.locked = searchMode
        if (searchMode) dockScroll.expand()
    }
    var wasImeVisible by remember { mutableStateOf(imeVisible) }
    LaunchedEffect(imeVisible, searchMode) {
        if ((!searchMode || (wasImeVisible && !imeVisible)) && focused) clearFocus()
        wasImeVisible = imeVisible
    }
}

/**
 * Lapisan bawah (dock + mini player) dalam lingkup sempit agar perubahan visibilitas mini player
 * saat menggulir melewati kartu Lanjutkan tidak memicu recomposition seluruh AppShell.
 */
@Composable
internal fun BoxScope.ShellBottomOverlay(
    state: PlaybackState,
    playback: PlaybackController,
    navigator: AppNavigator,
    flightState: NowPlayingTargetState,
    homePage: Boolean,
    hasLanjutkanResume: () -> Boolean,
    imeVisible: Boolean,
    profilePage: Boolean,
    profileDetail: Boolean,
    listState: LazyListState,
    dock: ShellDockConfig,
    nowPlayingPanel: NowPlayingPanelState,
    look: SenadaLook,
    searchDock: ShellSearchDockState,
    search: SearchTabState,
    onRecordSearch: () -> Unit,
    floatingFilters: (@Composable () -> Unit)? = null,
) {
    val miniPlayerVisible = rememberMiniPlayerShown(showsMiniPlayer(state), homePage, hasLanjutkanResume, listState)
    val overlay = bottomOverlayVisibility(imeVisible, profileDetail, miniPlayerVisible, searchDock.searchMode)
    val bottomInsets = if (searchDock.searchMode) {
        WindowInsets.ime
            .only(WindowInsetsSides.Bottom)
            .add(WindowInsets(bottom = SearchImeDockGap))
            .union(WindowInsets(bottom = dock.bottomInset))
    } else {
        WindowInsets(bottom = if (overlay.visible) dock.bottomInset else 0.dp)
    }
    AnimatedVisibility(
        visible = overlay.visible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .graphicsLayer { alpha = 1f - nowPlayingPanel.progress }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(bottomInsets)
            .padding(horizontal = 16.dp),
        enter = shellOverlayEnter(look),
        exit = shellOverlayExit(look),
    ) {
        ShellBottomOverlayContent(
            profileDetail = profileDetail,
            miniPlayerVisible = overlay.showMiniPlayer,
            dock = dock,
            navigator = navigator,
            searchDock = searchDock,
            search = search,
            onRecordSearch = onRecordSearch,
            floatingFilters = floatingFilters ?: if (searchDock.filtersFloat) {
            { SearchFilterChips(selected = search.filter, onSelect = { search.filter = it }) }
        } else {
            null
        },
        ) { compact ->
            ShellMiniPlayer(state, playback, navigator, flightState, nowPlayingPanel, dock.height, profilePage, compact)
        }
    }
}

@Composable
private fun ShellBottomOverlayContent(
    profileDetail: Boolean,
    miniPlayerVisible: Boolean,
    dock: ShellDockConfig,
    navigator: AppNavigator,
    searchDock: ShellSearchDockState,
    search: SearchTabState,
    onRecordSearch: () -> Unit,
    floatingFilters: (@Composable () -> Unit)?,
    miniPlayer: @Composable (compact: Boolean) -> Unit,
) {
    if (profileDetail) {
        if (miniPlayerVisible) {
            Box(Modifier.widthIn(max = DockMaxWidth).fillMaxWidth()) { miniPlayer(false) }
        }
        return
    }
    AdaptiveBottomDock(
        dock = dock.scroll,
        rowHeight = dock.height,
        current = navigator.destination,
        onSelect = navigator::select,
        profileName = dock.profileName,
        profilePhoto = dock.profilePhoto,
        showMiniPlayer = miniPlayerVisible,
        miniPlayer = miniPlayer,
        searchMode = searchDock.searchMode,
        returnTab = searchDock.returnTab,
        onReturn = searchDock.onReturn,
        searchField = { fieldModifier ->
            DockSearchField(
                query = search.query,
                onQueryChange = { search.query = it },
                lyrics = search.filter == SearchFilter.Lyrics,
                focusRequester = searchDock.focusRequester,
                onFocusChange = searchDock.onFocusChange,
                onSearch = {
                    onRecordSearch()
                    searchDock.onClearFocus()
                },
                modifier = fieldModifier,
            )
        },
        floatingFilters = floatingFilters ?: if (searchDock.filtersFloat) {
            { SearchFilterChips(selected = search.filter, onSelect = { search.filter = it }) }
        } else {
            null
        },
    )
}

@Composable
private fun ShellMiniPlayer(
    state: PlaybackState,
    playback: PlaybackController,
    navigator: AppNavigator,
    flightState: NowPlayingTargetState,
    nowPlayingPanel: NowPlayingPanelState,
    dockHeight: Dp,
    profilePage: Boolean,
    compact: Boolean,
) {
    MiniPlayer(
        state = state,
        rowHeight = dockHeight,
        onOpen = {
            flightState.clearSource()
            navigator.openNowPlaying()
        },
        onPlayPause = { if (state.audio.isActive) playback.pause() else playback.resume() },
        onNext = if (profilePage) null else playback::next,
        modifier = Modifier.nowPlayingSwipe(nowPlayingPanel, opening = true),
        compact = compact,
    )
}
