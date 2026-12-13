package senada.app.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import senada.app.AdaptiveRow
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.LocalAppLanguage
import senada.app.UiText
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.shell.AppDestination
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.app.trackAccessibilityLabel
import senada.catalog.AlbumSummary
import senada.catalog.ArtistSummary
import senada.catalog.CatalogException
import senada.catalog.youtube.DiscoverResult
import senada.catalog.youtube.DiscoverSeeds
import senada.catalog.youtube.DiscoverSource
import senada.catalog.youtube.buildDiscoverRecommendations
import senada.epochMillis
import senada.model.Track
import senada.resources.Res
import senada.resources.a11y_play_track
import senada.resources.action_load
import senada.resources.action_loading
import senada.resources.action_refresh
import senada.resources.action_retry
import senada.resources.discover_albums_personal
import senada.resources.discover_albums_popular
import senada.resources.discover_artists_personal
import senada.resources.discover_artists_popular
import senada.resources.discover_datasaver_banner
import senada.resources.discover_error_fallback
import senada.resources.discover_load_now_a11y
import senada.resources.discover_loading
import senada.resources.discover_refresh_a11y
import senada.resources.discover_retry_a11y
import senada.resources.discover_subtitle_personal
import senada.resources.discover_subtitle_popular
import senada.resources.discover_tracks_personal
import senada.resources.discover_tracks_popular
import senada.resources.home_discover_title

internal const val DISCOVER_TTL_MS = 10L * 60 * 1_000

/** Menentukan apakah rak "Untuk kamu" sedang terlihat (di Beranda atau Cari kosong) sehingga boleh disegarkan. */
internal fun shouldRefreshDiscover(
    screenVisible: Boolean,
    destination: AppDestination,
    hasCatalogRoute: Boolean,
    mostPlayedOpen: Boolean,
    listeningStatsOpen: Boolean,
    searchQueryBlank: Boolean,
): Boolean {
    if (!screenVisible || hasCatalogRoute) return false
    return when (destination) {
        AppDestination.Home -> !mostPlayedOpen && !listeningStatsOpen
        AppDestination.Search -> searchQueryBlank
        AppDestination.Library, AppDestination.Profile -> false
    }
}

/** Status tampilan rak rekomendasi "Untuk kamu" di Beranda dan tab Cari. */
internal data class DiscoverUiState(
    val result: DiscoverResult? = null,
    val loading: Boolean = false,
    val errorText: UiText? = null,
    val deferredByDataSaver: Boolean = false,
) {
    constructor(
        result: DiscoverResult?,
        loading: Boolean,
        error: String?,
        deferredByDataSaver: Boolean,
    ) : this(result, loading, error?.let(UiText::Raw), deferredByDataSaver)

    fun errorMessage(language: AppLanguage = AppStrings.currentLanguage): String? = errorText?.resolve(language)

    val error: String? get() = errorMessage()
}

/**
 * Menyimpan hasil rekomendasi selama sesi, membatasi penyegaran otomatis lewat [ttlMs],
 * dan menghormati mode hemat data seluler tanpa menghalangi kolom pencarian.
 */
internal class DiscoverController(
    private val source: DiscoverSource,
    private val scope: CoroutineScope,
    private val now: () -> Long = ::epochMillis,
    private val ttlMs: Long = DISCOVER_TTL_MS,
    private val workContext: CoroutineContext = Dispatchers.Default,
) {
    var state by mutableStateOf(DiscoverUiState())
        private set

    private var job: Job? = null
    private var lastLoadedAtMs: Long = 0L
    private var lastSeeds: DiscoverSeeds? = null
    private var lastSaveData: Boolean = false

    fun refreshIfNeeded(seeds: DiscoverSeeds, saveData: Boolean, force: Boolean = false) {
        if (state.loading) return
        val existing = state.result
        if (saveData && !force && existing == null) {
            state = state.copy(deferredByDataSaver = true, errorText = null)
            return
        }
        val fresh = existing != null && !existing.isEmpty && (now() - lastLoadedAtMs) < ttlMs
        val unchanged = existing != null && !existing.isEmpty && seeds == lastSeeds && saveData == lastSaveData
        if (!force && (fresh || unchanged)) {
            if (state.deferredByDataSaver) state = state.copy(deferredByDataSaver = false)
            return
        }

        job?.cancel()
        state = state.copy(loading = true, errorText = null, deferredByDataSaver = false)
        job = scope.launch {
            try {
                // Parsing respons Innertube berjalan di luar thread UI agar guliran dan input tetap mulus.
                val loaded = withContext(workContext) {
                    buildDiscoverRecommendations(seeds = seeds, source = source, saveData = saveData)
                }
                lastLoadedAtMs = now()
                lastSeeds = seeds
                lastSaveData = saveData
                state = DiscoverUiState(result = loaded, loading = false, errorText = null, deferredByDataSaver = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorText = (e as? CatalogException)?.uiText
                    ?: UiText.Resource(Res.string.discover_error_fallback)
                state = state.copy(loading = false, errorText = errorText)
            }
        }
    }
}

@Composable
private fun discoverPaddedModifier(horizontalPadding: Dp, top: Dp): Modifier = if (horizontalPadding > 0.dp) {
    Modifier
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .padding(top = top, start = horizontalPadding, end = horizontalPadding)
} else {
    Modifier
}

@Composable
private fun discoverRowModifier(horizontalPadding: Dp, top: Dp): Modifier = if (horizontalPadding > 0.dp) {
    Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .padding(top = top)
} else {
    Modifier.fillMaxWidth()
}

/** Rak rekomendasi "Untuk kamu" yang dipakai bersama di Beranda dan tab Cari saat kolom cari kosong. */
internal fun LazyListScope.discoverSection(
    state: DiscoverUiState,
    library: LibraryState,
    actions: LibraryActions,
    onRefresh: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    horizontalPadding: Dp = 0.dp,
    sectionTopSpacing: Dp = 0.dp,
    itemSpacing: Dp = 0.dp,
) {
    val result = state.result
    val personal = result?.personal == true

    item(key = "discover-header") {
        ShelfTitle(
            title = appString(Res.string.home_discover_title),
            modifier = discoverPaddedModifier(horizontalPadding, sectionTopSpacing),
            subtitle = appString(
                if (personal) Res.string.discover_subtitle_personal else Res.string.discover_subtitle_popular,
            ),
            trailing = if (!state.deferredByDataSaver) {
                {
                    val refreshDesc = appString(Res.string.discover_refresh_a11y)
                    TextButton(
                        onClick = onRefresh,
                        enabled = !state.loading,
                        modifier = Modifier.minTouchTarget().semantics {
                            contentDescription = refreshDesc
                        },
                    ) {
                        Text(appString(if (state.loading) Res.string.action_loading else Res.string.action_refresh))
                    }
                }
            } else {
                null
            },
        )
    }

    if (state.deferredByDataSaver && result == null) {
        item(key = "discover-data-saver") {
            Box(modifier = discoverPaddedModifier(horizontalPadding, itemSpacing)) {
                QuietNoticeCard(
                    message = appString(Res.string.discover_datasaver_banner),
                    actionLabel = appString(Res.string.action_load),
                    actionDescription = appString(Res.string.discover_load_now_a11y),
                    onAction = onRefresh,
                )
            }
        }
        return
    }

    if (state.loading && result == null) {
        item(key = "discover-loading") {
            ShelfSkeletonRow(
                statusLabel = appString(Res.string.discover_loading),
                horizontalPadding = horizontalPadding,
                modifier = if (horizontalPadding > 0.dp) {
                    Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(top = itemSpacing)
                } else {
                    Modifier
                },
            )
        }
    }

    state.errorText?.let { errorText ->
        item(key = "discover-error") {
            val language = LocalAppLanguage.current
            Box(modifier = discoverPaddedModifier(horizontalPadding, itemSpacing)) {
                QuietNoticeCard(
                    message = errorText.resolve(language),
                    actionLabel = appString(Res.string.action_retry),
                    actionDescription = appString(Res.string.discover_retry_a11y),
                    onAction = onRefresh,
                )
            }
        }
        if (result == null || result.isEmpty) return
    }

    if (result == null) return

    if (result.tracks.isNotEmpty()) {
        item(key = "discover-tracks-title") {
            ShelfTitle(
                title = appString(if (personal) Res.string.discover_tracks_personal else Res.string.discover_tracks_popular),
                emphasized = false,
                modifier = discoverPaddedModifier(horizontalPadding, itemSpacing),
            )
        }
        item(key = "discover-tracks-row") {
            DiscoverTrackCoverRow(
                tracks = result.tracks,
                library = library,
                onPlayTrack = { index -> actions.playAll(result.tracks, startIndex = index) },
                horizontalPadding = horizontalPadding,
                modifier = discoverRowModifier(horizontalPadding, itemSpacing),
            )
        }
    }

    if (result.artists.isNotEmpty()) {
        item(key = "discover-artists-title") {
            ShelfTitle(
                title = appString(if (personal) Res.string.discover_artists_personal else Res.string.discover_artists_popular),
                emphasized = false,
                modifier = discoverPaddedModifier(horizontalPadding, itemSpacing),
            )
        }
        item(key = "discover-artists-row") {
            LazyRow(
                modifier = discoverRowModifier(horizontalPadding, itemSpacing),
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = result.artists,
                    key = { index, artist -> "discover-artist-$index-${artist.id}" },
                ) { _, artist ->
                    ShelfArtistCard(artist = artist, onClick = { onOpenArtist(artist) })
                }
            }
        }
    }

    if (result.albums.isNotEmpty()) {
        item(key = "discover-albums-title") {
            ShelfTitle(
                title = appString(if (personal) Res.string.discover_albums_personal else Res.string.discover_albums_popular),
                emphasized = false,
                modifier = discoverPaddedModifier(horizontalPadding, itemSpacing),
            )
        }
        item(key = "discover-albums-row") {
            LazyRow(
                modifier = discoverRowModifier(horizontalPadding, itemSpacing),
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = result.albums,
                    key = { index, album -> "discover-album-$index-${album.id}" },
                ) { _, album ->
                    val language = LocalAppLanguage.current
                    val detail = album.subtitle?.takeIf { it.isNotBlank() } ?: album.year
                    ShelfSquareCard(
                        title = album.title,
                        subtitle = detail,
                        artworkUrl = album.artworkUrl,
                        fallbackIcon = SenadaIcons.Album,
                        accessibilityLabel = albumCardAccessibilityLabel(album, language),
                        onClick = { onOpenAlbum(album) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverTrackCoverRow(
    tracks: List<Track>,
    library: LibraryState,
    onPlayTrack: (index: Int) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items = tracks,
            key = { index, track -> "discover-track-$index-${track.id}" },
        ) { index, track ->
            DiscoverTrackCoverCard(
                track = track,
                favorite = track.id in library.favoriteIds,
                onClick = { onPlayTrack(index) },
            )
        }
    }
}

@Composable
private fun DiscoverTrackCoverCard(
    track: Track,
    favorite: Boolean,
    onClick: () -> Unit,
) {
    val language = LocalAppLanguage.current
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val cardWidth = if (largeFont) 140.dp else 120.dp
    val coverShape = RoundedCornerShape(LocalSenadaLook.current.listCoverRadius)
    val subtitle = track.artists.filter { it.isNotBlank() }.joinToString()
    val a11yLabel = appString(Res.string.a11y_play_track, trackAccessibilityLabel(track, favorite, language))
    Column(
        modifier = Modifier
            .width(cardWidth)
            .minTouchTarget()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = a11yLabel
                role = Role.Button
            },
    ) {
        HomeCover(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(coverShape),
            icon = SenadaIcons.MusicNote,
            artworkUrl = track.artworkUrl,
        )
        Spacer(Modifier.height(6.dp))
        Column(modifier = Modifier.clearAndSetSemantics {}) {
            Text(
                text = track.title,
                style = homeTileTitleStyle(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (largeFont) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = homeTileSubtitleStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun QuietNoticeCard(
    message: String,
    actionLabel: String,
    actionDescription: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        AdaptiveRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            minPrimaryWidth = 160.dp,
            primary = {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            },
            trailing = {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.minTouchTarget().semantics { contentDescription = actionDescription },
                ) { Text(actionLabel) }
            },
        )
    }
}
