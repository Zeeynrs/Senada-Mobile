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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
    floatingFiltersHeight: Dp = FloatingFiltersHeight,
): Dp = when {
    searchMode && imeVisible -> SearchImeDockGap + dockHeight + DockRowGap + floatingFiltersHeight + BelowContentGap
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
    private val navigator: AppNavigator,
    private val imeVisibleState: State<Boolean>,
    returnTabState: MutableState<AppDestination> = mutableStateOf(AppDestination.Home),
    moodsExpandedState: MutableState<Boolean> = mutableStateOf(false),
    private val clearFocus: () -> Unit = {},
) {
    var returnTab by returnTabState
        private set
    var moodsExpanded by moodsExpandedState
        private set
    private var fieldFocused by mutableStateOf(false)
    var floatingFiltersHeight by mutableStateOf(FloatingFiltersHeight)
        private set
    private var wasSearchMode = dockSearchMode(navigator.destination, navigator.catalogStack.size)
    private var wasImeVisible = imeVisibleState.value

    val searchMode: Boolean
        get() = dockSearchMode(navigator.destination, navigator.catalogStack.size)

    val focused: Boolean
        get() = searchMode && fieldFocused

    val filtersFloat: Boolean
        get() = filtersFloatAboveField(searchMode, imeVisibleState.value)

    val backTarget: AppDestination?
        get() = searchBackTarget(searchRoot = searchMode && !navigator.nowPlayingOpen, returnTab = returnTab)

    val onFocusChange: (Boolean) -> Unit = { isFocused ->
        fieldFocused = searchMode && isFocused
    }

    val onReturn: () -> Unit = {
        resetFocus()
        navigator.select(returnTab)
    }

    val onToggleMoods: () -> Unit = {
        moodsExpanded = !moodsExpanded
    }

    val onClearFocus: () -> Unit = {
        clearFocus()
    }

    val onFloatingFiltersHeightChange: (Dp) -> Unit = { height ->
        if (height > 0.dp) floatingFiltersHeight = height
    }

    fun syncState(imeVisible: Boolean = imeVisibleState.value) {
        val inSearchMode = searchMode
        returnTab = nextReturnTab(returnTab, navigator.destination)
        if (!inSearchMode) {
            if (wasSearchMode || fieldFocused) resetFocus()
        } else if (wasImeVisible && !imeVisible && fieldFocused) {
            resetFocus()
        }
        wasSearchMode = inSearchMode
        wasImeVisible = imeVisible
    }

    fun resetFocus() {
        fieldFocused = false
        clearFocus()
    }
}

@Composable
internal fun rememberShellSearchDockState(
    navigator: AppNavigator,
    dockScroll: DockScrollState,
    imeVisibleState: State<Boolean>,
): ShellSearchDockState {
    val returnTabState = rememberSaveable { mutableStateOf(AppDestination.Home) }
    val moodsExpandedState = rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val state = remember(navigator, imeVisibleState, returnTabState, moodsExpandedState, focusManager) {
        ShellSearchDockState(
            navigator = navigator,
            imeVisibleState = imeVisibleState,
            returnTabState = returnTabState,
            moodsExpandedState = moodsExpandedState,
            clearFocus = focusManager::clearFocus,
        )
    }
    SearchDockEffects(dockScroll, state, navigator.destination, imeVisibleState.value)
    PlatformBackHandler(enabled = state.backTarget != null, onBack = state.onReturn)
    return state
}

@Composable
private fun SearchDockEffects(
    dockScroll: DockScrollState,
    searchDock: ShellSearchDockState,
    destination: AppDestination,
    imeVisible: Boolean,
) {
    val searchMode = searchDock.searchMode
    LaunchedEffect(dockScroll, searchMode) {
        dockScroll.locked = searchMode
        if (searchMode) dockScroll.expand()
    }
    LaunchedEffect(searchDock, destination, searchMode, imeVisible) {
        searchDock.syncState(imeVisible)
    }
}

@Composable
private fun bottomOverlayInsets(searchMode: Boolean, overlayVisible: Boolean, dockBottomInset: Dp): WindowInsets {
    val ime = WindowInsets.ime
    val restingInset = if (searchMode || overlayVisible) dockBottomInset else 0.dp
    return remember(ime, searchMode, restingInset) {
        if (searchMode) {
            ime
                .only(WindowInsetsSides.Bottom)
                .add(WindowInsets(bottom = SearchImeDockGap))
                .union(WindowInsets(bottom = restingInset))
        } else {
            WindowInsets(bottom = restingInset)
        }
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
    val bottomInsets = bottomOverlayInsets(searchDock.searchMode, overlay.visible, dock.bottomInset)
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
            profileDetail, overlay.showMiniPlayer, dock, navigator, searchDock, search, onRecordSearch, floatingFilters,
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
        if (miniPlayerVisible) Box(Modifier.widthIn(max = DockMaxWidth).fillMaxWidth()) { miniPlayer(false) }
        return
    }
    val filters = measuredFloatingFilters(searchDock, search, floatingFilters)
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
                onFocusChange = searchDock.onFocusChange,
                onSearch = {
                    onRecordSearch()
                    searchDock.onClearFocus()
                },
                modifier = fieldModifier,
            )
        },
        floatingFilters = filters,
    )
}

@Composable
private fun measuredFloatingFilters(
    searchDock: ShellSearchDockState,
    search: SearchTabState,
    floatingFilters: (@Composable () -> Unit)?,
): (@Composable () -> Unit)? {
    val content = floatingFilters ?: if (searchDock.filtersFloat) {
        { SearchFilterChips(selected = search.filter, onSelect = { search.filter = it }) }
    } else return null
    val density = LocalDensity.current
    return {
        Box(
            Modifier.fillMaxWidth().onSizeChanged { size ->
                searchDock.onFloatingFiltersHeightChange(with(density) { size.height.toDp() })
            },
        ) { content() }
    }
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
