package senada.app.shell

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import senada.app.LibraryActions
import senada.app.SenadaSources
import senada.app.UserProfileController
import senada.app.appString
import senada.app.tabs.ProfileArtistItem
import senada.app.tabs.ProfileTab
import senada.app.tabs.artistsToResolve
import senada.app.tabs.profileTopArtists
import senada.catalog.ArtistResolveResult
import senada.catalog.ArtistResolver
import senada.catalog.canOpenArtist
import senada.library.LibraryRepository
import senada.library.ListenPeriod
import senada.library.ListeningArtist
import senada.library.ListeningSummary
import senada.library.listeningStats
import senada.library.oldestListeningStartedAt
import senada.resources.Res
import senada.resources.updater_available_badge
import senada.updater.UpdateUiState

@Stable
internal class ShellProfileState(
    val summary: ListeningSummary?,
    val oldestListening: Long?,
    val artists: List<ProfileArtistItem>,
    val onOpenArtist: (ProfileArtistItem) -> Unit,
)

@Composable
internal fun rememberShellProfileState(
    library: LibraryRepository,
    listenPeriod: ListenPeriod,
    profileRoot: Boolean,
    saveData: Boolean,
    screenVisible: Boolean,
    navigator: AppNavigator,
    uiScope: CoroutineScope,
): ShellProfileState {
    var lastSummary by remember { mutableStateOf<ListeningSummary?>(null) }
    val liveSummary = if (profileRoot) {
        remember(library, listenPeriod, screenVisible) { library.listeningStats(listenPeriod) }
            .collectAsState(lastSummary).value
    } else null
    LaunchedEffect(liveSummary) {
        if (liveSummary != null) lastSummary = liveSummary
    }
    val summary = if (profileRoot) liveSummary ?: lastSummary else null
    val oldestListening = if (profileRoot) {
        remember(library) { library.oldestListeningStartedAt() }.collectAsState(null).value
    } else null
    val artists = rememberProfileArtists(summary, saveData = saveData, visible = profileRoot && screenVisible)
    val onOpenArtist = rememberProfileArtistOpener(navigator, uiScope)
    return ShellProfileState(summary, oldestListening, artists, onOpenArtist)
}

@Composable
internal fun rememberProfileArtists(
    summary: ListeningSummary?,
    saveData: Boolean,
    visible: Boolean,
): List<ProfileArtistItem> {
    val topArtists = remember(summary) { profileTopArtists(summary) }
    val artistNames = remember(topArtists) { topArtists.map { it.name } }
    val resolver = SenadaSources.artistResolver
    var resolvedByName by remember(artistNames) {
        mutableStateOf(syncKnownArtists(topArtists, emptyMap(), resolver))
    }
    LaunchedEffect(artistNames, saveData, visible) {
        if (!visible) return@LaunchedEffect
        val synced = syncKnownArtists(topArtists, resolvedByName, resolver)
        if (synced != resolvedByName) resolvedByName = synced
        val pending = artistsToResolve(
            artists = topArtists,
            known = { synced[it.name] },
            saveData = saveData,
            visible = visible,
        )
        for (artist in pending) {
            val found = resolver.resolve(artist.track, artist.name, requireArtwork = true) as? ArtistResolveResult.Found
                ?: continue
            resolvedByName = resolvedByName + (artist.name to found)
        }
    }
    return remember(topArtists, resolvedByName) {
        topArtists.map { artist ->
            val found = resolvedByName[artist.name]
                ?: if (canOpenArtist(artist.track)) resolver.knownArtist(artist.track, artist.name) else null
            ProfileArtistItem(artist, found)
        }
    }
}

private fun syncKnownArtists(
    topArtists: List<ListeningArtist>,
    current: Map<String, ArtistResolveResult.Found>,
    resolver: ArtistResolver,
): Map<String, ArtistResolveResult.Found> {
    var updated = current
    for (artist in topArtists) {
        if (!canOpenArtist(artist.track)) continue
        val existing = updated[artist.name]
        if (!existing?.artworkUrl.isNullOrBlank()) continue
        val known = resolver.knownArtist(artist.track, artist.name) ?: continue
        if (existing == null || !known.artworkUrl.isNullOrBlank()) {
            updated = updated + (artist.name to known)
        }
    }
    return updated
}

@Composable
private fun rememberProfileArtistOpener(
    navigator: AppNavigator,
    uiScope: CoroutineScope,
): (ProfileArtistItem) -> Unit {
    val activeJob = remember { arrayOfNulls<Job>(1) }
    return remember(navigator, uiScope) {
        { item ->
            activeJob[0]?.cancel()
            val resolver = SenadaSources.artistResolver
            val immediate = item.found
                ?: if (canOpenArtist(item.artist.track)) resolver.knownArtist(item.artist.track, item.artist.name) else null
            when {
                immediate != null -> navigator.openArtist(immediate.id, immediate.name, immediate.artworkUrl)
                !canOpenArtist(item.artist.track) -> navigator.openProfileRoute(ProfileRoute.Stats)
                else -> activeJob[0] = uiScope.launch {
                    val result = resolver.resolve(item.artist.track, item.artist.name)
                    val stillOnProfileRoot = navigator.destination == AppDestination.Profile &&
                        navigator.currentProfileRoute == null &&
                        navigator.currentCatalogRoute == null
                    if (!stillOnProfileRoot) return@launch
                    if (result is ArtistResolveResult.Found) {
                        navigator.openArtist(result.id, result.name, result.artworkUrl)
                    } else {
                        navigator.openProfileRoute(ProfileRoute.Stats)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.shellProfileTab(
    controller: UserProfileController,
    photo: Any?,
    profileState: ShellProfileState,
    listenPeriod: ListenPeriod,
    onPeriod: (ListenPeriod) -> Unit,
    actions: LibraryActions,
    navigator: AppNavigator,
    developerUnlocked: Boolean,
    onVersionTap: () -> Unit,
    updateState: UpdateUiState,
) {
    item(key = "profile") {
        val badge = updateState.availableCandidate
            ?.takeIf { updateState.hasUndismissedUpdate }
            ?.let { appString(Res.string.updater_available_badge, it.release.tagName) }
        ProfileTab(
            controller = controller,
            photo = photo,
            summary = profileState.summary,
            period = listenPeriod,
            onPeriod = onPeriod,
            oldestListening = profileState.oldestListening,
            artists = profileState.artists,
            onPlay = { track -> actions.playAll(listOf(track)) },
            onOpen = navigator::openProfileRoute,
            onOpenArtist = profileState.onOpenArtist,
            developerUnlocked = developerUnlocked,
            onVersionTap = onVersionTap,
            updateBadge = badge,
        )
    }
}
