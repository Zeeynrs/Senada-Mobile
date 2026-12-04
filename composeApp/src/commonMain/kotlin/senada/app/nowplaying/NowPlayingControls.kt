package senada.app.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.minTouchTarget
import senada.app.shell.SenadaIcons
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.RepeatMode
import senada.playback.SampleAudioSource
import senada.playback.SampleAudioStatus
import senada.playback.playbackSpeeds

@Composable
internal fun NowPlayingControls(state: PlaybackState, playback: PlaybackController) {
    val audio = state.audio
    val queue = state.queue
    val colors = MaterialTheme.colorScheme
    val (repeatLabel, nextMode) = when (queue.repeatMode) {
        RepeatMode.Off -> "mati" to RepeatMode.All
        RepeatMode.All -> "semua" to RepeatMode.One
        RepeatMode.One -> "satu" to RepeatMode.Off
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerIcon(
            SenadaIcons.Shuffle, if (queue.shuffleEnabled) "Acak: nyala" else "Acak: mati",
            tint = if (queue.shuffleEnabled) colors.primary else colors.onSurfaceVariant,
        ) { playback.setShuffleEnabled(!queue.shuffleEnabled) }
        PlayerIcon(SenadaIcons.Previous, "Sebelumnya", enabled = audio.selection != null, onClick = playback::previous)
        val canPlay = audio.selection != null || queue.entries.isNotEmpty()
        Surface(
            onClick = { if (audio.isActive) playback.pause() else playback.resume() },
            enabled = canPlay,
            shape = CircleShape,
            color = if (canPlay) Color.White else colors.surfaceContainerHighest,
            contentColor = Color.Black,
            modifier = Modifier.size(76.dp).semantics {
                role = Role.Button
                contentDescription = if (audio.isActive) "Jeda" else "Putar"
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (audio.isActive) SenadaIcons.Pause else SenadaIcons.Play, null, Modifier.size(34.dp))
            }
        }
        PlayerIcon(SenadaIcons.Next, "Berikutnya", enabled = state.canGoNext, onClick = playback::next)
        PlayerIcon(
            if (queue.repeatMode == RepeatMode.One) SenadaIcons.RepeatOne else SenadaIcons.Repeat,
            "Ulangi: $repeatLabel",
            tint = if (queue.repeatMode == RepeatMode.Off) colors.onSurfaceVariant else colors.primary,
        ) { playback.setRepeatMode(nextMode) }
    }
}

@Composable
internal fun PlayerIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.minTouchTarget().semantics { contentDescription = label },
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else tint.copy(alpha = 0.38f))
    }
}

@Composable
internal fun PlaybackStatus(state: PlaybackState, onRetry: (() -> Unit)? = null) {
    val status = when (state.audio.status) {
        SampleAudioStatus.Idle -> null
        SampleAudioStatus.Loading -> "Memuat audio…"
        SampleAudioStatus.Playing -> when (state.audio.selection?.source) {
            SampleAudioSource.Local -> "Memutar file lokal"
            SampleAudioSource.Https -> "Memutar dari HTTPS"
            SampleAudioSource.YouTubeMusic -> "Memutar dari YouTube Music"
            null -> null
        }
        SampleAudioStatus.Paused -> "Dijeda"
        SampleAudioStatus.Ended -> "Pemutaran selesai"
        SampleAudioStatus.Failed -> state.problem ?: "Audio gagal diputar. Coba lagi."
    }
    if (status != null) {
        Text(
            status, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    // Masalah jaringan tidak memajukan antrean; pengguna memilih kapan mencoba lagi.
    if (state.audio.status == SampleAudioStatus.Failed && onRetry != null) {
        TextButton(onClick = onRetry, modifier = Modifier.minTouchTarget()) { Text("Coba lagi") }
    }
    val notice = state.notice
    if (notice != null && state.audio.status != SampleAudioStatus.Failed) {
        Text(
            notice, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Tombol kecepatan putar di kepala layar pemutar, misalnya "1,25×". */
@Composable
internal fun SpeedButton(playback: PlaybackController) {
    val settings by playback.settings.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        TextButton(
            onClick = { expanded = true },
            modifier = Modifier.minTouchTarget().semantics {
                contentDescription = "Kecepatan putar ${speedLabel(settings.speed)}"
            },
        ) {
            Text(
                speedLabel(settings.speed),
                style = MaterialTheme.typography.labelLarge,
                color = if (settings.speed == 1f) colors.onSurfaceVariant else colors.primary,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            playbackSpeeds.forEach { speed ->
                DropdownMenuItem(
                    text = { Text(if (speed == 1f) "Normal (1×)" else speedLabel(speed)) },
                    onClick = {
                        playback.updateSettings { it.copy(speed = speed) }
                        expanded = false
                    },
                    modifier = Modifier.minTouchTarget(),
                )
            }
        }
    }
}

internal fun speedLabel(speed: Float): String {
    val hundredths = (speed * 100).roundToInt()
    val whole = hundredths / 100
    val fraction = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
    return if (fraction.isEmpty()) "$whole×" else "$whole,$fraction×"
}
