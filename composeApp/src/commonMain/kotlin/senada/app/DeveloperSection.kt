package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsInfoRow
import senada.app.settings.SettingsPillButton
import senada.audio.AudioEffects
import senada.audio.AudioEffectsController
import senada.audio.BassBoostSettings
import senada.audio.EqPreset
import senada.audio.EqualizerSettings
import senada.audio.ReverbSettings
import senada.catalog.DemoCatalog
import senada.playback.PlaybackController
import senada.playback.SampleAudioSource
import senada.resources.Res
import senada.resources.developer_audio_sample_label
import senada.resources.developer_play_https
import senada.resources.developer_play_local
import senada.resources.developer_test_effects
import senada.resources.developer_title
import senada.resources.state_active
import senada.resources.state_off

/** Uji audio untuk pengembang: di build debug memutar sampel lokal atau dari HTTPS, di luar antrean. */
@Composable
internal fun DeveloperSection(playback: PlaybackController, audioEffects: AudioEffectsController?) {
    // Sampel audio hanya ada di build debug; build rilis hanya menyisakan uji efek.
    val showSamples = isDebugBuild()
    SettingsGroup(label = appString(Res.string.developer_title)) {
        if (showSamples) {
            SettingsInfoRow(
                title = appString(Res.string.developer_audio_sample_label, DemoCatalog.debugTracks.first().title),
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showSamples) {
                SettingsPillButton(
                    text = appString(Res.string.developer_play_local),
                    onClick = { playback.play(sampleAudioSelection(SampleAudioSource.Local)) },
                )
                SettingsPillButton(
                    text = appString(Res.string.developer_play_https),
                    onClick = { playback.play(sampleAudioSelection(SampleAudioSource.Https)) },
                )
            }
            if (audioEffects != null) {
                DeveloperEffectsTogglePill(audioEffects)
            }
        }
    }
}

@Composable
private fun DeveloperEffectsTogglePill(audioEffects: AudioEffectsController) {
    val current by audioEffects.effects.collectAsState()
    val active = current.copy(customPresets = emptyList()) == DeveloperTestEffects
    val stateLabel = appString(if (active) Res.string.state_active else Res.string.state_off)
    SettingsPillButton(
        text = appString(Res.string.developer_test_effects),
        primary = active,
        onClick = {
            audioEffects.update {
                val next = if (active) AudioEffects() else DeveloperTestEffects
                next.copy(customPresets = it.customPresets)
            }
        },
        modifier = Modifier.semantics { stateDescription = stateLabel },
    )
}

private val DeveloperTestEffects = AudioEffects(
    equalizer = EqPreset.BuiltIns.first { it.id == "bass" }.let { bass ->
        EqualizerSettings(enabled = true, presetId = bass.id, gains = bass.gains)
    },
    bassBoost = BassBoostSettings(enabled = true),
    reverb = ReverbSettings(enabled = true),
    speed = 1.25f,
)
