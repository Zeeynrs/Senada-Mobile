package senada.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import senada.app.appString
import senada.app.glass.GlassPanel
import senada.app.glass.glassIconShadow
import senada.app.theme.SenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.playback.PlaybackState
import senada.resources.Res
import senada.resources.a11y_open_now_playing
import senada.resources.action_pause
import senada.resources.action_play
import senada.resources.player_next

internal const val LANJUTKAN_MINI_PLAYER_HIDE_THRESHOLD = 0.30f

/** Mini player tampil bila ada yang bisa diputar: antrean berisi lagu, atau sampel uji sedang dipilih. */
internal fun showsMiniPlayer(state: PlaybackState): Boolean =
    state.queue.entries.isNotEmpty() || state.audio.selection != null

/** Pecahan tinggi item (0..1) yang terlihat di dalam viewport daftar. */
internal fun itemVisibleFraction(
    itemOffset: Int,
    itemSize: Int,
    viewportStart: Int,
    viewportEnd: Int,
): Float {
    if (itemSize <= 0) return 0f
    val visibleStart = maxOf(itemOffset, viewportStart)
    val visibleEnd = minOf(itemOffset + itemSize, viewportEnd)
    val visible = (visibleEnd - visibleStart).coerceAtLeast(0)
    return (visible.toFloat() / itemSize.toFloat()).coerceIn(0f, 1f)
}

/** Mini player disembunyikan saat di akar Beranda, kartu Lanjutkan menampilkan Resume, dan terlihat > 30%. */
internal fun miniPlayerShown(
    hasQueue: Boolean,
    onHomeRoot: Boolean,
    lanjutkanVisibleFraction: Float,
    hasLanjutkanResume: Boolean = true,
): Boolean = hasQueue &&
    !(onHomeRoot && hasLanjutkanResume && lanjutkanVisibleFraction > LANJUTKAN_MINI_PLAYER_HIDE_THRESHOLD)

/** Menghitung tampilan mini player dengan derivedStateOf boolean agar guliran Beranda tidak memicu recomposition tiap frame. */
@Composable
internal fun rememberMiniPlayerShown(
    hasQueue: Boolean,
    onHomeRoot: Boolean,
    hasLanjutkanResume: () -> Boolean,
    listState: LazyListState,
): Boolean {
    val shown by remember(hasQueue, onHomeRoot, listState) {
        derivedStateOf {
            val fraction = if (!onHomeRoot) {
                0f
            } else {
                val info = listState.layoutInfo
                if (info.totalItemsCount == 0) {
                    1f
                } else {
                    val item = info.visibleItemsInfo.firstOrNull { it.key == "home-lanjutkan" }
                    if (item == null) 0f
                    else itemVisibleFraction(item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset)
                }
            }
            miniPlayerShown(hasQueue, onHomeRoot, fraction, hasLanjutkanResume())
        }
    }
    return shown
}

/**
 * Lapisan bawah (dock + mini player) dalam lingkup sempit agar perubahan visibilitas mini player
 * saat menggulir melewati kartu Lanjutkan tidak memicu recomposition seluruh AppShell.
 */
@Composable
internal fun BoxScope.ShellBottomOverlay(
    hasQueue: Boolean,
    homePage: Boolean,
    hasLanjutkanResume: () -> Boolean,
    imeVisible: Boolean,
    profileDetail: Boolean,
    listState: LazyListState,
    dockScroll: DockScrollState,
    dockHeight: Dp,
    dockBottomInset: Dp,
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    profileName: String,
    profilePhoto: Any?,
    nowPlayingPanel: NowPlayingPanelState,
    look: SenadaLook,
    miniPlayer: @Composable (compact: Boolean) -> Unit,
) {
    val miniPlayerVisible = rememberMiniPlayerShown(hasQueue, homePage, hasLanjutkanResume, listState)
    val overlay = bottomOverlayVisibility(
        imeVisible = imeVisible,
        profileDetail = profileDetail,
        miniPlayerVisible = miniPlayerVisible,
    )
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
                current = current,
                onSelect = onSelect,
                profileName = profileName,
                profilePhoto = profilePhoto,
                showMiniPlayer = miniPlayerVisible,
                miniPlayer = miniPlayer,
            )
        }
    }
}

/**
 * Mini player mengambang di atas navigasi. Ketuk atau geser ke atas untuk membuka Sedang diputar.
 */
@Composable
internal fun MiniPlayer(
    state: PlaybackState,
    rowHeight: Dp,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val track = state.currentEntry?.track ?: state.queue.entries.firstOrNull()?.track
    val title = track?.title ?: state.audio.selection?.title.orEmpty()
    val subtitle = track?.artists?.joinToString().orEmpty()
    val playing = state.audio.isActive
    val openLabel = appString(Res.string.a11y_open_now_playing)
    val playPauseLabel = appString(if (playing) Res.string.action_pause else Res.string.action_play)
    val nextLabel = appString(Res.string.player_next)
    val artworkSize = if (compact) 34.dp else 40.dp
    GlassPanel(shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .semantics {
                    contentDescription = openLabel
                    customActions = listOf(CustomAccessibilityAction(openLabel) {
                        onOpen()
                        true
                    })
                }
                .heightIn(min = rowHeight)
                .padding(start = 8.dp, end = if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
        ) {
            // Sampul bundar mengisi tinggi pil dengan jarak yang sama di setiap sisi; tanpa sampul tampil ikon lagu.
            Box(
                Modifier.size(artworkSize).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    SenadaIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (compact) 18.dp else 22.dp),
                )
                track?.artworkUrl?.let { url ->
                    AsyncImage(
                        model = remember(url) { resizeGoogleArtwork(url, 144) },
                        contentDescription = null,
                        modifier = Modifier.size(artworkSize),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(shadow = LocalTextStyle.current.shadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact && subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(shadow = LocalTextStyle.current.shadow),
                        color = LocalContentColor.current.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier.semantics { contentDescription = playPauseLabel },
            ) {
                val icon = if (playing) SenadaIcons.Pause else SenadaIcons.Play
                Icon(icon, null, Modifier.size(20.dp).glassIconShadow(icon))
            }
            if (onNext != null && !compact) {
                IconButton(
                    onClick = onNext,
                    enabled = state.canGoNext,
                    modifier = Modifier.semantics { contentDescription = nextLabel },
                ) {
                    Icon(SenadaIcons.MiniNext, null, Modifier.size(22.dp).glassIconShadow(SenadaIcons.MiniNext))
                }
            }
        }
    }
}
