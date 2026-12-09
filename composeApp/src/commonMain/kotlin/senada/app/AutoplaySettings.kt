package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import senada.app.audiolab.AudioLabHorizontalSlider
import senada.resources.Res
import senada.resources.autoplay_desc
import senada.resources.autoplay_label
import senada.resources.autoplay_title
import senada.resources.crossfade_desc
import senada.resources.crossfade_label
import senada.resources.crossfade_seconds
import senada.resources.crossfade_title
import senada.resources.crossfade_trim_outros_desc
import senada.resources.crossfade_trim_outros_label
import senada.resources.skip_unavailable_desc
import senada.resources.skip_unavailable_label
import senada.resources.state_off
import senada.resources.state_on

@Composable
internal fun AutoplaySection(preferences: AppearancePreferences) {
    val settings = preferences.settings
    SettingsCard(appString(Res.string.autoplay_title)) {
        SettingsSwitchRow(
            label = appString(Res.string.autoplay_label),
            description = appString(Res.string.autoplay_desc),
            checked = settings?.autoplay ?: true,
            enabled = settings != null,
            onChange = preferences::setAutoplay,
        )
        SettingsSwitchRow(
            label = appString(Res.string.skip_unavailable_label),
            description = appString(Res.string.skip_unavailable_desc),
            checked = settings?.skipUnavailable ?: true,
            enabled = settings != null,
            onChange = preferences::setSkipUnavailable,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val stateLabel = appString(if (checked) Res.string.state_on else Res.string.state_off)
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = stateLabel }
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SenadaSwitch(checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Lama crossfade antarlagu: 0 (mati) sampai [MAX_CROSSFADE_SECONDS] detik. */
@Composable
internal fun CrossfadeSection(preferences: AppearancePreferences) {
    val settings = preferences.settings
    val seconds = settings?.crossfadeSeconds ?: 0
    val valueLabel = if (seconds == 0) appString(Res.string.state_off) else appString(Res.string.crossfade_seconds, seconds)
    val label = appString(Res.string.crossfade_label)
    SettingsCard(appString(Res.string.crossfade_title)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    appString(Res.string.crossfade_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        AudioLabHorizontalSlider(
            value = seconds.toFloat(),
            valueRange = 0f..MAX_CROSSFADE_SECONDS.toFloat(),
            step = 1f,
            enabled = settings != null,
            contentDescription = label,
            stateDescription = valueLabel,
            onValueChange = { value ->
                val next = value.roundToInt()
                if (next != seconds) preferences.setCrossfadeSeconds(next)
            },
        )
        SettingsSwitchRow(
            label = appString(Res.string.crossfade_trim_outros_label),
            description = appString(Res.string.crossfade_trim_outros_desc),
            checked = settings?.trimLongOutros ?: false,
            enabled = settings != null && seconds > 0,
            onChange = preferences::setTrimLongOutros,
        )
    }
}
