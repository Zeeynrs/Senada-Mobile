package senada.app.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.appString
import senada.app.glass.GlassIconButton
import senada.app.glass.GlassKind
import senada.app.glass.GlassPanel
import senada.app.glass.LocalLiquidState
import senada.app.minTouchTarget
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.playback.PlaybackController
import senada.playback.SleepTimerState
import senada.resources.Res
import senada.resources.action_close
import senada.resources.appearance_full_view_theme_title
import senada.resources.library_filter_favorites
import senada.resources.library_filter_history
import senada.resources.library_imported_title
import senada.resources.library_offline_title
import senada.resources.nav_search
import senada.resources.player_audiolab_button
import senada.resources.player_from_heading
import senada.resources.player_lyrics_button
import senada.resources.player_now_playing
import senada.resources.player_queue_button
import senada.resources.route_most_played

@Composable
internal fun NowPlayingGlassScope(content: @Composable (source: Modifier) -> Unit) {
    val liquid = if (LocalSenadaLook.current.glass) rememberLiquidState() else null
    val source = remember(liquid) { if (liquid == null) Modifier else Modifier.liquefiable(liquid) }
    CompositionLocalProvider(LocalLiquidState provides liquid) { content(source) }
}

@Composable
internal fun GlassCapsule(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    GlassPanel(CircleShape, modifier.fillMaxWidth().height(52.dp)) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
internal fun PlayerPlayButton(icon: ImageVector, label: String, scale: Float, enabled: Boolean, onClick: () -> Unit) {
    GlassIconButton(
        onClick, label, Modifier.size((76.dp * scale).coerceAtLeast(48.dp)),
        size = 68.dp * scale, kind = GlassKind.Lens, enabled = enabled,
    ) {
        Icon(
            icon, null, Modifier.size(icon.defaultWidth * scale, icon.defaultHeight * scale),
            tint = Color.White.copy(alpha = if (enabled) 1f else .38f),
        )
    }
}

@Composable
internal fun NowPlayingGlassIcon(
    icon: ImageVector,
    label: String,
    size: Dp,
    scale: Float,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    tint: Color = PlayerWhite,
    onClick: () -> Unit,
) {
    GlassIconButton(onClick, label, modifier, selected = active, size = size, enabled = enabled) {
        PlayerActionIcon(icon, scale, tint, active, enabled)
    }
}

@Composable
internal fun PlayerCapsuleIcon(
    icon: ImageVector,
    label: String,
    scale: Float,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.minTouchTarget().clickable(role = Role.Button, onClick = onClick).semantics {
            contentDescription = label
            if (active) selected = true
        },
        contentAlignment = Alignment.Center,
    ) {
        PlayerActionIcon(icon, scale, PlayerWhite, active, enabled = true)
    }
}

@Composable
private fun PlayerActionIcon(icon: ImageVector, scale: Float, tint: Color, active: Boolean, enabled: Boolean) {
    val color = if (active) MaterialTheme.colorScheme.primary else tint
    val marker = playerActiveMarkerColor(active, color)
    Box(Modifier.size(32.dp * scale).background(marker, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp * scale), tint = if (enabled) color else color.copy(alpha = .38f))
    }
}

@Composable
internal fun PlayerBottomControls(
    timer: SleepTimerState,
    canStopAfterTrack: Boolean,
    playback: PlaybackController,
    scale: Float,
    modifier: Modifier,
    onLyrics: () -> Unit,
    onOpenAudioLab: () -> Unit,
    onQueue: () -> Unit,
) {
    GlassCapsule(modifier.height((52.dp * scale).coerceAtLeast(48.dp))) {
        PlayerCapsuleIcon(NowPlayingIcons.Lyrics, appString(Res.string.player_lyrics_button), scale, onClick = onLyrics)
        SleepTimerButton(timer, canStopAfterTrack, playback, scale, glass = false)
        PlayerCapsuleIcon(NowPlayingIcons.AudioLab, appString(Res.string.player_audiolab_button), scale, onClick = onOpenAudioLab)
        PlayerCapsuleIcon(NowPlayingIcons.Queue, appString(Res.string.player_queue_button), scale, onClick = onQueue)
    }
}

@Composable
internal fun PlayerHeader(
    sourceTitle: String?,
    sourceDescription: String?,
    scale: Float,
    safeTop: Dp,
    source: Modifier,
    onClose: () -> Unit,
    onTheme: () -> Unit,
) {
    val top = maxOf(safeTop, 26.dp * scale)
    val title = sourceTitle ?: appString(Res.string.player_now_playing)
    Box(Modifier.fillMaxWidth().heightIn(min = 112.dp * scale).padding(top = top)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NowPlayingGlassIcon(SenadaIcons.ChevronDown, appString(Res.string.action_close), 40.dp * scale, scale, onClick = onClose)
            Column(
                Modifier.weight(1f).then(source).clearAndSetSemantics {
                    heading()
                    contentDescription = sourceDescription ?: title
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (sourceTitle != null) {
                    Text(
                        appString(Res.string.player_from_heading), color = PlayerWhite.copy(alpha = .60f),
                        fontSize = playerSp(10, scale), lineHeight = playerSp(14, scale),
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    )
                }
                Text(
                    title, color = PlayerWhite, fontSize = playerSp(13, scale), lineHeight = playerSp(17, scale),
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            NowPlayingGlassIcon(
                SenadaIcons.Appearance, appString(Res.string.appearance_full_view_theme_title),
                40.dp * scale, scale, onClick = onTheme,
            )
        }
    }
}

@Composable
internal fun PlaySource?.nowPlayingTitle(): String = when (this) {
    PlaySource.Search -> appString(Res.string.nav_search)
    PlaySource.Favorites -> appString(Res.string.library_filter_favorites)
    PlaySource.History -> appString(Res.string.library_filter_history)
    PlaySource.Imported -> appString(Res.string.library_imported_title)
    PlaySource.Offline -> appString(Res.string.library_offline_title)
    PlaySource.MostPlayed -> appString(Res.string.route_most_played)
    is PlaySource.Playlist -> name
    is PlaySource.Artist -> name
    is PlaySource.Album -> title
    null -> appString(Res.string.player_queue_button)
}
