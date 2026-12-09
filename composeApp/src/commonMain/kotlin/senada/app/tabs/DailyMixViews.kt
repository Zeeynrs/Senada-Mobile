package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.shell.CatalogRoute
import senada.app.shell.SenadaIcons
import senada.catalog.PlaylistDetail
import senada.catalog.dailymix.DailyMix
import senada.catalog.dailymix.DailyMixState
import senada.model.Track
import senada.resources.Res
import senada.resources.a11y_open_playlist_named
import senada.resources.daily_mix_artists_more
import senada.resources.daily_mix_loading
import senada.resources.daily_mix_shelf_title
import senada.resources.daily_mix_title

private val DailyMixCardWidth = 150.dp
private val DailyMixCardHeight = 190.dp
private val DailyMixCardShape = RoundedCornerShape(20.dp)
private val DailyMixBottomShade = Brush.verticalGradient(
    0.45f to Color.Transparent,
    1.0f to Color.Black.copy(alpha = 0.78f),
)

internal fun DailyMix.displayTitle(language: AppLanguage): String =
    AppStrings.get(Res.string.daily_mix_title, language, titleNumber)

internal fun DailyMix.subtitle(language: AppLanguage): String {
    val names = artists.take(3).joinToString()
    return if (artists.size > 3) AppStrings.get(Res.string.daily_mix_artists_more, language, names) else names
}

/** Rak di bawah riwayat Beranda; tanpa kartu kosong saat pengguna belum punya mix. */
internal fun LazyListScope.dailyMixShelf(
    state: DailyMixState,
    horizontalPadding: Dp,
    onOpen: (DailyMix) -> Unit,
) {
    if (state.mixes.isEmpty()) {
        if (state.loading) {
            item(key = "home-daily-mix-loading") {
                ShelfSkeletonRow(
                    statusLabel = appString(Res.string.daily_mix_loading),
                    horizontalPadding = horizontalPadding,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(top = 16.dp),
                )
            }
        }
        return
    }
    item(key = "home-daily-mix-title") {
        ShelfTitle(
            title = appString(Res.string.daily_mix_shelf_title),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = 16.dp, start = horizontalPadding, end = horizontalPadding),
        )
    }
    item(key = "home-daily-mix-row") {
        LazyRow(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = 10.dp),
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.mixes, key = DailyMix::id) { mix ->
                DailyMixCard(mix = mix, onClick = { onOpen(mix) })
            }
        }
    }
}

@Composable
private fun DailyMixCard(
    mix: DailyMix,
    onClick: () -> Unit,
) {
    val language = LocalAppLanguage.current
    val title = mix.displayTitle(language)
    val subtitle = mix.subtitle(language)
    val label = appString(Res.string.a11y_open_playlist_named, title)
    val covers = remember(mix.id, mix.artworkUrl, mix.tracks) { dailyMixCollageCovers(mix) }

    Box(
        modifier = Modifier
            .width(DailyMixCardWidth)
            .height(DailyMixCardHeight)
            .minTouchTarget()
            .clip(DailyMixCardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = listOf(label, subtitle).filter { it.isNotBlank() }.joinToString()
                role = Role.Button
            },
    ) {
        DailyMixCollage(covers = covers, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(DailyMixBottomShade))
        DailyMixCardLabels(
            title = title,
            subtitle = subtitle,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp)
                .clearAndSetSemantics {},
        )
    }
}

@Composable
private fun DailyMixCardLabels(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DailyMixCollage(
    covers: List<String?>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            HomeCover(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = SenadaIcons.MusicNote,
                artworkUrl = covers[0],
                imageSize = 180,
                iconSize = 20.dp,
            )
            HomeCover(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = SenadaIcons.MusicNote,
                artworkUrl = covers[1],
                imageSize = 180,
                iconSize = 20.dp,
            )
        }
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            HomeCover(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = SenadaIcons.MusicNote,
                artworkUrl = covers[2],
                imageSize = 180,
                iconSize = 20.dp,
            )
            HomeCover(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = SenadaIcons.MusicNote,
                artworkUrl = covers[3],
                imageSize = 180,
                iconSize = 20.dp,
            )
        }
    }
}

private fun dailyMixCollageCovers(mix: DailyMix): List<String?> {
    val distinct = buildList {
        mix.artworkUrl?.takeIf(String::isNotBlank)?.let(::add)
        for (track in mix.tracks) {
            val url = track.artworkUrl?.takeIf(String::isNotBlank) ?: continue
            if (url !in this) {
                add(url)
                if (size == 4) break
            }
        }
    }
    return if (distinct.isEmpty()) List(4) { null } else List(4) { index -> distinct[index % distinct.size] }
}

/** Memakai halaman playlist bersama dengan lagu yang sudah tersimpan di snapshot mix. */
internal fun LazyListScope.dailyMixDetailScreen(
    route: CatalogRoute.DailyMix,
    saveStatus: PlaylistSaveStatus?,
    previousLabel: String,
    language: AppLanguage,
    library: LibraryState,
    actions: LibraryActions,
    onBack: () -> Unit,
    onSave: (String, List<Track>) -> Unit,
    onOpenSavedPlaylist: (String) -> Unit,
) {
    val mix = route.mix
    val title = mix.displayTitle(language)
    val detail = PlaylistDetail(
        id = mix.id,
        title = title,
        owner = mix.subtitle(language),
        artworkUrl = mix.artworkUrl,
        tracks = mix.tracks,
    )
    playlistDetailScreen(
        route = CatalogRoute.Playlist(mix.id, title, artworkUrl = mix.artworkUrl),
        state = CatalogLoadState(routeId = mix.id, data = detail),
        saveStatus = saveStatus,
        onSave = onSave,
        onOpenSavedPlaylist = onOpenSavedPlaylist,
        previousLabel = previousLabel,
        library = library,
        actions = actions,
        onBack = onBack,
        onRetry = {},
        isDailyMix = true,
    )
}
