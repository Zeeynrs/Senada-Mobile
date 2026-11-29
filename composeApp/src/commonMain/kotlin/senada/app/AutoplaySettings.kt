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
import senada.resources.Res
import senada.resources.autoplay_desc
import senada.resources.autoplay_label
import senada.resources.autoplay_title
import senada.resources.state_off
import senada.resources.state_on

@Composable
internal fun AutoplaySection(preferences: AppearancePreferences) {
    val settings = preferences.settings
    val enabled = settings?.autoplay ?: true
    val stateLabel = appString(if (enabled) Res.string.state_on else Res.string.state_off)
    SettingsCard(appString(Res.string.autoplay_title)) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(
                    value = enabled,
                    enabled = settings != null,
                    role = Role.Switch,
                    onValueChange = preferences::setAutoplay,
                )
                .semantics { stateDescription = stateLabel }
                .heightIn(min = 48.dp)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    appString(Res.string.autoplay_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    appString(Res.string.autoplay_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SenadaSwitch(enabled, onCheckedChange = null, enabled = settings != null)
        }
    }
}
