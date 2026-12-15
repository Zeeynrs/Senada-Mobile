package senada.app.tabs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.LocalPlatformContext
import org.jetbrains.compose.resources.StringResource
import senada.app.ArtworkAccentCache
import senada.app.LibraryActions
import senada.app.NewPlaylistDialog
import senada.app.PlaylistCover
import senada.app.appPlural
import senada.app.appString
import senada.app.fetchArtworkAccent
import senada.app.minTouchTarget
import senada.app.selectPlaylistCover
import senada.app.shell.ProfileAvatar
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.library.FollowedArtist
import senada.library.PlaylistSummary
import senada.resources.Res
import senada.resources.a11y_artist_named
import senada.resources.a11y_open_playlist_menu
import senada.resources.a11y_playlist_named_count
import senada.resources.action_open
import senada.resources.library_artists_loading
import senada.resources.library_filter_all
import senada.resources.library_filter_artists
import senada.resources.library_filter_imported
import senada.resources.library_filter_playlists
import senada.resources.library_shelf_see_all_a11y
import senada.resources.library_shortcut_favorites
import senada.resources.library_shortcut_history
import senada.resources.library_shortcut_offline
import senada.resources.playlist_create_title
import senada.resources.song_count

private val PageHorizontalMargin = 16.dp
private val PlaylistSleeveSize = 110.dp
private val PlaylistDiscSize = PlaylistSleeveSize * 0.90f
private val PlaylistDiscPeek = 40.dp
private val PlaylistShelfItemWidth = PlaylistSleeveSize + PlaylistDiscPeek
private val PlaylistDiscOffsetX = PlaylistShelfItemWidth - PlaylistDiscSize
private val PlaylistDiscOffsetY = (PlaylistSleeveSize - PlaylistDiscSize) / 2f
private val PlaylistShelfGap = 16.dp
private val ArtistCircleSize = 64.dp
private val ArtistRowGap = 14.dp
private const val ARTIST_LOADING_COUNT = 3
private const val ACCENT_ARTWORK_PX = 96

private val ShortcutPillInactive = Color.White.copy(alpha = 0.08f)
private val FavoritePillBrush = Brush.linearGradient(listOf(Color(0xFFE13D64), Color(0xFFB81856)))
private val ArtistPlaceholderFill = Color.White.copy(alpha = 0.10f)
private val EmptySleeveFill = Color.White.copy(alpha = 0.06f)
private val EmptySleeveBorder = Color.White.copy(alpha = 0.16f)
private val SleeveShadowOuter = Color.Black.copy(alpha = 0.14f)
private val SleeveShadowMid = Color.Black.copy(alpha = 0.22f)
private val SleeveShadowInner = Color.Black.copy(alpha = 0.28f)

private val libraryShelfAccentCache = ArtworkAccentCache()

/** URL sampul pertama untuk mencari warna label piringan, atau null bila belum ada sampul. */
internal fun PlaylistCover.primaryArtworkUrl(): String? = when (this) {
    PlaylistCover.Placeholder -> null
    is PlaylistCover.Single -> artworkUrl
    is PlaylistCover.Mosaic -> artworkUrls.firstOrNull()
}

/** Satu item rak playlist beserta sampulnya yang sudah dihitung agar rak tidak recomposed saat data lain berubah. */
@Immutable
internal data class PlaylistShelfEntry(
    val playlist: PlaylistSummary,
    val cover: PlaylistCover,
)

/** Daftar immutable item rak playlist (maksimal [LIBRARY_SHELF_LIMIT]) untuk [LibraryPlaylistShelf]. */
@Immutable
internal data class PlaylistShelfItems(
    val items: List<PlaylistShelfEntry>,
)

internal fun playlistShelfItems(
    playlists: List<PlaylistSummary>,
    playlistCovers: Map<String, List<String>>,
): PlaylistShelfItems = PlaylistShelfItems(
    shelfItems(playlists).map { playlist ->
        PlaylistShelfEntry(
            playlist = playlist,
            cover = selectPlaylistCover(playlistCovers[playlist.id].orEmpty()),
        )
    },
)

/**
 * Tampilan Semua di Koleksi: deret pil pintasan, rak playlist dengan piringan mengintip,
 * dan deret foto bulat artis yang diikuti.
 */
internal fun LazyListScope.libraryShelfOverview(
    playlistShelf: PlaylistShelfItems,
    artists: List<FollowedArtist>?,
    actions: LibraryActions,
    onSection: (LibraryFilter) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (FollowedArtist) -> Unit,
) {
    item(key = "library-shortcut-pills") {
        LibraryShortcutPillsRow(onSection = onSection, modifier = Modifier.padding(top = 6.dp))
    }
    item(key = "library-playlists-header") {
        LibraryShelfHeader(
            title = appString(Res.string.library_filter_playlists),
            onSeeAll = { onSection(LibraryFilter.Playlists) },
            modifier = Modifier.padding(top = 14.dp),
        )
    }
    item(key = "library-playlists-shelf") {
        LibraryPlaylistShelf(
            items = playlistShelf,
            actions = actions,
            onOpenPlaylist = onOpenPlaylist,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    libraryArtistsShelfSection(artists = artists, onSection = onSection, onOpenArtist = onOpenArtist)
}

private fun LazyListScope.libraryArtistsShelfSection(
    artists: List<FollowedArtist>?,
    onSection: (LibraryFilter) -> Unit,
    onOpenArtist: (FollowedArtist) -> Unit,
) {
    if (artists != null && artists.isEmpty()) return
    item(key = "library-artists-header") {
        LibraryShelfHeader(
            title = appString(Res.string.library_filter_artists),
            onSeeAll = if (artists != null) ({ onSection(LibraryFilter.Artists) }) else null,
            modifier = Modifier.padding(top = 18.dp),
        )
    }
    if (artists == null) {
        item(key = "library-artists-loading") {
            LibraryArtistLoadingRow(modifier = Modifier.padding(top = 8.dp))
        }
    } else {
        item(key = "library-artists-shelf") {
            LibraryArtistShelf(
                artists = artists,
                onOpenArtist = onOpenArtist,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Melebarkan rak melampaui margin halaman [LazyColumn] agar daftar bisa digeser sampai tepi layar. */
private fun Modifier.fullBleedHorizontal(margin: Dp = PageHorizontalMargin): Modifier =
    layout { measurable, constraints ->
        val marginPx = margin.roundToPx()
        val width = constraints.maxWidth + marginPx * 2
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) {
            placeable.place(x = -marginPx, y = 0)
        }
    }

@Composable
private fun LibraryShortcutPillsRow(
    onSection: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pills = remember {
        listOf(
            ShortcutPillSpec(LibraryFilter.Favorites, Res.string.library_shortcut_favorites, SenadaIcons.HeartFilled, highlighted = true),
            ShortcutPillSpec(LibraryFilter.Offline, Res.string.library_shortcut_offline, SenadaIcons.Download),
            ShortcutPillSpec(LibraryFilter.History, Res.string.library_shortcut_history, SenadaIcons.Clock),
            ShortcutPillSpec(LibraryFilter.Imported, Res.string.library_filter_imported, SenadaIcons.Import),
        )
    }
    Row(
        modifier = modifier
            .fullBleedHorizontal()
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PageHorizontalMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (pill in pills) {
            key(pill.filter) {
                val onClick = remember(onSection, pill.filter) { { onSection(pill.filter) } }
                LibraryShortcutPill(pill = pill, onClick = onClick)
            }
        }
    }
}

@Immutable
private data class ShortcutPillSpec(
    val filter: LibraryFilter,
    val labelRes: StringResource,
    val icon: ImageVector,
    val highlighted: Boolean = false,
)

@Composable
private fun LibraryShortcutPill(pill: ShortcutPillSpec, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = appString(pill.labelRes)
    val openLabel = appString(Res.string.action_open)
    val contentColor = if (pill.highlighted) Color.White else MaterialTheme.colorScheme.onSurface
    val backgroundModifier = if (pill.highlighted) {
        Modifier.background(FavoritePillBrush, CircleShape)
    } else {
        Modifier.background(ShortcutPillInactive, CircleShape)
    }
    Box(
        modifier = Modifier
            .minTouchTarget()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = label }
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clip(CircleShape)
                .then(backgroundModifier)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = pill.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun LibraryShelfHeader(
    title: String,
    onSeeAll: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = homeSectionTitleStyle().copy(fontSize = 18.sp, letterSpacing = (-0.2).sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
        )
        if (onSeeAll != null) {
            val seeAllDesc = appString(Res.string.library_shelf_see_all_a11y, title)
            Box(
                modifier = Modifier
                    .minTouchTarget()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onSeeAll)
                    .semantics { contentDescription = seeAllDesc }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = appString(Res.string.library_filter_all),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun LibraryPlaylistShelf(
    items: PlaylistShelfItems,
    actions: LibraryActions,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fullBleedHorizontal().fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = PageHorizontalMargin),
        horizontalArrangement = Arrangement.spacedBy(PlaylistShelfGap),
    ) {
        if (items.items.isEmpty()) {
            item(key = "library-playlist-create-sleeve") {
                CreatePlaylistSleeve(actions = actions)
            }
        } else {
            items(items.items, key = { "shelf-playlist-${it.playlist.id}" }) { entry ->
                PlaylistVinylSleeveItem(
                    entry = entry,
                    actions = actions,
                    onOpenPlaylist = onOpenPlaylist,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistVinylSleeveItem(
    entry: PlaylistShelfEntry,
    actions: LibraryActions,
    onOpenPlaylist: (String) -> Unit,
) {
    val playlist = entry.playlist
    val cover = entry.cover
    var menuOpen by remember(playlist.id) { mutableStateOf(false) }
    val onOpen = remember(onOpenPlaylist, playlist.id) { { onOpenPlaylist(playlist.id) } }
    val onLongClick = remember(playlist.id) { { menuOpen = true } }
    val onDismissMenu = remember(playlist.id) { { menuOpen = false } }
    val accent = rememberPlaylistAccent(cover.primaryArtworkUrl())
    val countText = appPlural(Res.plurals.song_count, playlist.trackCount.coerceAtLeast(0), playlist.trackCount.coerceAtLeast(0))
    val a11yDesc = appString(Res.string.a11y_playlist_named_count, playlist.name, countText)
    val openLabel = appString(Res.string.action_open)
    val menuLabel = appString(Res.string.a11y_open_playlist_menu, playlist.name)
    Column(
        modifier = Modifier
            .width(PlaylistShelfItemWidth)
            .minTouchTarget()
            .combinedClickable(
                onClickLabel = openLabel,
                onLongClickLabel = menuLabel,
                role = Role.Button,
                onClick = onOpen,
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = a11yDesc },
    ) {
        PlaylistVinylArtwork(cover = cover, accent = accent)
        Spacer(Modifier.height(8.dp))
        PlaylistSleeveLabels(title = playlist.name, countText = countText)
    }
    PlaylistMenu(
        playlist = playlist,
        expanded = menuOpen,
        onDismiss = onDismissMenu,
        actions = actions,
        cover = cover,
        onOpenPlaylist = onOpen,
    )
}

@Composable
private fun PlaylistVinylArtwork(cover: PlaylistCover, accent: Color?) {
    val coverRadius = LocalSenadaLook.current.listCoverRadius
    val coverShape = remember(coverRadius) { RoundedCornerShape(coverRadius) }
    Box(modifier = Modifier.size(width = PlaylistShelfItemWidth, height = PlaylistSleeveSize)) {
        VinylRecord(
            labelColor = accent,
            modifier = Modifier
                .offset(x = PlaylistDiscOffsetX, y = PlaylistDiscOffsetY)
                .size(PlaylistDiscSize),
        )
        Box(
            modifier = Modifier
                .size(PlaylistSleeveSize)
                .graphicsLayer {}
                .drawCachedSleeveShadow(coverRadius),
        ) {
            PlaylistRowCover(
                cover = cover,
                size = PlaylistSleeveSize,
                shape = coverShape,
                imageSize = 280,
                iconSize = 36.dp,
            )
        }
    }
}

/** Menggambar bayangan lembut sampul yang di-cache agar geser rak tidak menghitung shadow 3D per bingkai. */
private fun Modifier.drawCachedSleeveShadow(cornerRadius: Dp): Modifier = drawWithCache {
    val baseCorner = cornerRadius.toPx()
    val outerSpread = 4.dp.toPx()
    val midSpread = 2.dp.toPx()
    val innerSpread = 0.5.dp.toPx()
    val outerTopLeft = Offset(-outerSpread + 2.dp.toPx(), -outerSpread + 4.dp.toPx())
    val outerSize = Size(size.width + outerSpread * 2f, size.height + outerSpread * 2f)
    val outerCorner = CornerRadius(baseCorner + outerSpread)
    val midTopLeft = Offset(-midSpread + 1.5.dp.toPx(), -midSpread + 3.dp.toPx())
    val midSize = Size(size.width + midSpread * 2f, size.height + midSpread * 2f)
    val midCorner = CornerRadius(baseCorner + midSpread)
    val innerTopLeft = Offset(-innerSpread + 1.dp.toPx(), -innerSpread + 2.dp.toPx())
    val innerSize = Size(size.width + innerSpread * 2f, size.height + innerSpread * 2f)
    val innerCorner = CornerRadius(baseCorner + innerSpread)
    onDrawBehind {
        drawRoundRect(color = SleeveShadowOuter, topLeft = outerTopLeft, size = outerSize, cornerRadius = outerCorner)
        drawRoundRect(color = SleeveShadowMid, topLeft = midTopLeft, size = midSize, cornerRadius = midCorner)
        drawRoundRect(color = SleeveShadowInner, topLeft = innerTopLeft, size = innerSize, cornerRadius = innerCorner)
    }
}

@Composable
private fun PlaylistSleeveLabels(title: String, countText: String) {
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    Column(modifier = Modifier.width(PlaylistSleeveSize + 20.dp).clearAndSetSemantics {}) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (largeFont) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = countText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
            color = Color.White.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CreatePlaylistSleeve(actions: LibraryActions) {
    var creating by remember { mutableStateOf(false) }
    val createLabel = appString(Res.string.playlist_create_title)
    val coverShape = RoundedCornerShape(LocalSenadaLook.current.listCoverRadius)
    Column(
        modifier = Modifier
            .width(PlaylistSleeveSize)
            .minTouchTarget()
            .clip(coverShape)
            .clickable(role = Role.Button, onClick = { creating = true })
            .semantics { contentDescription = createLabel },
    ) {
        Box(
            modifier = Modifier
                .size(PlaylistSleeveSize)
                .clip(coverShape)
                .background(EmptySleeveFill)
                .border(1.dp, EmptySleeveBorder, coverShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SenadaIcons.Add,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = createLabel,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
    if (creating) {
        NewPlaylistDialog(actions = actions, onDismiss = { creating = false })
    }
}

@Composable
private fun LibraryArtistLoadingRow(modifier: Modifier = Modifier) {
    val loadingDesc = appString(Res.string.library_artists_loading)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = loadingDesc
                liveRegion = LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(ArtistRowGap),
    ) {
        repeat(ARTIST_LOADING_COUNT) {
            Box(
                modifier = Modifier
                    .size(ArtistCircleSize)
                    .clip(CircleShape)
                    .background(ArtistPlaceholderFill),
            )
        }
    }
}

@Composable
private fun LibraryArtistShelf(
    artists: List<FollowedArtist>,
    onOpenArtist: (FollowedArtist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleArtists = remember(artists) { shelfItems(artists) }
    LazyRow(
        modifier = modifier.fullBleedHorizontal().fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = PageHorizontalMargin),
        horizontalArrangement = Arrangement.spacedBy(ArtistRowGap),
    ) {
        items(visibleArtists, key = { "shelf-artist-${it.id}" }) { artist ->
            ArtistShelfCircle(artist = artist, onOpenArtist = onOpenArtist)
        }
    }
}

@Composable
private fun ArtistShelfCircle(artist: FollowedArtist, onOpenArtist: (FollowedArtist) -> Unit) {
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val tileWidth = if (largeFont) 92.dp else 72.dp
    val openLabel = appString(Res.string.action_open)
    val artistDesc = appString(Res.string.a11y_artist_named, artist.name)
    val url = artist.artworkUrl
    val cover = remember(url) { url?.takeIf(String::isNotBlank)?.let { resizeGoogleArtwork(it, 160) } }
    val onClick = remember(onOpenArtist, artist) { { onOpenArtist(artist) } }
    Column(
        modifier = Modifier
            .width(tileWidth)
            .minTouchTarget()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = artistDesc },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileAvatar(artist.name, size = ArtistCircleSize, borderWidth = 0.dp, photoModel = cover)
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = if (largeFont) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun rememberPlaylistAccent(artworkUrl: String?): Color? {
    val context = LocalPlatformContext.current
    val cleanUrl = artworkUrl?.takeIf(String::isNotBlank)
    var loaded by remember(cleanUrl) { mutableStateOf(cleanUrl?.let(libraryShelfAccentCache::peek)) }
    if (cleanUrl != null && !libraryShelfAccentCache.contains(cleanUrl)) {
        LaunchedEffect(cleanUrl, context) {
            loaded = libraryShelfAccentCache.get(cleanUrl) {
                fetchArtworkAccent(context, resizeGoogleArtwork(cleanUrl, ACCENT_ARTWORK_PX))
            }
        }
    }
    return loaded
}
