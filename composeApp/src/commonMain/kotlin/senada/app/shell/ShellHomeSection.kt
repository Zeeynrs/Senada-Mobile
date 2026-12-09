package senada.app.shell

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CoroutineScope
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.SenadaSources
import senada.app.tabs.FlightHidden
import senada.app.tabs.HomeShelvesController
import senada.app.tabs.HomeTopScrim
import senada.app.tabs.LanjutkanState
import senada.app.tabs.LibraryFilter
import senada.app.tabs.homeTab
import senada.app.tabs.homeTopScrimProgress
import senada.app.tabs.rememberDailyMixes
import senada.app.tabs.rememberLanjutkanState
import senada.app.tabs.shouldRefreshHomeShelves
import senada.catalog.dailymix.DailyMixState
import senada.library.LibraryRepository
import senada.library.RecentHomeItem
import senada.library.recentHomeItems
import senada.playback.PlaybackController

internal data class ShellHomeVisibility(
    val homePage: Boolean,
    val hasCatalogRoute: Boolean,
    val mostPlayedOpen: Boolean,
    val listeningStatsOpen: Boolean,
    val saveData: Boolean,
    val settingsReady: Boolean,
    val screenVisible: Boolean,
    val motionEnabled: Boolean,
)

private data class HomeLanjutkanCallbacks(
    val onPlayPause: () -> Unit,
    val onOpen: () -> Unit,
    val onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
)

@Stable
internal class ShellHomeState(
    val recentItems: List<RecentHomeItem>,
    val shelvesController: HomeShelvesController,
    val dailyMixes: DailyMixState,
    val lanjutkan: State<LanjutkanState>,
    val flightHidden: State<FlightHidden>,
    val covered: State<Boolean>,
    val refreshHomeShelves: () -> Unit,
    val onLanjutkanPlayPause: () -> Unit,
    val onLanjutkanOpen: () -> Unit,
    val onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
)

@Composable
internal fun rememberShellHomeState(
    playback: PlaybackController,
    library: LibraryRepository,
    navigator: AppNavigator,
    flightState: NowPlayingTargetState,
    nowPlayingPanel: NowPlayingPanelState,
    uiScope: CoroutineScope,
    visibility: ShellHomeVisibility,
): ShellHomeState {
    val recentHome = if (navigator.destination == AppDestination.Home) {
        remember(library) { library.recentHomeItems() }.collectAsState(emptyList()).value
    } else {
        emptyList()
    }
    val shelvesController = remember(uiScope) { HomeShelvesController(SenadaSources.homeCatalog, uiScope) }
    HomeShelvesRefreshEffect(shelvesController, navigator.destination, visibility)
    val activeHome = visibility.homePage && visibility.screenVisible
    val lanjutkan = rememberLanjutkanState(playback, active = activeHome)
    val dailyMixes = rememberDailyMixes(
        library = library,
        homeVisible = activeHome,
        saveData = visibility.saveData || !visibility.settingsReady,
        hasListeningSignal = recentHome.any { it is RecentHomeItem.Song },
    )
    val flightHidden = rememberHomeFlightHidden(flightState, nowPlayingPanel, visibility.motionEnabled)
    val covered = rememberHomeCoveredByPanel(nowPlayingPanel)
    val refreshHomeShelves = remember(shelvesController, visibility.saveData) {
        { shelvesController.refresh(saveData = visibility.saveData) }
    }
    val callbacks = rememberHomeLanjutkanCallbacks(playback, flightState, navigator)
    return ShellHomeState(
        recentItems = recentHome,
        shelvesController = shelvesController,
        dailyMixes = dailyMixes,
        lanjutkan = lanjutkan,
        flightHidden = flightHidden,
        covered = covered,
        refreshHomeShelves = refreshHomeShelves,
        onLanjutkanPlayPause = callbacks.onPlayPause,
        onLanjutkanOpen = callbacks.onOpen,
        onSourceBounds = callbacks.onSourceBounds,
    )
}

@Composable
private fun rememberHomeLanjutkanCallbacks(
    playback: PlaybackController,
    flightState: NowPlayingTargetState,
    navigator: AppNavigator,
): HomeLanjutkanCallbacks = remember(playback, flightState, navigator) {
    HomeLanjutkanCallbacks(
        onPlayPause = { if (playback.state.value.audio.isActive) playback.pause() else playback.resume() },
        onOpen = {
            flightState.armFromHome()
            navigator.openNowPlaying()
        },
        onSourceBounds = flightState::updateHomeBounds,
    )
}

@Composable
private fun HomeShelvesRefreshEffect(
    controller: HomeShelvesController,
    destination: AppDestination,
    visibility: ShellHomeVisibility,
) {
    LaunchedEffect(
        destination,
        visibility.mostPlayedOpen,
        visibility.listeningStatsOpen,
        visibility.hasCatalogRoute,
        visibility.saveData,
        visibility.screenVisible,
    ) {
        val shouldRefresh = shouldRefreshHomeShelves(
            screenVisible = visibility.screenVisible,
            destination = destination,
            hasCatalogRoute = visibility.hasCatalogRoute,
            mostPlayedOpen = visibility.mostPlayedOpen,
            listeningStatsOpen = visibility.listeningStatsOpen,
        )
        if (shouldRefresh) controller.refreshIfNeeded(saveData = visibility.saveData)
    }
}

internal fun LazyListScope.shellHomeTab(
    library: LibraryState,
    actions: LibraryActions,
    home: ShellHomeState,
    navigator: AppNavigator,
    onSelectLibrarySection: (LibraryFilter) -> Unit,
) {
    homeTab(
        library = library,
        actions = actions,
        lanjutkan = { home.lanjutkan.value },
        flightHidden = { home.flightHidden.value },
        homeCovered = { home.covered.value },
        recentItems = home.recentItems,
        homeShelves = home.shelvesController.state,
        dailyMixes = home.dailyMixes,
        onLanjutkanPlayPause = home.onLanjutkanPlayPause,
        onLanjutkanOpen = home.onLanjutkanOpen,
        onSourceBounds = home.onSourceBounds,
        onOpenFavorites = {
            onSelectLibrarySection(LibraryFilter.Favorites)
            navigator.select(AppDestination.Library)
        },
        onOpenHistory = {
            onSelectLibrarySection(LibraryFilter.History)
            navigator.select(AppDestination.Library)
        },
        onSearch = { navigator.select(AppDestination.Search) },
        onOpenPlaylist = { id ->
            onSelectLibrarySection(LibraryFilter.Playlists)
            navigator.select(AppDestination.Library)
            navigator.openPlaylist(id)
        },
        onOpenDailyMix = navigator::openDailyMix,
        onRefreshHomeShelves = home.refreshHomeShelves,
        onOpenArtist = { artist -> navigator.openArtist(artist.id, artist.name, artist.artworkUrl) },
        onOpenAlbum = { album -> navigator.openAlbum(album.id, album.title, album.subtitle, album.artworkUrl) },
        onOpenCatalogPlaylist = { playlist ->
            navigator.openCatalogPlaylist(playlist.id, playlist.title, playlist.subtitle, playlist.artworkUrl)
        },
    )
}

@Composable
internal fun BoxScope.ShellHomeTopScrim(
    visible: Boolean,
    listState: LazyListState,
) {
    if (!visible) return
    val density = LocalDensity.current
    HomeTopScrim(
        progress = {
            homeTopScrimProgress(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffsetDp = listState.firstVisibleItemScrollOffset / density.density,
            )
        },
        modifier = Modifier.align(Alignment.TopCenter),
    )
}
