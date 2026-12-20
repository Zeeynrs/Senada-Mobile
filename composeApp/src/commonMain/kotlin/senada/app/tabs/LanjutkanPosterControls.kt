package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.appString
import senada.app.glass.GlassIconButton
import senada.app.glass.GlassPanel
import senada.app.glass.glassIconShadow
import senada.app.minTouchTarget
import senada.app.playbackTime
import senada.app.shell.SenadaIcons
import senada.resources.Res
import senada.resources.action_pause
import senada.resources.action_play
import senada.resources.offline_find_songs

/** Judul besar, artis, tombol putar kaca, lalu bilah progres dengan waktu berjalan dan sisa waktu. */
@Composable
internal fun LanjutkanPosterDetails(
    state: LanjutkanState.Resume,
    onPlayPause: () -> Unit,
) {
    val artists = lanjutkanSubtitle(state.track, null)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.track.title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), blurRadius = 12f),
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (artists.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = artists,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LanjutkanPlayPauseButton(state.playing, onPlayPause)
        }
        Spacer(Modifier.height(12.dp))
        LanjutkanProgress(state)
    }
}

@Composable
private fun LanjutkanPlayPauseButton(playing: Boolean, onPlayPause: () -> Unit) {
    val label = appString(if (playing) Res.string.action_pause else Res.string.action_play)
    val icon = if (playing) SenadaIcons.Pause else SenadaIcons.Play
    GlassIconButton(onClick = onPlayPause, contentDescription = label, size = 56.dp) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp).glassIconShadow(icon),
        )
    }
}

@Composable
private fun LanjutkanProgress(state: LanjutkanState.Resume) {
    val fraction = state.fraction
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color.White.copy(alpha = 0.22f))
                .drawBehind {
                    val fillWidth = size.width * fraction
                    if (fillWidth > 0f) {
                        val radius = size.height / 2f
                        drawRoundRect(
                            color = Color.White,
                            size = Size(fillWidth, size.height),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    }
                },
        )
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LanjutkanTimeLabel(playbackTime(state.positionMs))
            lanjutkanRemainingTime(state.positionMs, state.durationMs)?.let { LanjutkanTimeLabel(it) }
        }
    }
}

@Composable
private fun LanjutkanTimeLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
        color = Color.White.copy(alpha = 0.70f),
    )
}

@Composable
internal fun WelcomeSearchPill(onClick: () -> Unit) {
    val label = appString(Res.string.offline_find_songs)
    val pillShape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .minTouchTarget()
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(shape = pillShape) {
            Row(
                modifier = Modifier.heightIn(min = 38.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    SenadaIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).glassIconShadow(SenadaIcons.Search),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = LocalTextStyle.current.shadow,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
