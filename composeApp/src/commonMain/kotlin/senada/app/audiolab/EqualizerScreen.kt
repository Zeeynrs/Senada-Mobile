package senada.app.audiolab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.AppStrings
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.glass.GlassSwitch
import senada.app.minTouchTarget
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsPillButton
import senada.app.settings.SettingsSliderRow
import senada.app.settings.settingsItem
import senada.audio.AudioEffects
import senada.audio.AudioEffectsController
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_reset
import senada.resources.action_save
import senada.resources.audiolab_eq_label
import senada.resources.eq_preamp
import senada.resources.eq_preamp_hint
import senada.resources.eq_preset_name_label
import senada.resources.eq_save_preset

private val EqualizerCurveHeight = 200.dp

internal fun LazyListScope.equalizerScreen(
    effects: AudioEffects,
    audioEffects: AudioEffectsController?,
    previousLabel: String,
    onBack: () -> Unit,
) {
    val controlsEnabled = audioEffects != null
    val eq = effects.equalizer

    audioLabPageHeader(
        key = "eq-header",
        title = AppStrings.get(Res.string.audiolab_eq_label),
        previousLabel = previousLabel,
        onBack = onBack,
        titleTrailing = {
            val eqTitle = appString(Res.string.audiolab_eq_label)
            GlassSwitch(
                checked = eq.enabled,
                onCheckedChange = { enabled ->
                    audioEffects?.update { it.copy(equalizer = it.equalizer.copy(enabled = enabled)) }
                },
                enabled = controlsEnabled,
                modifier = Modifier.semantics { contentDescription = eqTitle },
            )
        },
    )
    if (!controlsEnabled) {
        settingsItem(key = "eq-unavailable") { AudioLabUnavailableNotice() }
    }
    settingsItem(key = "eq-curve") {
        EqualizerCurve(
            gains = eq.gains,
            equalizerOn = eq.enabled,
            enabled = controlsEnabled,
            height = EqualizerCurveHeight,
            onBandChange = { index, gain -> audioEffects?.update { updateBandGain(it, index, gain) } },
            modifier = Modifier.bleedHorizontal(),
        )
    }
    settingsItem(key = "eq-presets") {
        EqualizerPresetChips(
            effects = effects,
            enabled = controlsEnabled,
            onSelect = { preset -> audioEffects?.update { selectPreset(it, preset) } },
            scrollable = false,
            onDeleteCustom = { presetId -> audioEffects?.update { deleteCustomPreset(it, presetId) } },
        )
    }
    settingsItem(key = "eq-preamp") {
        EqualizerPreampGroup(
            preamp = eq.preamp,
            enabled = controlsEnabled,
            onPreampChange = { value ->
                val snapped = snapHalfDb(value, -12f, 6f)
                audioEffects?.update { it.copy(equalizer = it.equalizer.copy(preamp = snapped)) }
            },
        )
    }
    settingsItem(key = "eq-actions") {
        EqualizerActionsRow(
            enabled = controlsEnabled,
            onReset = { audioEffects?.update(::resetEqualizer) },
            onSavePreset = { name -> audioEffects?.update { saveCustomPreset(it, name) } },
        )
    }
}

@Composable
private fun EqualizerPreampGroup(
    preamp: Float,
    enabled: Boolean,
    onPreampChange: (Float) -> Unit,
) {
    val language = LocalAppLanguage.current
    val preampLabel = appString(Res.string.eq_preamp)
    SettingsGroup(
        label = preampLabel,
        footer = appString(Res.string.eq_preamp_hint),
    ) {
        SettingsSliderRow(
            title = preampLabel,
            valueLabel = "${formatDb(preamp, language)} dB",
            value = preamp,
            valueRange = -12f..6f,
            step = 0.5f,
            enabled = enabled,
            onChange = onPreampChange,
        )
    }
}

@Composable
private fun EqualizerActionsRow(
    enabled: Boolean,
    onReset: () -> Unit,
    onSavePreset: (String) -> Unit,
) {
    var saveDialogOpen by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsPillButton(
            text = appString(Res.string.action_reset),
            primary = false,
            enabled = enabled,
            onClick = onReset,
        )
        SettingsPillButton(
            text = appString(Res.string.eq_save_preset),
            primary = true,
            enabled = enabled,
            onClick = {
                draftName = ""
                saveDialogOpen = true
            },
        )
    }

    if (saveDialogOpen) {
        SavePresetDialog(
            draftName = draftName,
            onNameChange = { draftName = it },
            onConfirm = {
                onSavePreset(draftName)
                saveDialogOpen = false
            },
            onDismiss = { saveDialogOpen = false },
        )
    }
}

@Composable
private fun SavePresetDialog(
    draftName: String,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(Res.string.eq_save_preset), modifier = Modifier.semantics { heading() }) },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = onNameChange,
                label = { Text(appString(Res.string.eq_preset_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = draftName.trim().isNotEmpty(),
                onClick = onConfirm,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.action_save)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.action_cancel)) }
        },
    )
}
