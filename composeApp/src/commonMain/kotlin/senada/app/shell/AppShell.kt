package senada.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import senada.app.AboutSection
import senada.app.AppearanceSection
import senada.app.BackupSection
import senada.app.AutoplaySection
import senada.app.CrossfadeSection
import senada.app.DataSection
import senada.app.DeveloperSection
import senada.app.StorageSection
import senada.app.AppearancePreferences
import senada.app.ArtistOpenBanner
import senada.app.ArtistOpenController
import senada.app.FullViewTheme
import senada.app.LIBRARY_PAGE_SIZE
import senada.app.LibraryActions
import senada.app.IncomingMusicLinks
import senada.app.LibraryState
import senada.app.LanguageSection
import senada.app.LocalAppLanguage
import senada.app.LocalDataSaverActive
import senada.app.SenadaSources
import senada.app.UiText
import senada.app.SharedMusicLinkHandler
import senada.app.UserProfileController
import senada.app.appString
import senada.app.rememberAudioImportController
import senada.app.browseDisplayTitleStyle
import senada.resources.Res
import senada.resources.error_playlist_save_failed
import senada.resources.updater_available_badge
import senada.app.audiolab.audioLabScreen
import senada.app.audiolab.equalizerScreen
import senada.app.audiolab.soundFxScreen
import senada.app.audiolab.soundFxSpeedItemIndex
import senada.app.dataSaverActive
import senada.app.meteredNetwork
import senada.app.offlineDownloads
import senada.app.profilePhotoModel
import senada.app.userProfileStore
import senada.app.nowplaying.NowPlayingScreen
import senada.app.glass.LocalLiquidState
import senada.app.nowplaying.PlayerBackdropBitmaps
import senada.app.nowplaying.PlaySourceState
import senada.app.tabs.CatalogDetailStore
import senada.app.tabs.CatalogPlaylistSaveOutcome
import senada.app.tabs.DiscoverController
import senada.app.tabs.HomeShelvesController
import senada.app.tabs.HomeTopScrim
import senada.app.tabs.LibraryFilter
import senada.app.tabs.PlaylistSaveStatus
import senada.app.tabs.SearchFilter
import senada.app.tabs.catalogDetailScreen
import senada.app.tabs.homeTab
import senada.app.tabs.homeTopScrimProgress
import senada.app.tabs.libraryTab
import senada.app.tabs.listeningStatsScreen
import senada.app.tabs.mostPlayedScreen
import senada.app.tabs.rememberCatalogPageState
import senada.app.tabs.rememberDailyMixes
import senada.app.tabs.rememberLanjutkanState
import senada.app.tabs.rememberSearchTabState
import senada.app.tabs.searchMoodChips
import senada.app.tabs.searchTab
import senada.app.tabs.ProfileTab
import senada.app.tabs.profileHeader
import senada.app.tabs.shouldRefreshDiscover
import senada.app.tabs.shouldRefreshHomeShelves
import senada.app.tabs.unclippedBoundsInWindow
import senada.app.theme.LocalSenadaLook
import senada.audio.AudioEffects
import senada.audio.AudioEffectsController
import senada.catalog.youtube.DiscoverSeeds
import senada.catalog.ArtistResolveResult
import senada.catalog.canOpenArtist
import senada.library.LibraryRepository
import senada.library.ListenPeriod
import senada.library.Playlist
import senada.library.RecentHomeItem
import senada.library.discoverSeeds
import senada.library.listeningStats
import senada.library.mostPlayed
import senada.library.oldestListeningStartedAt
import senada.library.recentHomeItems
import senada.lyrics.LyricsOffsetController
import senada.lyrics.LyricsSourceController
import senada.lyrics.lyricsSourceStore
import senada.lyrics.LyricsSettingsSection
import senada.lyrics.lyricsOffsetStore
import senada.platform.importedAudioStorage
import senada.playback.OutroKeepController
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.SleepTimerState
import senada.playback.outroKeepStore
import senada.updater.updateController
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState

/** Ruang kosong di atas navigasi dan mini player yang mengambang setelah baris terakhir isi tab. */
private val BelowContentGap = 16.dp

private fun PlaybackState.withoutPosition(): PlaybackState =
    copy(audio = audio.copy(positionMs = 0L, sampledAtMs = null, discontinuityVersion = 0L))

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
): BottomOverlayVisibility = if (imeVisible) {
    BottomOverlayVisibility(showNavBar = false, showMiniPlayer = false)
} else {
    BottomOverlayVisibility(showNavBar = !profileDetail, showMiniPlayer = miniPlayerVisible)
}

/**
 * Kerangka aplikasi: isi tab yang aktif, mini player dan navigasi yang mengambang di bawah, serta
 * Sedang diputar sebagai layar penuh di atasnya.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun AppShell(
    playback: PlaybackController,
    library: LibraryRepository,
    appearance: AppearancePreferences,
    screenVisible: Boolean,
    audioEffects: AudioEffectsController?,
    fullAudioEffectsAvailable: Boolean,
    incomingMusicLinks: IncomingMusicLinks?,
) {
    val navigator = rememberAppNavigator()
    // Perubahan posisi berkala hanya dibaca oleh bilah posisi dan lirik tersinkron, bukan seluruh shell.
    val state by remember(playback) {
        playback.state.map { it.withoutPosition() }.distinctUntilChanged()
    }.collectAsState(playback.state.value.withoutPosition())
    LaunchedEffect(state.queue.entries.isEmpty()) {
        if (playback.state.value.queue.entries.isEmpty()) PlaySourceState.current.value = null
    }
    val uiScope = rememberCoroutineScope()
    val artistOpener = remember(navigator, uiScope) {
        ArtistOpenController(SenadaSources.artistResolver, navigator, uiScope)
    }
    val platformContext = LocalPlatformContext.current
    val updater = remember(platformContext) { updateController(platformContext) }
    val updateState by updater.state.collectAsState()
    val downloads = remember(platformContext) { offlineDownloads(platformContext) }
    val actions = remember(library, playback, uiScope, artistOpener, downloads) {
        LibraryActions(library, playback, uiScope, onOpenArtist = artistOpener::open, downloads = downloads)
    }
    if (incomingMusicLinks != null) {
        SharedMusicLinkHandler(incomingMusicLinks, actions) { playlistId ->
            navigator.closeNowPlaying()
            navigator.select(AppDestination.Library)
            navigator.openPlaylist(playlistId)
        }
    }
    WidgetLinkHandler(navigator, actions, playback)
    val profileController = remember(platformContext) { UserProfileController(userProfileStore(platformContext)) }
    val lyricsOffsets = remember(platformContext) { LyricsOffsetController(lyricsOffsetStore(platformContext)) }
    LaunchedEffect(lyricsOffsets) { lyricsOffsets.restore() }
    val lyricsSources = remember(platformContext) { LyricsSourceController(lyricsSourceStore(platformContext)) }
    LaunchedEffect(lyricsSources) { lyricsSources.restore() }
    val outroKeep = remember(platformContext) { OutroKeepController(outroKeepStore(platformContext)) }
    LaunchedEffect(outroKeep) { outroKeep.restore() }
    val profile by profileController.state.collectAsState()
    val profilePhoto = remember(platformContext, profile.photoPath) {
        profile.photoPath?.let { profilePhotoModel(platformContext, it) }
    }
    val importedStorage = remember(platformContext) { importedAudioStorage(platformContext) }
    LaunchedEffect(actions, importedStorage) {
        actions.syncImportedFiles(importedStorage)
    }

    // Daftar panjang dimuat per halaman; menaikkan batas menambah halaman tanpa mengosongkan daftar.
    val favoritesLimit = remember { MutableStateFlow(LIBRARY_PAGE_SIZE) }
    val playlistLimit = remember { MutableStateFlow(LIBRARY_PAGE_SIZE) }
    val favorites by remember(library) { favoritesLimit.flatMapLatest(library::favoritesPage) }.collectAsState(emptyList())
    val favoriteTotal by remember(library) { library.favoriteTotal }.collectAsState(0)
    val favoriteDurationMs by remember(library) { library.favoriteDurationMs }.collectAsState(null)
    val favoriteIds by remember(library) { library.favoriteIds }.collectAsState(emptySet())
    val playlists by library.playlists.collectAsState(emptyList())
    val playlistCovers by remember(library) { library.playlistCovers }.collectAsState(emptyMap())
    val history by remember(library) { library.history() }.collectAsState(emptyList())
    val followedArtistsState by remember(library) { library.followedArtists }.collectAsState(initial = null)
    val followedArtists = followedArtistsState.orEmpty()
    val followedArtistIds = remember(followedArtists) { followedArtists.mapTo(HashSet()) { it.id } }
    val libraryState = remember(
        favorites,
        favoriteTotal,
        favoriteDurationMs,
        favoriteIds,
        playlists,
        playlistCovers,
        history,
        followedArtists,
        followedArtistIds,
    ) {
        LibraryState(
            favorites = favorites,
            favoriteTotal = favoriteTotal,
            favoriteIds = favoriteIds,
            playlists = playlists,
            history = history,
            favoriteDurationMs = favoriteDurationMs,
            playlistCovers = playlistCovers,
            followedArtists = followedArtists,
            followedArtistIds = followedArtistIds,
        )
    }
    val recentHome = if (navigator.destination == AppDestination.Home) {
        remember(library) { library.recentHomeItems() }.collectAsState(emptyList()).value
    } else {
        emptyList()
    }
    val profileRoute = navigator.currentProfileRoute
    val mostPlayedOpen = profileRoute == ProfileRoute.MostPlayed
    val listeningStatsOpen = profileRoute == ProfileRoute.Stats
    var versionTaps by rememberSaveable { mutableStateOf(0) }
    val mostPlayed = if (mostPlayedOpen) {
        remember(library, screenVisible) { library.mostPlayed() }.collectAsState(emptyList()).value
    } else {
        emptyList()
    }
    var listenPeriod by rememberSaveable { mutableStateOf(ListenPeriod.Month) }
    val listeningSummary = if (listeningStatsOpen) {
        key(listenPeriod) {
            remember(library, screenVisible) { library.listeningStats(listenPeriod) }.collectAsState(null).value
        }
    } else null
    val openedPlaylistId = navigator.openedPlaylistId
    val openedPlaylist by remember(openedPlaylistId) {
        playlistLimit.value = LIBRARY_PAGE_SIZE
        val id = openedPlaylistId ?: return@remember flowOf<Playlist?>(null)
        playlistLimit.flatMapLatest { limit -> library.playlist(id, limit) }
    }.collectAsState(null)
    var reorderingPlaylist by remember(openedPlaylistId) { mutableStateOf(false) }
    var librarySection by rememberSaveable { mutableStateOf(LibraryFilter.All) }

    val search = rememberSearchTabState(active = navigator.destination == AppDestination.Search)
    val catalogStore = remember { CatalogDetailStore() }
    val currentCatalogRoute = navigator.currentCatalogRoute
    val libraryRoot = navigator.destination == AppDestination.Library && currentCatalogRoute == null && openedPlaylistId == null
    val downloadState = if (libraryRoot && librarySection == LibraryFilter.Offline) downloads.state.collectAsState().value else null
    val importedFilesOpen = libraryRoot && librarySection == LibraryFilter.Imported
    val importedTracks = if (importedFilesOpen) {
        LaunchedEffect(actions, importedStorage) { actions.syncImportedFiles(importedStorage) }
        remember(actions) { actions.localTracks() }.collectAsState(emptyList()).value
    } else emptyList()
    val importController = if (importedFilesOpen) rememberAudioImportController(actions::addImportedTrack) else null
    val catalogPage = rememberCatalogPageState(currentCatalogRoute, catalogStore)
    val metered by remember(platformContext) { meteredNetwork(platformContext) }.collectAsState()
    val saveData = dataSaverActive(appearance.settings?.saveMobileData == true, metered)
    LaunchedEffect(updater, saveData, screenVisible) {
        if (screenVisible) updater.checkIfDue(saveDataActive = saveData)
    }
    val profileRoot = navigator.destination == AppDestination.Profile && profileRoute == null && currentCatalogRoute == null
    val profileSummary = if (profileRoot) {
        remember(library, screenVisible) { library.listeningStats(ListenPeriod.Month) }.collectAsState(null).value
    } else null
    val oldestListening = if (profileRoot) {
        remember(library) { library.oldestListeningStartedAt() }.collectAsState(null).value
    } else null
    val topArtist = profileSummary?.topArtists?.firstOrNull()
    val profileArtist = if (topArtist != null && canOpenArtist(topArtist.track)) {
        val resolver = SenadaSources.artistResolver
        val known = resolver.knownArtist(topArtist.track, topArtist.name)
        key(topArtist.name, topArtist.track.id) {
            produceState(known, saveData, screenVisible) {
                value = known ?: if (!saveData && screenVisible) {
                    resolver.resolve(topArtist.track, topArtist.name) as? ArtistResolveResult.Found
                } else null
            }.value
        }
    } else null
    val discoverSeeds by remember(library) { library.discoverSeeds() }.collectAsState(null)
    val discoverController = remember(uiScope) { DiscoverController(SenadaSources.discover, uiScope) }
    val homeShelvesController = remember(uiScope) { HomeShelvesController(SenadaSources.homeCatalog, uiScope) }
    val refreshDiscover: () -> Unit = {
        discoverController.refreshIfNeeded(discoverSeeds ?: DiscoverSeeds(), saveData = saveData, force = true)
    }
    val refreshHomeShelves: () -> Unit = {
        homeShelvesController.refresh(saveData = saveData)
    }
    LaunchedEffect(
        navigator.destination,
        mostPlayedOpen,
        listeningStatsOpen,
        currentCatalogRoute,
        search.query.isBlank(),
        discoverSeeds,
        saveData,
        screenVisible,
    ) {
        val seeds = discoverSeeds
        if (
            seeds != null &&
            shouldRefreshDiscover(
                screenVisible = screenVisible,
                destination = navigator.destination,
                hasCatalogRoute = currentCatalogRoute != null,
                mostPlayedOpen = mostPlayedOpen,
                listeningStatsOpen = listeningStatsOpen,
                searchQueryBlank = search.query.isBlank(),
            )
        ) {
            discoverController.refreshIfNeeded(seeds, saveData = saveData)
        }
    }
    LaunchedEffect(
        navigator.destination,
        mostPlayedOpen,
        listeningStatsOpen,
        currentCatalogRoute,
        saveData,
        screenVisible,
    ) {
        if (
            shouldRefreshHomeShelves(
                screenVisible = screenVisible,
                destination = navigator.destination,
                hasCatalogRoute = currentCatalogRoute != null,
                mostPlayedOpen = mostPlayedOpen,
                listeningStatsOpen = listeningStatsOpen,
            )
        ) {
            homeShelvesController.refreshIfNeeded(saveData = saveData)
        }
    }
    val searchHistory by remember(library) { library.searchHistory() }.collectAsState(emptyList())
    // Dicatat saat pengguna menekan cari atau memakai hasilnya, bukan setiap ketikan yang sempat dicari.
    val recordSearch: () -> Unit = {
        val current = search.query
        if (current.isNotBlank()) uiScope.launch { library.recordSearch(current) }
    }

    PlatformBackHandler(enabled = navigator.canGoBack) { navigator.back() }

    val nowPlayingPanel = rememberNowPlayingPanel(navigator)
    val focusManager = LocalFocusManager.current
    // Hentikan kedipan kursor kolom input di tab belakang saat layar Sedang diputar menutup layar.
    LaunchedEffect(nowPlayingPanel.visible) {
        if (nowPlayingPanel.visible) focusManager.clearFocus()
    }
    val hasQueue = showsMiniPlayer(state)
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    val imeVisible = imeInsets.getBottom(density) > 0
    val homePage = navigator.destination == AppDestination.Home && currentCatalogRoute == null && profileRoute == null
    val listState = key(navigator.destination, currentCatalogRoute, profileRoute, openedPlaylistId, librarySection.takeIf { libraryRoot }) {
        rememberLazyListState()
    }
    val miniPlayerVisible = rememberMiniPlayerShown(hasQueue, homePage, listState)
    val lanjutkan = rememberLanjutkanState(playback, active = homePage && screenVisible)
    val dailyMixes = rememberDailyMixes(
        library = library,
        homeVisible = homePage && screenVisible,
        saveData = saveData || appearance.settings == null,
        hasListeningSignal = recentHome.any { it is RecentHomeItem.Song },
    )
    val profilePage = navigator.destination == AppDestination.Profile && currentCatalogRoute == null
    val profileDetail = profilePage && profileRoute != null
    val audioLabRoute = profileRoute == ProfileRoute.AudioLab ||
        profileRoute == ProfileRoute.Equalizer ||
        profileRoute == ProfileRoute.SoundFx
    var focusSoundFxSpeed by rememberSaveable { mutableStateOf(false) }
    val fullAudioEffects = audioEffects.takeIf { fullAudioEffectsAvailable }
    val effectsState = if (audioLabRoute && audioEffects != null) {
        val stored = audioEffects.effects.collectAsState().value
        if (fullAudioEffectsAvailable) stored else AudioEffects(loudnessMatch = stored.loudnessMatch)
    } else {
        AudioEffects()
    }
    val sleepTimerState = if (profileRoute == ProfileRoute.AudioLab) {
        playback.sleepTimerState.collectAsState().value
    } else {
        SleepTimerState.Off
    }
    val safeTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val safeBottom = with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() }
    val overlay = bottomOverlayVisibility(
        imeVisible = imeVisible,
        profileDetail = profileDetail,
        miniPlayerVisible = miniPlayerVisible,
    )
    val paddingOverlay = bottomOverlayVisibility(
        imeVisible = imeVisible,
        profileDetail = profileDetail,
        miniPlayerVisible = hasQueue,
    )
    val dockBottomInset = maxOf(24.dp, safeBottom)
    val dockHeight = dockRowHeight()
    val bottomPadding = when {
        imeVisible -> BelowContentGap
        !paddingOverlay.visible -> maxOf(40.dp, safeBottom)
        // Reserve the expanded footprint so hiding the mini player or shrinking the dock can't move the list while scrolling.
        paddingOverlay.showNavBar && paddingOverlay.showMiniPlayer -> dockBottomInset + dockHeight * 2 + DockRowGap + BelowContentGap
        else -> dockBottomInset + dockHeight + BelowContentGap
    }
    val dockScroll = remember(listState, imeVisible) { DockScrollState() }
    val dockScrollConnection = rememberDockScrollConnection(dockScroll, listState)
    LaunchedEffect(profileRoute, focusSoundFxSpeed) {
        if (profileRoute == ProfileRoute.SoundFx && focusSoundFxSpeed) {
            listState.animateScrollToItem(soundFxSpeedItemIndex(fullAudioEffectsAvailable))
            focusSoundFxSpeed = false
        }
    }
    val horizontalPadding = when {
        homePage -> 0.dp
        profileRoute == ProfileRoute.AudioLab -> 12.dp
        else -> 16.dp
    }
    val verticalSpacing = when {
        homePage -> 0.dp
        profileRoute == ProfileRoute.AudioLab -> 10.dp
        profileRoute == ProfileRoute.Equalizer -> 16.dp
        profilePage -> 14.dp
        libraryRoot && (librarySection == LibraryFilter.All || librarySection == LibraryFilter.Artists) -> 4.dp
        else -> 12.dp
    }
    val playerBackdropBitmaps = remember { PlayerBackdropBitmaps() }
    val look = LocalSenadaLook.current
    val liquidState = if (look.glass) rememberLiquidState() else null
    val flightState = rememberNowPlayingTargetState(
        theme = appearance.settings?.fullViewTheme ?: FullViewTheme.Standard,
        panelVisible = nowPlayingPanel.visible,
    )
    val homeFlightHidden = rememberHomeFlightHidden(flightState, nowPlayingPanel, look.animationScale > 0f)
    val pageKey = ShellPageKey(
        destination = navigator.destination,
        profileDepth = navigator.profileStack.size,
        profileRoute = profileRoute,
        catalogDepth = navigator.catalogStack.size,
        catalogId = currentCatalogRoute?.id,
        openedPlaylistId = openedPlaylistId,
    )
    CompositionLocalProvider(
        LocalDataSaverActive provides saveData,
        LocalLiquidState provides liquidState,
        LocalNowPlayingTarget provides flightState,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier
                .fillMaxSize()
                .backSwipe(enabled = !nowPlayingPanel.visible && (navigator.canGoBack || imeVisible)) {
                    if (imeVisible) focusManager.clearFocus() else navigator.back()
                }
                .onSizeChanged { size ->
                    nowPlayingPanel.updateHeight(size.height)
                }
                .onGloballyPositioned { coords ->
                    coords.unclippedBoundsInWindow()?.let { flightState.window = it }
                }
                .clipToBounds(),
        ) {
            val appLanguage = LocalAppLanguage.current
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (overlay.showNavBar) Modifier.nestedScroll(dockScrollConnection) else Modifier)
                    .shellPageMotion(pageKey, look)
                    .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)
                    .then(
                        if (homePage) Modifier
                        else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    )
                    .windowInsetsPadding(imeInsets),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = when {
                        homePage -> 0.dp
                        profilePage -> ((if (profileDetail) 52.dp else 56.dp) - safeTop).coerceAtLeast(0.dp)
                        imeVisible -> 8.dp
                        else -> (52.dp - safeTop).coerceAtLeast(12.dp)
                    },
                    bottom = bottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            ) {
                if (currentCatalogRoute != null) {
                    catalogDetailScreen(
                        route = currentCatalogRoute,
                        state = catalogPage,
                        store = catalogStore,
                        previousLabel = navigator.previousCatalogLabel(),
                        library = libraryState,
                        actions = actions,
                        onBack = { navigator.back() },
                        onOpenAlbum = { album ->
                            navigator.openAlbum(album.id, album.title, album.subtitle, album.artworkUrl)
                        },
                        onOpenPlaylist = { playlist ->
                            navigator.openCatalogPlaylist(
                                playlist.id,
                                playlist.title,
                                playlist.subtitle,
                                playlist.artworkUrl,
                            )
                        },
                        onOpenArtist = { id, name ->
                            navigator.openArtist(id, name)
                        },
                        onSavePlaylist = { routeId, title, tracks ->
                            if (catalogPage.playlistSaves[routeId] !is PlaylistSaveStatus.Saving) {
                                catalogPage.playlistSaves =
                                    catalogPage.playlistSaves + (routeId to PlaylistSaveStatus.Saving)
                                uiScope.launch {
                                    val nextStatus = try {
                                        when (val result = actions.savePlaylistToLibrary(routeId, title, tracks)) {
                                            is CatalogPlaylistSaveOutcome.Saved -> PlaylistSaveStatus.Saved(result.playlist)
                                            is CatalogPlaylistSaveOutcome.Rejected -> PlaylistSaveStatus.Failed(result.uiText)
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        PlaylistSaveStatus.Failed(UiText.Resource(Res.string.error_playlist_save_failed))
                                    }
                                    catalogPage.playlistSaves =
                                        catalogPage.playlistSaves + (routeId to nextStatus)
                                }
                            }
                        },
                        onOpenSavedPlaylist = { id ->
                            librarySection = LibraryFilter.Playlists
                            navigator.select(AppDestination.Library)
                            navigator.openPlaylist(id)
                        },
                        language = appLanguage,
                    )
                    return@LazyColumn
                }
                if (profileRoute != null) {
                    val previousLabel = navigator.profileStack.dropLast(1).lastOrNull()?.label(appLanguage)
                        ?: AppDestination.Profile.label(appLanguage)
                    if (!audioLabRoute) {
                        profileHeader(profileRoute, previousLabel) {
                            navigator.back()
                        }
                    }
                    when (profileRoute) {
                        ProfileRoute.Stats -> listeningStatsScreen(listeningSummary, listenPeriod, favoriteIds, actions) { listenPeriod = it }
                        ProfileRoute.MostPlayed -> mostPlayedScreen(mostPlayed, favoriteIds, actions)
                        ProfileRoute.Appearance -> item { AppearanceSection(appearance) }
                        ProfileRoute.Lyrics -> item { LyricsSettingsSection(appearance) }
                        ProfileRoute.Language -> item { LanguageSection(appearance) }
                        ProfileRoute.Playback -> {
                            item { AutoplaySection(appearance) }
                            item { CrossfadeSection(appearance) }
                            item { DataSection(appearance) }
                        }
                        ProfileRoute.Backup -> item { BackupSection(library) }
                        ProfileRoute.Storage -> item { StorageSection(playback, library) }
                        ProfileRoute.Developer -> item { DeveloperSection(playback, fullAudioEffects) }
                        ProfileRoute.About -> item { AboutSection(updater) }
                        ProfileRoute.AudioLab -> audioLabScreen(
                            effects = effectsState,
                            effectsAvailable = fullAudioEffectsAvailable,
                            saveMobileData = appearance.settings?.saveMobileData == true,
                            sleepTimerState = sleepTimerState,
                            canStopAfterTrack = state.audio.canStopAfterTrack,
                            playback = playback,
                            previousLabel = previousLabel,
                            onBack = { navigator.back() },
                            onOpenEqualizer = { navigator.openProfileRoute(ProfileRoute.Equalizer) },
                            onOpenSoundFx = { focusSpeed ->
                                focusSoundFxSpeed = focusSpeed
                                navigator.openProfileRoute(ProfileRoute.SoundFx)
                            },
                            onOpenPlayback = { navigator.openProfileRoute(ProfileRoute.Playback) },
                        )
                        ProfileRoute.Equalizer -> equalizerScreen(
                            effects = effectsState,
                            audioEffects = fullAudioEffects,
                            previousLabel = previousLabel,
                            onBack = { navigator.back() },
                        )
                        ProfileRoute.SoundFx -> soundFxScreen(
                            effects = effectsState,
                            audioEffects = fullAudioEffects,
                            loudnessSettings = audioEffects,
                            previousLabel = previousLabel,
                            onBack = { navigator.back() },
                        )
                    }
                    return@LazyColumn
                }
                if (navigator.destination == AppDestination.Search) {
                    item(key = "title-${navigator.destination}") {
                        Text(
                            navigator.destination.label(appLanguage),
                            style = browseDisplayTitleStyle(),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
                        )
                    }
                }
                when (navigator.destination) {
                    AppDestination.Home -> homeTab(
                        library = libraryState,
                        actions = actions,
                        lanjutkan = { lanjutkan.value },
                        flightHidden = { homeFlightHidden },
                        recentItems = recentHome,
                        homeShelves = homeShelvesController.state,
                        dailyMixes = dailyMixes,
                        onLanjutkanPlayPause = {
                            if (playback.state.value.audio.isActive) playback.pause() else playback.resume()
                        },
                        onLanjutkanOpen = {
                            flightState.armFromHome()
                            navigator.openNowPlaying()
                        },
                        onSourceBounds = flightState::updateHomeBounds,
                        onOpenFavorites = {
                            librarySection = LibraryFilter.Favorites
                            navigator.select(AppDestination.Library)
                        },
                        onOpenHistory = {
                            librarySection = LibraryFilter.History
                            navigator.select(AppDestination.Library)
                        },
                        onSearch = { navigator.select(AppDestination.Search) },
                        onOpenPlaylist = { id ->
                            librarySection = LibraryFilter.Playlists
                            navigator.select(AppDestination.Library)
                            navigator.openPlaylist(id)
                        },
                        onOpenDailyMix = navigator::openDailyMix,
                        onRefreshHomeShelves = refreshHomeShelves,
                        onOpenArtist = { artist ->
                            navigator.openArtist(artist.id, artist.name, artist.artworkUrl)
                        },
                        onOpenAlbum = { album ->
                            navigator.openAlbum(album.id, album.title, album.subtitle, album.artworkUrl)
                        },
                        onOpenCatalogPlaylist = { playlist ->
                            navigator.openCatalogPlaylist(
                                playlist.id,
                                playlist.title,
                                playlist.subtitle,
                                playlist.artworkUrl,
                            )
                        },
                    )
                    AppDestination.Search -> searchTab(
                        tab = search,
                        searchHistory = searchHistory,
                        discover = discoverController.state,
                        moods = searchMoodChips(homeShelvesController.state),
                        library = libraryState,
                        actions = actions,
                        onRecordSearch = recordSearch,
                        onRemoveSearch = { uiScope.launch { library.removeSearch(it) } },
                        onClearSearches = { uiScope.launch { library.clearSearchHistory() } },
                        onRefreshDiscover = refreshDiscover,
                        onOpenArtist = { artist ->
                            navigator.openArtist(artist.id, artist.name, artist.artworkUrl)
                        },
                        onOpenAlbum = { album ->
                            navigator.openAlbum(album.id, album.title, album.subtitle, album.artworkUrl)
                        },
                        onOpenPlaylist = { playlist ->
                            navigator.openCatalogPlaylist(
                                playlist.id,
                                playlist.title,
                                playlist.subtitle,
                                playlist.artworkUrl,
                            )
                        },
                        onOpenMood = navigator::openMood,
                    )
                    AppDestination.Library -> libraryTab(
                        section = librarySection,
                        onSection = { librarySection = it },
                        library = libraryState,
                        openedPlaylist = openedPlaylist,
                        artists = followedArtistsState,
                        downloadState = downloadState,
                        importedTracks = importedTracks,
                        importController = importController,
                        profileName = profile.name,
                        profilePhoto = profilePhoto,
                        onOpenProfile = { navigator.select(AppDestination.Profile) },
                        actions = actions,
                        onOpenPlaylist = { id -> if (id == null) navigator.back() else navigator.openPlaylist(id) },
                        onLoadMoreFavorites = { favoritesLimit.value += LIBRARY_PAGE_SIZE },
                        onLoadMorePlaylist = { playlistLimit.value += LIBRARY_PAGE_SIZE },
                        onOpenSearch = { navigator.select(AppDestination.Search) },
                        onOpenArtist = { artist ->
                            navigator.openArtist(artist.catalogId, artist.name, artist.artworkUrl, artist.source)
                        },
                        onOpenArtistSearch = {
                            search.filter = SearchFilter.Artists
                            navigator.select(AppDestination.Search)
                        },
                        reorderingPlaylist = reorderingPlaylist,
                        onToggleReorderPlaylist = { reorderingPlaylist = !reorderingPlaylist },
                    )
                    AppDestination.Profile -> item(key = "profile") {
                        val badge = updateState.availableCandidate
                            ?.takeIf { updateState.hasUndismissedUpdate }
                            ?.let { appString(Res.string.updater_available_badge, it.release.tagName) }
                        ProfileTab(
                            controller = profileController,
                            photo = profilePhoto,
                            summary = profileSummary,
                            oldestListening = oldestListening,
                            artist = profileArtist,
                            onOpen = navigator::openProfileRoute,
                            onOpenArtist = { navigator.openArtist(it.id, it.name, it.artworkUrl) },
                            developerUnlocked = versionTaps == 7,
                            onVersionTap = { if (versionTaps < 7) versionTaps++ },
                            updateBadge = badge,
                        )
                    }
                }
            }

            if (homePage) {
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

            val miniPlayer: @Composable (Boolean) -> Unit = { compact ->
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
            AnimatedVisibility(
                visible = overlay.visible,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = 1f - nowPlayingPanel.progress }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (overlay.visible) dockBottomInset else 0.dp,
                    ),
                enter = shellOverlayEnter(look),
                exit = shellOverlayExit(look),
            ) {
                if (profileDetail) {
                    if (miniPlayerVisible) {
                        Box(Modifier.widthIn(max = DockMaxWidth).fillMaxWidth()) { miniPlayer(false) }
                    }
                } else {
                    AdaptiveBottomDock(
                        dock = dockScroll,
                        rowHeight = dockHeight,
                        current = navigator.destination,
                        onSelect = navigator::select,
                        profileName = profile.name,
                        profilePhoto = profilePhoto,
                        showMiniPlayer = miniPlayerVisible,
                        miniPlayer = miniPlayer,
                    )
                }
            }

            if (nowPlayingPanel.visible) {
                NowPlayingScreen(
                    state = state,
                    playback = playback,
                    library = libraryState,
                    actions = actions,
                    appearance = appearance,
                    lyricsOffsets = lyricsOffsets,
                    lyricsSources = lyricsSources,
                    outroKeep = outroKeep,
                    screenVisible = screenVisible,
                    onClose = navigator::closeNowPlaying,
                    onOpenAudioLab = {
                        navigator.closeNowPlaying()
                        navigator.openProfileRoute(ProfileRoute.AudioLab)
                    },
                    panel = nowPlayingPanel,
                    immersive = navigator.nowPlayingOpen,
                    backdropBitmaps = playerBackdropBitmaps,
                    backdropFromCover = LocalSenadaLook.current.playerBackdropFromCover,
                    modifier = Modifier.graphicsLayer { translationY = (1f - nowPlayingPanel.progress) * size.height },
                )
            }

            ShellVinylFlightOverlay(flightState, nowPlayingPanel, state, downloads)

            artistOpener.message?.let { notice ->
                ArtistOpenBanner(
                    message = notice,
                    onDismiss = artistOpener::dismissMessage,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        }
    }
}
