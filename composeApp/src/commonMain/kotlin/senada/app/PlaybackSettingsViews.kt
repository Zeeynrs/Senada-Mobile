package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import senada.app.nowplaying.speedLabel
import senada.playback.PlaybackController
import senada.playback.crossfadeChoices
import senada.playback.playbackSpeeds

/** Kartu Pemutaran di tab Pengaturan: radio otomatis, lompatan, kenyaringan, crossfade, dan kecepatan. */
@Composable
internal fun PlaybackSection(playback: PlaybackController) {
    val settings by playback.settings.collectAsState()
    SettingsCard("Pemutaran") {
        SettingSwitch(
            title = "Putar otomatis lagu serupa",
            description = "Saat antrean habis, lanjutkan dengan radio dari lagu terakhir.",
            checked = settings.autoplay,
        ) { enabled -> playback.updateSettings { it.copy(autoplay = enabled) } }
        SettingSwitch(
            title = "Lewati lagu yang tidak tersedia",
            description = "Paling banyak 3 lagu berturut-turut. Saat koneksi bermasalah, lagu tidak dilewati.",
            checked = settings.skipUnavailable,
        ) { enabled -> playback.updateSettings { it.copy(skipUnavailable = enabled) } }
        SettingSwitch(
            title = "Samakan volume lagu",
            description = "Lagu yang terlalu keras diredam memakai data kenyaringan YouTube Music.",
            checked = settings.normalizeVolume,
        ) { enabled -> playback.updateSettings { it.copy(normalizeVolume = enabled) } }
        if (playback.supportsSkipSilence) {
            SettingSwitch(
                title = "Lewati bagian senyap",
                description = "Bagian hening di awal, tengah, atau akhir lagu dilompati.",
                checked = settings.skipSilence,
            ) { enabled -> playback.updateSettings { it.copy(skipSilence = enabled) } }
        }
        ChoiceRow(
            title = "Crossfade",
            description = "Lagu berikutnya mulai sambil lagu ini memudar. Tanpa crossfade, lagu tetap berganti tanpa jeda.",
            choices = crossfadeChoices,
            selected = settings.crossfadeSeconds,
            label = { if (it == 0) "Mati" else "$it dtk" },
        ) { seconds -> playback.updateSettings { it.copy(crossfadeSeconds = seconds) } }
        ChoiceRow(
            title = "Kecepatan putar",
            description = null,
            choices = playbackSpeeds,
            selected = settings.speed,
            label = ::speedLabel,
        ) { speed -> playback.updateSettings { it.copy(speed = speed) } }
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = if (checked) "Aktif" else "Nonaktif" }
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    description: String?,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.forEach { choice ->
                FilterChip(
                    selected = choice == selected,
                    onClick = { onSelect(choice) },
                    label = { Text(label(choice)) },
                    modifier = Modifier.minTouchTarget(),
                )
            }
        }
    }
}
