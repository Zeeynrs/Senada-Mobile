package senada.app.nowplaying

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import senada.app.ArtistPickerDialog
import senada.app.LibraryActions
import senada.app.LibraryState
import senada.app.LocalArtworkAccent
import senada.app.PlaybackProgress
import senada.app.SenadaSources
import senada.app.TrackMenu
import senada.app.TrackRow
import senada.app.minTouchTarget
import senada.app.shell.NowPlayingPanelState
import senada.app.shell.SenadaIcons
import senada.app.shell.nowPlayingSwipe
import senada.app.theme.SenadaPalette
import senada.catalog.artistChoicesFor
import senada.catalog.canOpenArtist
import senada.catalog.youtube.resizeGoogleArtwork
import senada.lyrics.LyricsPanel
import senada.playback.PlaybackController
import senada.playback.PlaybackState

@Composable
internal fun NowPlayingScreen(
    state: PlaybackState,
    playback: PlaybackController,
    library: LibraryState,
    actions: LibraryActions,
    screenVisible: Boolean,
    onClose: () -> Unit,
    panel: NowPlayingPanelState,
    immersive: Boolean,
    modifier: Modifier = Modifier,
) {
    val source by PlaySourceState.current.collectAsState()
    val timer by playback.sleepTimerState.collectAsState()
    val track = if (state.audio.selection == null) state.queue.entries.firstOrNull()?.track else state.currentEntry?.track
    val accent = LocalArtworkAccent.current
    var lyricsSelected by rememberSaveable { mutableStateOf(false) }
    var pickingArtist by remember(track?.id) { mutableStateOf(false) }
    val artistChoices = remember(track, actions.canOpenArtists) {
        if (track != null && actions.canOpenArtists && canOpenArtist(track)) artistChoicesFor(track) else emptyList()
    }
    val listState = rememberLazyListState()
    val headerSwipe = Modifier.nowPlayingSwipe(panel, opening = false)
    val contentSwipe = Modifier.nowPlayingSwipe(panel, opening = false) { !listState.canScrollBackward }
    if (immersive) NowPlayingSystemBars()
    MaterialTheme(colorScheme = nowPlayingColorScheme(accent)) {
        val colors = MaterialTheme.colorScheme
        val wash = (accent ?: colors.primary).copy(alpha = 0.24f).compositeOver(colors.background)
        Surface(modifier.fillMaxSize(), color = colors.background) {
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(listOf(wash, colors.background, colors.background)))
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val coverSize = minOf(maxWidth - 40.dp, maxHeight * 0.40f, 420.dp)
                Column(Modifier.fillMaxSize()) {
                    PlayerHeader(
                        sourceLabel = source.label().takeIf { track != null },
                        timerStatus = timer.statusText("mnt"),
                        onClose = onClose,
                        modifier = headerSwipe,
                        timerButton = {
                            SpeedButton(playback)
                            SleepTimerButton(timer, state.audio.canStopAfterTrack, playback)
                        },
                        menu = {
                            if (track != null) TrackMenu(track, library, actions)
                            else PlayerIcon(SenadaIcons.More, "Menu lagu", enabled = false) {}
                        },
                    )
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    ) {
                        item("cover") { Cover(track?.artworkUrl, coverSize, contentSwipe) }
                        item("track") {
                            Row(
                                contentSwipe.fillMaxWidth().padding(top = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        track?.title ?: state.audio.selection?.title ?: "Antrean kosong",
                                        style = MaterialTheme.typography.headlineSmall,
                                        modifier = Modifier.semantics { heading() },
                                    )
                                    if (track != null && track.artists.isNotEmpty()) {
                                        val artistText = track.artists.joinToString()
                                        if (artistChoices.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .minTouchTarget()
                                                    .clip(MaterialTheme.shapes.small)
                                                    .clickable(
                                                        onClickLabel = "Buka artis",
                                                        role = Role.Button,
                                                    ) {
                                                        if (artistChoices.size == 1) {
                                                            actions.openArtist(track, artistChoices.first())
                                                        } else {
                                                            pickingArtist = true
                                                        }
                                                    }
                                                    .padding(vertical = 4.dp)
                                                    .semantics { contentDescription = "Buka artis $artistText" },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    artistText,
                                                    color = colors.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {},
                                                )
                                                Icon(
                                                    imageVector = SenadaIcons.ChevronRight,
                                                    contentDescription = null,
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else {
                                            Text(artistText, color = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                                if (track != null) {
                                    val favorite = track.id in library.favoriteIds
                                    PlayerIcon(
                                        if (favorite) SenadaIcons.HeartFilled else SenadaIcons.Heart,
                                        if (favorite) "Hapus dari favorit" else "Tambah ke favorit",
                                        tint = if (favorite) SenadaPalette.Favorite else colors.onSurface,
                                    ) { actions.toggleFavorite(track) }
                                }
                            }
                            PlaybackStatus(state, onRetry = playback::retry)
                        }
                        item("progress") { PlaybackProgress(state.audio, playback::seekTo) }
                        item("controls") {
                            Spacer(Modifier.height(8.dp))
                            NowPlayingControls(state, playback)
                            Spacer(Modifier.height(20.dp))
                        }
                        item("panels") {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                    .background(colors.surfaceContainer)
                                    .padding(8.dp),
                            ) {
                                listOf("Lirik", "Antrean").forEachIndexed { index, label ->
                                    val showLyrics = index == 0
                                    val selected = lyricsSelected == showLyrics
                                    Tab(
                                        selected = selected,
                                        onClick = { lyricsSelected = showLyrics },
                                        modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.extraLarge)
                                            .background(if (selected) colors.surfaceContainerHighest else Color.Transparent),
                                        selectedContentColor = colors.onSurface,
                                        unselectedContentColor = colors.onSurfaceVariant,
                                        text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                    )
                                }
                            }
                        }
                        if (lyricsSelected || state.queue.entries.isEmpty()) {
                            item("panel-body") {
                                Column(panelBody(last = true)) {
                                    if (!lyricsSelected) Text("Antrean kosong.")
                                    else if (track == null) Text("Lirik tidak tersedia")
                                    else if (screenVisible) LyricsPanel(track, state.audio.positionMs, SenadaSources.lyrics)
                                }
                            }
                        } else {
                            itemsIndexed(state.queue.entries, key = { _, entry -> "entry-${entry.id}" }) { index, entry ->
                                Box(panelBody(last = index == state.queue.entries.lastIndex)) {
                                    val playing = state.audio.isActive && state.audio.selection?.queueEntryId == entry.id
                                    TrackRow(
                                        track = entry.track,
                                        favorite = entry.track.id in library.favoriteIds,
                                        onClick = { playback.playEntry(entry.id) },
                                        playing = playing,
                                    ) {
                                        TrackMenu(
                                            entry.track,
                                            library,
                                            actions,
                                            onRemoveFromQueue = { playback.remove(entry.id) },
                                        )
                                    }
                                }
                            }
                            if (state.extendingQueue) {
                                item("queue-radio") {
                                    Text(
                                        "Mencari lagu serupa…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            .semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (pickingArtist && track != null) {
                ArtistPickerDialog(
                    artists = artistChoices,
                    onPick = { chosen ->
                        pickingArtist = false
                        actions.openArtist(track, chosen)
                    },
                    onDismiss = { pickingArtist = false },
                )
            }
        }
    }
}

/** Ikon sistem mengikuti latar gelap selama layar pemutar terbuka. */
@Composable
internal expect fun NowPlayingSystemBars()

@Composable
private fun panelBody(last: Boolean): Modifier {
    val shape = RoundedCornerShape(bottomStart = if (last) 24.dp else 0.dp, bottomEnd = if (last) 24.dp else 0.dp)
    return Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, shape)
        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = if (last) 12.dp else 4.dp)
}

@Composable
private fun PlayerHeader(
    sourceLabel: String?,
    timerStatus: String?,
    onClose: () -> Unit,
    modifier: Modifier,
    timerButton: @Composable RowScope.() -> Unit,
    menu: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerIcon(SenadaIcons.ChevronDown, "Tutup", onClick = onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                sourceLabel ?: "Sedang diputar",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            if (timerStatus != null) {
                Text(
                    timerStatus,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
        timerButton()
        menu()
    }
}

@Composable
private fun Cover(url: String?, size: Dp, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh))),
            contentAlignment = Alignment.Center,
        ) {
            // Piringan tetap terlihat saat lagu tidak bersampul atau gambar belum dimuat.
            Canvas(Modifier.fillMaxSize(0.74f)) {
                val radius = this.size.minDimension / 2f
                drawCircle(colors.background, radius)
                for (ring in 4..10) {
                    drawCircle(colors.surfaceContainerHigh, radius * ring / 11f, style = Stroke(1.dp.toPx()))
                }
                drawCircle(colors.primary, radius * 0.30f)
                drawCircle(colors.background, radius * 0.05f)
            }
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = remember(url) { resizeGoogleArtwork(url, 960) },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
