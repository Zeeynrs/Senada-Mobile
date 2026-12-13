package senada.app.tabs

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import senada.app.BrowseNoticeCard
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.SenadaSources
import senada.app.UiText
import senada.app.appString
import senada.app.browseDisplayTitleStyle
import senada.app.nowplaying.PlaySource
import senada.app.searchHistoryItems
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
import senada.resources.nav_search
import senada.resources.search_filter_lyrics
import senada.resources.search_lyrics_play_failed
import senada.resources.search_lyrics_prompt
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

/** Tab Cari dengan tiga keadaan (Jelajah, Riwayat, Hasil) sesuai fokus kolom dan kueri. */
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
    focused: Boolean = false,
    filtersFloat: Boolean = false,
    moodsExpanded: Boolean = false,
    onToggleMoods: () -> Unit = {},
) {
    when (searchContent(tab.query, focused, searchHistory.isNotEmpty(), tab.filter)) {
        SearchContent.Browse -> searchBrowseItems(
            tab, discover, moods, moodsExpanded, onToggleMoods, filtersFloat,
            library, actions, onRefreshDiscover, onOpenArtist, onOpenAlbum, onOpenMood,
        )
        SearchContent.History -> {
            searchTitleItem()
            if (!filtersFloat) searchFiltersItem(tab)
            searchHistoryItems(searchHistory, onPick = { tab.query = it }, onRemove = onRemoveSearch, onClear = onClearSearches)
        }
        SearchContent.LyricsPrompt -> {
            searchTitleItem()
            if (!filtersFloat) searchFiltersItem(tab)
            item(key = "lyric-search-prompt") {
                BrowseNoticeCard(
                    eyebrow = appString(Res.string.search_filter_lyrics),
                    message = appString(Res.string.search_lyrics_prompt),
                )
            }
        }
        SearchContent.Results -> {
            if (!filtersFloat) searchFiltersItem(tab)
            searchResultItems(tab, library, actions, onRecordSearch, onOpenArtist, onOpenAlbum, onOpenPlaylist)
        }
    }
}

private fun LazyListScope.searchTitleItem() {
    item(key = "title-Search") {
        Text(
            appString(Res.string.nav_search),
            style = browseDisplayTitleStyle(),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
        )
    }
}

private fun LazyListScope.searchFiltersItem(tab: SearchTabState) {
    item(key = "search-filters") {
        SearchFilterChips(selected = tab.filter, onSelect = { tab.filter = it })
    }
}

private fun LazyListScope.searchBrowseItems(
    tab: SearchTabState,
    discover: DiscoverUiState,
    moods: List<MoodChip>,
    moodsExpanded: Boolean,
    onToggleMoods: () -> Unit,
    filtersFloat: Boolean,
    library: LibraryState,
    actions: LibraryActions,
    onRefreshDiscover: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenMood: (MoodChip) -> Unit,
) {
    searchTitleItem()
    if (!filtersFloat) searchFiltersItem(tab)
    discoverSection(discover, library, actions, onRefreshDiscover, onOpenArtist, onOpenAlbum)
    if (moods.isNotEmpty()) {
        item(key = "search-moods-title") { ShelfTitle(title = appString(Res.string.home_moods_title)) }
        moodTiles(moods = moods, expanded = moodsExpanded, onToggle = onToggleMoods, onOpen = onOpenMood)
    }
}

private fun LazyListScope.searchResultItems(
    tab: SearchTabState,
    library: LibraryState,
    actions: LibraryActions,
    onRecordSearch: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
) {
    when (tab.filter) {
        SearchFilter.Songs -> searchResults(tab.search, library, actions, tab::retry, tab::loadMore, onRecordSearch)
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
        SearchFilter.Artists -> artistSearchResults(tab.artistSearch, onOpenArtist, tab::retry, tab::loadMore, onRecordSearch)
        SearchFilter.Albums -> albumSearchResults(tab.albumSearch, onOpenAlbum, tab::retry, tab::loadMore, onRecordSearch)
        SearchFilter.Playlists -> playlistSearchResults(tab.playlistSearch, onOpenPlaylist, tab::retry, tab::loadMore, onRecordSearch)
    }
}
