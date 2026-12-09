package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.LocalAppLanguage
import senada.app.LocalArtworkAccent
import senada.app.appPlural
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.rememberOfflineArtwork
import senada.app.shell.LocalNowPlayingTarget
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.app.theme.SenadaPalette
import senada.app.trackAccessibilityLabel
import senada.catalog.AlbumSummary
import senada.catalog.ArtistSummary
import senada.catalog.HomeItem
import senada.catalog.dailymix.DailyMix
import senada.catalog.dailymix.DailyMixState
import senada.catalog.youtube.resizeGoogleArtwork
import senada.library.RecentHomeItem
import senada.resources.Res
import senada.resources.a11y_play_track
import senada.resources.a11y_playlist_named_count
import senada.resources.action_loading
import senada.resources.action_refresh
import senada.resources.action_retry
import senada.resources.action_see_all
import senada.resources.home_favorites_subtitle
import senada.resources.home_recent_title
import senada.resources.home_refresh_ytm_a11y
import senada.resources.home_retry_ytm_a11y
import senada.resources.home_ytm_loading_1
import senada.resources.home_ytm_loading_2
import senada.resources.label_playlist_count_subtitle
import senada.resources.label_song_singular
import senada.resources.library_filter_favorites
import senada.resources.song_count

private val HomeContentPadding = 20.dp
private val RecentTileSpacing = 10.dp

/** Ikon hati garis untuk kartu Favorit di rak Baru saja diputar. */
private val HomeFavoritesHeartIcon: ImageVector =
    ImageVector.Builder("HomeFavoritesHeart", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M12 20c0 0-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

/**
 * Tab Beranda: Lanjutkan (piringan hitam + sampul), "Baru saja diputar" dengan kartu Favorit
 * di depan, Daily Mix, lalu rak YouTube Music.
 */
internal fun LazyListScope.homeTab(
    library: LibraryState,
    actions: LibraryActions,
    lanjutkan: () -> LanjutkanState,
    flightHidden: () -> FlightHidden = { FlightHidden.None },
    homeCovered: () -> Boolean = { false },
    recentItems: List<RecentHomeItem>,
    homeShelves: HomeShelvesUiState,
    dailyMixes: DailyMixState,
    onLanjutkanPlayPause: () -> Unit,
    onLanjutkanOpen: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onSearch: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenDailyMix: (DailyMix) -> Unit,
    onRefreshHomeShelves: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenCatalogPlaylist: (HomeItem.Playlist) -> Unit,
) {
    val sections = buildHomeSections(
        recentItems = recentItems,
        homeShelves = homeShelves,
    )

    for (section in sections) {
        when (section) {
            HomeSection.Lanjutkan -> {
                item(key = "home-lanjutkan") {
                    val flightTarget = LocalNowPlayingTarget.current
                    DisposableEffect(flightTarget) {
                        onDispose { flightTarget?.clearSource() }
                    }
                    val rawState = lanjutkan()
                    val resolvedState = if (rawState is LanjutkanState.Resume) {
                        val offlineCover = rememberOfflineArtwork(rawState.track.id, actions.downloads)
                        if (offlineCover != null && offlineCover != rawState.track.artworkUrl) {
                            rawState.copy(track = rawState.track.copy(artworkUrl = offlineCover))
                        } else {
                            rawState
                        }
                    } else {
                        rawState
                    }
                    LanjutkanCard(
                        state = resolvedState,
                        accent = LocalArtworkAccent.current,
                        hidden = flightHidden(),
                        onPlayPause = onLanjutkanPlayPause,
                        onOpen = onLanjutkanOpen,
                        onSearch = onSearch,
                        onSourceBounds = onSourceBounds,
                        covered = homeCovered(),
                    )
                }
            }
            is HomeSection.Recent -> {
                item(key = "home-recent-title") {
                    HomeRecentHeader(
                        onSeeAll = onOpenHistory,
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 14.dp, start = HomeContentPadding, end = HomeContentPadding),
                    )
                }
                item(key = "home-recent") {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 10.dp),
                        contentPadding = PaddingValues(horizontal = HomeContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(RecentTileSpacing),
                    ) {
                        item(key = "recent-favorites") {
                            HomeFavoritesTile(onClick = onOpenFavorites)
                        }
                        items(section.items, key = { it.key }) { item ->
                            val language = LocalAppLanguage.current
                            when (item) {
                                is RecentHomeItem.Song -> {
                                    val track = item.track
                                    val favorite = track.id in library.favoriteIds
                                    val subtitle = track.artists
                                        .filter { it.isNotBlank() }
                                        .joinToString()
                                        .ifEmpty { appString(Res.string.label_song_singular) }
                                    HomeRecentTile(
                                        title = track.title,
                                        subtitle = subtitle,
                                        artworkUrl = track.artworkUrl,
                                        fallbackIcon = SenadaIcons.MusicNote,
                                        accessibilityLabel = appString(
                                            Res.string.a11y_play_track,
                                            trackAccessibilityLabel(track, favorite, language),
                                        ),
                                        onClick = { actions.playAll(listOf(track)) },
                                    )
                                }
                                is RecentHomeItem.Playlist -> {
                                    val summary = item.summary
                                    val count = appPlural(Res.plurals.song_count, summary.trackCount, summary.trackCount)
                                    HomeRecentTile(
                                        title = summary.name,
                                        subtitle = appString(Res.string.label_playlist_count_subtitle, count),
                                        artworkUrl = item.artworkUrl,
                                        fallbackIcon = SenadaIcons.Library,
                                        accessibilityLabel = appString(Res.string.a11y_playlist_named_count, summary.name, count),
                                        onClick = { onOpenPlaylist(summary.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HomeSection.DailyMix -> {
                dailyMixShelf(dailyMixes, horizontalPadding = HomeContentPadding, onOpen = onOpenDailyMix)
            }
            HomeSection.YouTubeRefresh -> {
                item(key = "home-yt-refresh") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 16.dp, start = HomeContentPadding, end = HomeContentPadding),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val refreshDesc = appString(Res.string.home_refresh_ytm_a11y)
                        TextButton(
                            onClick = onRefreshHomeShelves,
                            enabled = !homeShelves.loading,
                            modifier = Modifier.minTouchTarget().semantics {
                                contentDescription = refreshDesc
                            },
                        ) {
                            Text(appString(if (homeShelves.loading) Res.string.action_loading else Res.string.action_refresh))
                        }
                    }
                }
            }
            HomeSection.YouTubeDataSaver -> {
                item(key = "home-yt-data-saver") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 20.dp, start = HomeContentPadding, end = HomeContentPadding),
                    ) {
                        HomeDataSaverCard(onLoad = onRefreshHomeShelves)
                    }
                }
            }
            HomeSection.YouTubeLoading -> {
                item(key = "home-yt-loading-1") {
                    ShelfSkeletonRow(
                        statusLabel = appString(Res.string.home_ytm_loading_1),
                        horizontalPadding = HomeContentPadding,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 20.dp),
                    )
                }
                item(key = "home-yt-loading-2") {
                    ShelfSkeletonRow(
                        statusLabel = appString(Res.string.home_ytm_loading_2),
                        horizontalPadding = HomeContentPadding,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 20.dp),
                    )
                }
            }
            is HomeSection.YouTubeError -> {
                item(key = "home-yt-error") {
                    val language = LocalAppLanguage.current
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(top = 20.dp, start = HomeContentPadding, end = HomeContentPadding),
                    ) {
                        QuietNoticeCard(
                            message = section.message(language),
                            actionLabel = appString(Res.string.action_retry),
                            actionDescription = appString(Res.string.home_retry_ytm_a11y),
                            onAction = onRefreshHomeShelves,
                        )
                    }
                }
            }
            is HomeSection.YouTubeShelf -> {
                homeShelfItems(
                    keyPrefix = "home-yt-shelf-${section.index}",
                    shelf = section.shelf,
                    library = library,
                    actions = actions,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenCatalogPlaylist,
                    refreshing = homeShelves.loading,
                    onRefresh = if (section.showRefresh) onRefreshHomeShelves else null,
                    horizontalPadding = HomeContentPadding,
                    sectionTopSpacing = 16.dp,
                    itemSpacing = 12.dp,
                )
            }
        }
    }
}

@Composable
private fun HomeRecentHeader(
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = appString(Res.string.home_recent_title),
            style = homeSectionTitleStyle().copy(fontSize = 17.sp, letterSpacing = (-0.2).sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .minTouchTarget()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onSeeAll)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = appString(Res.string.action_see_all),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HomeRecentTile(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    fallbackIcon: ImageVector,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val tileWidth = if (largeFont) 120.dp else 104.dp
    val coverShape = RoundedCornerShape(LocalSenadaLook.current.listCoverRadius)
    Column(
        modifier = modifier
            .width(tileWidth)
            .minTouchTarget()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = accessibilityLabel
                role = Role.Button
            },
    ) {
        HomeCover(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(coverShape),
            icon = fallbackIcon,
            artworkUrl = artworkUrl,
            imageSize = 256,
        )
        Spacer(Modifier.height(6.dp))
        Column(modifier = Modifier.clearAndSetSemantics {}) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (largeFont) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    ),
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = if (largeFont) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HomeFavoritesTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val tileWidth = if (largeFont) 120.dp else 104.dp
    Column(
        modifier = modifier
            .width(tileWidth)
            .minTouchTarget()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(LocalSenadaLook.current.listCoverRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = HomeFavoritesHeartIcon,
                contentDescription = null,
                tint = SenadaPalette.Favorite,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = appString(Res.string.library_filter_favorites),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (largeFont) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = appString(Res.string.home_favorites_subtitle),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            color = Color.White.copy(alpha = 0.55f),
            maxLines = if (largeFont) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun HomeCover(
    modifier: Modifier,
    icon: ImageVector,
    artworkUrl: String? = null,
    imageSize: Int = 320,
    iconSize: Dp = 32.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    iconColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
) {
    Box(modifier.background(containerColor), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(iconSize))
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = remember(artworkUrl, imageSize) { resizeGoogleArtwork(artworkUrl, imageSize) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}
