package senada.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import coil3.compose.LocalPlatformContext
import kotlin.math.roundToInt
import senada.app.AppearancePreferences
import senada.app.MAX_CROSSFADE_SECONDS
import senada.app.appString
import senada.app.dataSaverActive
import senada.app.meteredNetwork
import senada.model.Track
import senada.resources.Res
import senada.resources.autoplay_desc
import senada.resources.autoplay_label
import senada.resources.crossfade_desc
import senada.resources.crossfade_label
import senada.resources.crossfade_seconds
import senada.resources.crossfade_trim_outros_desc
import senada.resources.crossfade_trim_outros_label
import senada.resources.datasaver_active_note
import senada.resources.playback_mobile_data_save
import senada.resources.playback_mobile_data_save_desc
import senada.resources.settings_group_availability_data
import senada.resources.settings_group_flow
import senada.resources.skip_unavailable_desc
import senada.resources.skip_unavailable_label
import senada.resources.state_off

@Composable
internal fun PlaybackSettingsPage(
    preferences: AppearancePreferences,
    current: Track?,
    next: Track?,
) {
    val context = LocalPlatformContext.current
    val metered by remember(context) { meteredNetwork(context) }.collectAsState()
    val settings = preferences.settings
    val ready = settings != null
    val seconds = settings?.crossfadeSeconds ?: 0
    val trimLongOutros = settings?.trimLongOutros ?: false
    val saveMobileData = settings?.saveMobileData == true
    val valueLabel = if (seconds == 0) {
        appString(Res.string.state_off)
    } else {
        appString(Res.string.crossfade_seconds, seconds)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        CrossfadePreview(
            seconds = seconds,
            trimLongOutros = trimLongOutros,
            current = current,
            next = next,
        )
        PlaybackFlowGroup(
            seconds = seconds,
            valueLabel = valueLabel,
            trimLongOutros = trimLongOutros,
            autoplay = settings?.autoplay ?: true,
            enabled = ready,
            preferences = preferences,
        )
        SettingsGroup(
            label = appString(Res.string.settings_group_availability_data),
            footer = if (dataSaverActive(saveMobileData, metered)) appString(Res.string.datasaver_active_note) else null,
            footerLiveRegion = true,
        ) {
            SettingsSwitchRow(
                title = appString(Res.string.skip_unavailable_label),
                description = appString(Res.string.skip_unavailable_desc),
                checked = settings?.skipUnavailable ?: true,
                enabled = ready,
                onChange = preferences::setSkipUnavailable,
            )
            SettingsSwitchRow(
                title = appString(Res.string.playback_mobile_data_save),
                description = appString(Res.string.playback_mobile_data_save_desc),
                checked = saveMobileData,
                enabled = ready,
                onChange = preferences::saveMobileData,
            )
        }
    }
}

@Composable
private fun PlaybackFlowGroup(
    seconds: Int,
    valueLabel: String,
    trimLongOutros: Boolean,
    autoplay: Boolean,
    enabled: Boolean,
    preferences: AppearancePreferences,
) {
    SettingsGroup(label = appString(Res.string.settings_group_flow)) {
        SettingsSliderRow(
            title = appString(Res.string.crossfade_label),
            description = appString(Res.string.crossfade_desc),
            valueLabel = valueLabel,
            value = seconds.toFloat(),
            valueRange = 0f..MAX_CROSSFADE_SECONDS.toFloat(),
            step = 1f,
            enabled = enabled,
            onChange = { value ->
                val next = value.roundToInt()
                if (next != seconds) preferences.setCrossfadeSeconds(next)
            },
        )
        SettingsSwitchRow(
            title = appString(Res.string.crossfade_trim_outros_label),
            description = appString(Res.string.crossfade_trim_outros_desc),
            checked = trimLongOutros,
            enabled = enabled && seconds > 0,
            onChange = preferences::setTrimLongOutros,
        )
        SettingsSwitchRow(
            title = appString(Res.string.autoplay_label),
            description = appString(Res.string.autoplay_desc),
            checked = autoplay,
            enabled = enabled,
            onChange = preferences::setAutoplay,
        )
    }
}
