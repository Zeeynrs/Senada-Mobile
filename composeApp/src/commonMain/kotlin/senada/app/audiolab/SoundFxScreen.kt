package senada.app.audiolab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import senada.app.AppStrings
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.settings.SettingsChoiceRow
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsSliderRow
import senada.app.settings.SettingsSwitchRow
import senada.app.settings.settingsItem
import senada.app.shell.AudioLabRouteDeps
import senada.app.theme.LocalSenadaLook
import senada.audio.BassBoostSettings
import senada.audio.ReverbRoom
import senada.audio.ReverbSettings
import senada.audio.supportsSkipSilence
import senada.resources.Res
import senada.resources.audiolab_fx_label
import senada.resources.audiolab_speed_label
import senada.resources.audiolab_speed_pitch_title
import senada.resources.fx_bass_boost
import senada.resources.fx_bass_boost_desc
import senada.resources.fx_bass_strength
import senada.resources.fx_bass_strength_a11y
import senada.resources.fx_effect_off
import senada.resources.fx_loudness
import senada.resources.fx_loudness_desc
import senada.resources.fx_pitch_lock
import senada.resources.fx_pitch_lock_desc
import senada.resources.fx_reverb
import senada.resources.fx_reverb_desc
import senada.resources.fx_reverb_mix
import senada.resources.fx_reverb_mix_a11y
import senada.resources.fx_reverb_room
import senada.resources.fx_reverb_room_a11y
import senada.resources.fx_reverb_space
import senada.resources.fx_skip_silence
import senada.resources.fx_skip_silence_desc
import senada.resources.settings_group_more

private const val EffectDimmedAlpha = 0.4f
private const val EffectDimAnimationMs = 150

@Composable
private fun rememberEffectControlAlpha(effectEnabled: Boolean): Float {
    val alpha by animateFloatAsState(
        targetValue = if (effectEnabled) 1f else EffectDimmedAlpha,
        animationSpec = LocalSenadaLook.current.tweenOrSnap(EffectDimAnimationMs),
    )
    return alpha
}

/** Indeks item grup "Kecepatan & nada" di LazyColumn halaman Efek suara. */
internal fun soundFxSpeedItemIndex(effectsAvailable: Boolean): Int = if (effectsAvailable) 3 else 4

internal fun LazyListScope.soundFxScreen(deps: AudioLabRouteDeps) {
    val controlsEnabled = deps.effectsAvailable && deps.fullEffects != null
    val effects = deps.effects
    val full = deps.fullEffects

    audioLabPageHeader(
        key = "soundfx-header",
        title = AppStrings.get(Res.string.audiolab_fx_label),
        previousLabel = deps.previousLabel,
        onBack = deps.onBack,
    )
    if (!controlsEnabled) {
        settingsItem(key = "soundfx-unavailable") { AudioLabUnavailableNotice() }
    }
    settingsItem(key = "soundfx-reverb") {
        ReverbGroup(
            reverb = effects.reverb,
            enabled = controlsEnabled,
            onUpdate = { transform -> full?.update { it.copy(reverb = transform(it.reverb)) } },
        )
    }
    settingsItem(key = "soundfx-bass") {
        BassBoostGroup(
            bassBoost = effects.bassBoost,
            enabled = controlsEnabled,
            onToggle = { on -> full?.update { it.copy(bassBoost = it.bassBoost.copy(enabled = on)) } },
            onStrengthChange = { s -> full?.update { it.copy(bassBoost = it.bassBoost.copy(strength = snapPercent(s))) } },
        )
    }
    settingsItem(key = "soundfx-speed") {
        SpeedAndPitchGroup(
            speed = effects.speed,
            pitchLock = effects.pitchLock,
            enabled = controlsEnabled,
            onSpeedSelect = { speed -> full?.update { it.copy(speed = speed) } },
            onPitchLockToggle = { locked -> full?.update { it.copy(pitchLock = locked) } },
        )
    }
    settingsItem(key = "soundfx-other") {
        OtherEffectsGroup(
            loudnessMatch = effects.loudnessMatch,
            loudnessEnabled = deps.loudness != null,
            skipSilence = effects.skipSilence,
            skipSilenceEnabled = controlsEnabled,
            onLoudnessToggle = { on -> deps.loudness?.update { it.copy(loudnessMatch = on) } },
            onSkipSilenceToggle = { on -> full?.update { it.copy(skipSilence = on) } },
        )
    }
}

@Composable
private fun ReverbGroup(
    reverb: ReverbSettings,
    enabled: Boolean,
    onUpdate: ((ReverbSettings) -> ReverbSettings) -> Unit,
) {
    val language = LocalAppLanguage.current
    val controlsAlpha = rememberEffectControlAlpha(reverb.enabled)
    val dim = Modifier.graphicsLayer { alpha = if (enabled) controlsAlpha else 1f }

    SettingsGroup(label = appString(Res.string.fx_reverb)) {
        SettingsSwitchRow(
            title = appString(Res.string.fx_reverb),
            description = appString(Res.string.fx_reverb_desc),
            checked = reverb.enabled,
            enabled = enabled,
            onChange = { on -> onUpdate { it.copy(enabled = on) } },
        )
        Box(modifier = dim) {
            SettingsChoiceRow(
                title = appString(Res.string.fx_reverb_space),
                options = ReverbRoom.entries,
                selected = reverb.room,
                label = { it.label(language) },
                enabled = enabled,
                onSelect = { room -> onUpdate { it.copy(room = room) } },
            )
        }
        Box(modifier = dim) {
            PercentSettingsSliderRow(
                title = appString(Res.string.fx_reverb_mix),
                value = reverb.mix,
                enabled = enabled,
                effectEnabled = reverb.enabled,
                accessibilityLabel = appString(Res.string.fx_reverb_mix_a11y),
                onValueChange = { mix -> onUpdate { it.copy(mix = snapPercent(mix)) } },
            )
        }
        Box(modifier = dim) {
            PercentSettingsSliderRow(
                title = appString(Res.string.fx_reverb_room),
                value = reverb.size,
                enabled = enabled,
                effectEnabled = reverb.enabled,
                accessibilityLabel = appString(Res.string.fx_reverb_room_a11y),
                onValueChange = { size -> onUpdate { it.copy(size = snapPercent(size)) } },
            )
        }
    }
}

@Composable
private fun BassBoostGroup(
    bassBoost: BassBoostSettings,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onStrengthChange: (Float) -> Unit,
) {
    val controlsAlpha = rememberEffectControlAlpha(bassBoost.enabled)
    SettingsGroup(label = appString(Res.string.fx_bass_boost)) {
        SettingsSwitchRow(
            title = appString(Res.string.fx_bass_boost),
            description = appString(Res.string.fx_bass_boost_desc),
            checked = bassBoost.enabled,
            enabled = enabled,
            onChange = onToggle,
        )
        Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) controlsAlpha else 1f }) {
            PercentSettingsSliderRow(
                title = appString(Res.string.fx_bass_strength),
                value = bassBoost.strength,
                enabled = enabled,
                effectEnabled = bassBoost.enabled,
                accessibilityLabel = appString(Res.string.fx_bass_strength_a11y),
                onValueChange = onStrengthChange,
            )
        }
    }
}

@Composable
private fun SpeedAndPitchGroup(
    speed: Float,
    pitchLock: Boolean,
    enabled: Boolean,
    onSpeedSelect: (Float) -> Unit,
    onPitchLockToggle: (Boolean) -> Unit,
) {
    val language = LocalAppLanguage.current
    val selectedSpeed = SpeedChoices.firstOrNull { abs(it - speed) < 0.01f } ?: speed
    SettingsGroup(label = appString(Res.string.audiolab_speed_pitch_title)) {
        SettingsChoiceRow(
            title = appString(Res.string.audiolab_speed_label),
            options = SpeedChoices,
            selected = selectedSpeed,
            label = { formatSpeed(it, language) },
            enabled = enabled,
            onSelect = onSpeedSelect,
        )
        SettingsSwitchRow(
            title = appString(Res.string.fx_pitch_lock),
            description = appString(Res.string.fx_pitch_lock_desc),
            checked = pitchLock,
            enabled = enabled,
            onChange = onPitchLockToggle,
        )
    }
}

@Composable
private fun OtherEffectsGroup(
    loudnessMatch: Boolean,
    loudnessEnabled: Boolean,
    skipSilence: Boolean,
    skipSilenceEnabled: Boolean,
    onLoudnessToggle: (Boolean) -> Unit,
    onSkipSilenceToggle: (Boolean) -> Unit,
) {
    SettingsGroup(label = appString(Res.string.settings_group_more)) {
        SettingsSwitchRow(
            title = appString(Res.string.fx_loudness),
            description = appString(Res.string.fx_loudness_desc),
            checked = loudnessMatch,
            enabled = loudnessEnabled,
            onChange = onLoudnessToggle,
        )
        if (supportsSkipSilence) {
            SettingsSwitchRow(
                title = appString(Res.string.fx_skip_silence),
                description = appString(Res.string.fx_skip_silence_desc),
                checked = skipSilence,
                enabled = skipSilenceEnabled,
                onChange = onSkipSilenceToggle,
            )
        }
    }
}

@Composable
private fun PercentSettingsSliderRow(
    title: String,
    value: Float,
    enabled: Boolean,
    effectEnabled: Boolean,
    accessibilityLabel: String,
    onValueChange: (Float) -> Unit,
) {
    val percent = formatPercent(value)
    val offStateLabel = appString(Res.string.fx_effect_off)
    SettingsSliderRow(
        title = title,
        valueLabel = percent,
        value = value,
        valueRange = 0f..1f,
        step = 0.01f,
        enabled = enabled,
        contentDescription = accessibilityLabel,
        stateDescription = if (effectEnabled) percent else "$percent, $offStateLabel",
        onChange = onValueChange,
    )
}
