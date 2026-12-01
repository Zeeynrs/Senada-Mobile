package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.shell.CatalogRoute
import senada.app.shell.SenadaIcons
import senada.catalog.PlaylistDetail
import senada.catalog.dailymix.DailyMix
import senada.catalog.dailymix.DailyMixState
import senada.model.Track
import senada.resources.Res
import senada.resources.a11y_open_playlist_named
import senada.resources.daily_mix_artists_more
import senada.resources.daily_mix_cover_number
import senada.resources.daily_mix_loading
import senada.resources.daily_mix_shelf_title
import senada.resources.daily_mix_title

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
                .padding(top = 12.dp),
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.mixes, key = DailyMix::id) { mix ->
                val language = LocalAppLanguage.current
                val title = mix.displayTitle(language)
                val subtitle = mix.subtitle(language)
                val label = appString(Res.string.a11y_open_playlist_named, title)
                val colors = MaterialTheme.colorScheme
                ShelfSquareCard(
                    title = title,
                    subtitle = subtitle,
                    artworkUrl = mix.artworkUrl,
                    fallbackIcon = SenadaIcons.MusicNote,
                    accessibilityLabel = listOf(label, subtitle).joinToString(),
                    onClick = { onOpen(mix) },
                    subtitleMaxLines = 2,
                    badge = {
                        Box(
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp)
                                .background(colors.primary, CircleShape).clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = appString(Res.string.daily_mix_cover_number, mix.titleNumber),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onPrimary,
                            )
                        }
                    },
                )
            }
        }
    }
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
