package senada.app.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.SenadaSources
import senada.app.UiText
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.nowplaying.PlaySource
import senada.app.searchHistoryItems
import senada.app.shell.SenadaIcons
import senada.catalog.AlbumSummary
import senada.catalog.ArtistSummary
import senada.catalog.CatalogBrowser
import senada.catalog.CatalogException
import senada.catalog.ExternalTrack
import senada.catalog.MoodChip
import senada.catalog.PlaylistSummary
import senada.catalog.matchExternalTrack
import senada.lyrics.LyricSearchHit
import senada.lyrics.lyricSearchQuery
import senada.model.Track
import senada.resources.Res
import senada.resources.home_moods_title
import senada.resources.search_clear_a11y
import senada.resources.search_field_placeholder
import senada.resources.search_lyrics_field_placeholder
import senada.resources.search_lyrics_play_failed
import senada.resources.search_lyrics_unplayable

/** Kueri, filter, dan hasil tab Cari; hasil terbaru menang, mengetik lagi membatalkan pencarian sebelumnya. */
internal class SearchTabState(
    queryState: MutableState<String>,
    filterState: MutableState<SearchFilter>,
    private val scope: CoroutineScope,
    private val catalog: CatalogBrowser = SenadaSources.youTubeMusic,
    private val debounceMs: Long = SEARCH_DEBOUNCE_MS,
    private val findLyrics: suspend (String) -> List<LyricSearchHit> = SenadaSources::findByLyrics,
    private val resolveMatch: suspend (ExternalTrack) -> Track? = {
        matchExternalTrack(it, SenadaSources.candidateSearcher, strictMetadata = true)
    },
) {
    var query by queryState
    var filter by filterState
    var search by mutableStateOf(SearchState())
        private set
    var artistSearch by mutableStateOf(ArtistSearchState())
        private set
    var albumSearch by mutableStateOf(AlbumSearchState())
        private set
    var playlistSearch by mutableStateOf(PlaylistSearchState())
        private set
    var lyricSearch by mutableStateOf(LyricSearchState())
        private set
    var resolvingLyricId by mutableStateOf<String?>(null)
        private set
    var lyricPlaybackError by mutableStateOf<UiText?>(null)
        private set
    var attempt by mutableStateOf(0)
        private set
    private var moreJob: Job? = null
    private var lyricPlaybackJob: Job? = null
    private var lyricPlaybackRequest = 0
    private var lastRefreshedQuery: String = ""
    private var lastAttempt: Int = 0

    fun loadMore() {
        moreJob?.cancel()
        val currentFilter = filter
        moreJob = scope.launch {
            when (currentFilter) {
                SearchFilter.Songs -> {
                    search = search.copy(loading = true, errorText = null)
                    search = loadSearchPage(search, catalog)
                }
                SearchFilter.Lyrics -> Unit
                SearchFilter.Artists -> {
                    artistSearch = artistSearch.copy(loading = true, errorText = null)
                    artistSearch = loadArtistSearchPage(artistSearch, catalog)
                }
                SearchFilter.Albums -> {
                    albumSearch = albumSearch.copy(loading = true, errorText = null)
                    albumSearch = loadAlbumSearchPage(albumSearch, catalog)
                }
                SearchFilter.Playlists -> {
                    playlistSearch = playlistSearch.copy(loading = true, errorText = null)
                    playlistSearch = loadPlaylistSearchPage(playlistSearch, catalog)
                }
            }
        }
    }

    /** Saat gagal: lanjutkan halaman berikutnya bila ada, selain itu ulangi pencarian. */
    fun retry() {
        val hasNext = when (filter) {
            SearchFilter.Songs -> search.nextPageToken != null
            SearchFilter.Lyrics -> false
            SearchFilter.Artists -> artistSearch.nextPageToken != null
            SearchFilter.Albums -> albumSearch.nextPageToken != null
            SearchFilter.Playlists -> playlistSearch.nextPageToken != null
        }
        if (hasNext) loadMore() else attempt++
    }

    fun cancelLyricPlayback() {
        lyricPlaybackRequest++
        lyricPlaybackJob?.cancel()
        resolvingLyricId = null
        lyricPlaybackError = null
    }

    fun playLyricResult(hit: LyricSearchHit, onPlay: (Track) -> Unit) {
        val currentQuery = query.trim()
        if (filter != SearchFilter.Lyrics || lyricSearch.query != currentQuery || resolvingLyricId != null) return
        val request = ++lyricPlaybackRequest
        resolvingLyricId = hit.song.id
        lyricPlaybackError = null
        lyricPlaybackJob = scope.launch {
            try {
                val track = hit.playableTrack ?: resolveMatch(hit.song)
                if (request != lyricPlaybackRequest || filter != SearchFilter.Lyrics || currentQuery != query.trim()) return@launch
                if (track != null) onPlay(track)
                else lyricPlaybackError = UiText.Resource(Res.string.search_lyrics_unplayable)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (request == lyricPlaybackRequest) {
                    lyricPlaybackError = (error as? CatalogException)?.uiText
                        ?: UiText.Resource(Res.string.search_lyrics_play_failed)
                }
            } finally {
                if (request == lyricPlaybackRequest) resolvingLyricId = null
            }
        }
    }

    suspend fun refresh() {
        moreJob?.cancel()
        cancelLyricPlayback()
        val trimmed = query.trim()
        val queryChanged = trimmed != lastRefreshedQuery
        val retried = attempt != lastAttempt
        lastRefreshedQuery = trimmed
        lastAttempt = attempt

        if (trimmed.isEmpty()) {
            search = SearchState()
            artistSearch = ArtistSearchState()
            albumSearch = AlbumSearchState()
            playlistSearch = PlaylistSearchState()
            lyricSearch = LyricSearchState()
            return
        }
        if (queryChanged) {
            if (search.query != trimmed) search = SearchState(query = "", tracks = emptyList())
            if (artistSearch.query != trimmed) artistSearch = ArtistSearchState()
            if (albumSearch.query != trimmed) albumSearch = AlbumSearchState()
            if (playlistSearch.query != trimmed) playlistSearch = PlaylistSearchState()
            if (lyricSearch.query != trimmed) lyricSearch = LyricSearchState()
        }
        when (filter) {
            SearchFilter.Songs -> {
                if (!queryChanged && !retried && search.query == trimmed && search.error == null && !search.loading) return
                search = SearchState(query = trimmed, tracks = emptyList(), loading = true)
                if (queryChanged && debounceMs > 0) delay(debounceMs)
                search = loadSearchPage(search, catalog)
            }
            SearchFilter.Lyrics -> {
                val fragment = lyricSearchQuery(trimmed) ?: return
                if (!queryChanged && !retried && lyricSearch.query == trimmed && !lyricSearch.failed && !lyricSearch.loading) return
                lyricSearch = LyricSearchState(query = trimmed, loading = true)
                if (queryChanged && debounceMs > 0) delay(maxOf(650L, debounceMs))
                lyricSearch = try {
                    LyricSearchState(query = trimmed, hits = findLyrics(fragment))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    LyricSearchState(query = trimmed, failed = true)
                }
            }
            SearchFilter.Artists -> {
                if (!queryChanged && !retried && artistSearch.query == trimmed && artistSearch.error == null && !artistSearch.loading) return
                artistSearch = ArtistSearchState(query = trimmed, loading = true)
                if (queryChanged && debounceMs > 0) delay(debounceMs)
                artistSearch = loadArtistSearchPage(artistSearch, catalog)
            }
            SearchFilter.Albums -> {
                if (!queryChanged && !retried && albumSearch.query == trimmed && albumSearch.error == null && !albumSearch.loading) return
                albumSearch = AlbumSearchState(query = trimmed, loading = true)
                if (queryChanged && debounceMs > 0) delay(debounceMs)
                albumSearch = loadAlbumSearchPage(albumSearch, catalog)
            }
            SearchFilter.Playlists -> {
                if (!queryChanged && !retried && playlistSearch.query == trimmed && playlistSearch.error == null && !playlistSearch.loading) return
                playlistSearch = PlaylistSearchState(query = trimmed, loading = true)
                if (queryChanged && debounceMs > 0) delay(debounceMs)
                playlistSearch = loadPlaylistSearchPage(playlistSearch, catalog)
            }
        }
    }
}

@Composable
internal fun rememberSearchTabState(active: Boolean): SearchTabState {
    val query = rememberSaveable { mutableStateOf("") }
    val filter = rememberSaveable { mutableStateOf(SearchFilter.Songs) }
    val scope = rememberCoroutineScope()
    val state = remember(query, filter, scope) { SearchTabState(query, filter, scope) }
    LaunchedEffect(state.query, state.filter, state.attempt) { state.refresh() }
    LaunchedEffect(active) { if (!active) state.cancelLyricPlayback() }
    return state
}

/** Chip mood & genre yang siap ditampilkan di tab Cari, diambil dari feed Beranda yang sama. */
internal fun searchMoodChips(homeShelves: HomeShelvesUiState): List<MoodChip> =
    homeShelves.feed?.moods
        ?.filter { it.title.isNotBlank() && it.browseId.isNotBlank() }
        .orEmpty()

/** Tab Cari dengan filter hasil, riwayat, rekomendasi, dan mood & genre. */
internal fun LazyListScope.searchTab(
    tab: SearchTabState,
    searchHistory: List<String>,
    discover: DiscoverUiState,
    moods: List<MoodChip>,
    library: LibraryState,
    actions: LibraryActions,
    onRecordSearch: () -> Unit,
    onRemoveSearch: (String) -> Unit,
    onClearSearches: () -> Unit,
    onRefreshDiscover: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit = {},
    onOpenMood: (MoodChip) -> Unit = {},
) {
    item(key = "search-field") {
        val focusManager = LocalFocusManager.current
        SearchPillField(
            query = tab.query,
            searchLyrics = tab.filter == SearchFilter.Lyrics,
            onQueryChange = { tab.query = it },
            onSearch = {
                onRecordSearch()
                focusManager.clearFocus()
            },
        )
    }
    item(key = "search-filters") {
        SearchFilterChips(selected = tab.filter, onSelect = { tab.filter = it })
    }
    if (tab.query.isBlank()) {
        searchHistoryItems(
            history = searchHistory,
            onPick = { tab.query = it },
            onRemove = onRemoveSearch,
            onClear = onClearSearches,
        )
    }
    when (tab.filter) {
        SearchFilter.Songs -> searchResults(
            search = tab.search,
            library = library,
            actions = actions,
            onRetry = tab::retry,
            onLoadMore = tab::loadMore,
            onResultUsed = onRecordSearch,
        )
        SearchFilter.Lyrics -> lyricSearchResults(
            state = tab.lyricSearch,
            resolvingId = tab.resolvingLyricId,
            playbackError = tab.lyricPlaybackError,
            onRetry = tab::retry,
            onPlay = { hit ->
                onRecordSearch()
                tab.playLyricResult(hit) { actions.playAll(listOf(it), PlaySource.Search) }
            },
        )
        SearchFilter.Artists -> artistSearchResults(
            state = tab.artistSearch,
            onOpenArtist = onOpenArtist,
            onRetry = tab::retry,
            onLoadMore = tab::loadMore,
            onResultUsed = onRecordSearch,
        )
        SearchFilter.Albums -> albumSearchResults(
            state = tab.albumSearch,
            onOpenAlbum = onOpenAlbum,
            onRetry = tab::retry,
            onLoadMore = tab::loadMore,
            onResultUsed = onRecordSearch,
        )
        SearchFilter.Playlists -> playlistSearchResults(
            state = tab.playlistSearch,
            onOpenPlaylist = onOpenPlaylist,
            onRetry = tab::retry,
            onLoadMore = tab::loadMore,
            onResultUsed = onRecordSearch,
        )
    }
    if (tab.query.isBlank() && tab.filter != SearchFilter.Lyrics) {
        discoverSection(
            state = discover,
            library = library,
            actions = actions,
            onRefresh = onRefreshDiscover,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
        )
        if (moods.isNotEmpty()) {
            item(key = "search-moods-title") {
                ShelfTitle(title = appString(Res.string.home_moods_title))
            }
            item(key = "search-moods-row") {
                MoodChipsRow(chips = moods, onOpenMood = onOpenMood)
            }
        }
    }
}

/** Kolom cari berbentuk pil v2 setinggi minimal 52 dp yang tetap meluas saat teks diperbesar. */
@Composable
private fun SearchPillField(
    query: String,
    searchLyrics: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val containerColor = if (focused) colors.surfaceContainerHigh else colors.surfaceContainer
    val borderColor = if (focused) colors.primary else colors.outline
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            interactionSource = interactionSource,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 18.dp, end = if (query.isNotEmpty()) 4.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = SenadaIcons.ProfileSearch,
                        contentDescription = null,
                        tint = if (focused) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                appString(if (searchLyrics) Res.string.search_lyrics_field_placeholder else Res.string.search_field_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                    if (query.isNotEmpty()) {
                        val clearSearchDesc = appString(Res.string.search_clear_a11y)
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.minTouchTarget().semantics {
                                contentDescription = clearSearchDesc
                            },
                        ) {
                            Icon(
                                imageVector = SenadaIcons.Close,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}
