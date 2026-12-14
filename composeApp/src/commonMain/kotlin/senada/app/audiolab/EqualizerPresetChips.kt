package senada.app.audiolab

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.settings.SettingsChip
import senada.audio.AudioEffects
import senada.audio.EqPreset
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_delete
import senada.resources.eq_delete_preset_a11y
import senada.resources.eq_delete_preset_message
import senada.resources.eq_delete_preset_title
import senada.resources.eq_more_a11y

@Composable
internal fun EqualizerPresetChips(
    effects: AudioEffects,
    enabled: Boolean,
    onSelect: (EqPreset) -> Unit,
    scrollable: Boolean,
    onDeleteCustom: ((String) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
) {
    val language = LocalAppLanguage.current
    val items = remember(effects, language) { presetChipItems(effects, language) }
    val presetsById = remember(effects) { effects.allPresets().associateBy { it.id } }
    var pendingDelete by remember { mutableStateOf<EqPreset?>(null) }
    val content: @Composable () -> Unit = {
        PresetChipsContent(
            items = items,
            presetsById = presetsById,
            enabled = enabled,
            onSelect = onSelect,
            onRequestDelete = if (onDeleteCustom != null) { preset -> pendingDelete = preset } else null,
            onMore = onMore,
        )
    }
    if (scrollable) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            content()
        }
    }
    val target = pendingDelete
    if (target != null && onDeleteCustom != null) {
        DeletePresetDialog(
            presetName = target.name,
            onConfirm = {
                onDeleteCustom(target.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun PresetChipsContent(
    items: List<PresetChipItem>,
    presetsById: Map<String, EqPreset>,
    enabled: Boolean,
    onSelect: (EqPreset) -> Unit,
    onRequestDelete: ((EqPreset) -> Unit)?,
    onMore: (() -> Unit)?,
) {
    for (item in items) {
        val preset = presetsById[item.id]
        val canDelete = onRequestDelete != null && item.deletable && preset != null
        SettingsChip(
            label = item.label,
            selected = item.selected,
            enabled = enabled,
            onClick = { if (!item.custom && preset != null) onSelect(preset) },
            onLongClick = if (canDelete) { { onRequestDelete(preset) } } else null,
            onLongClickLabel = if (canDelete) appString(Res.string.eq_delete_preset_a11y, item.label) else null,
        )
    }
    if (onMore != null) {
        SettingsChip(
            label = "⋯",
            selected = false,
            enabled = enabled,
            onClick = onMore,
            contentDescription = appString(Res.string.eq_more_a11y),
        )
    }
}

@Composable
private fun DeletePresetDialog(
    presetName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(Res.string.eq_delete_preset_title), modifier = Modifier.semantics { heading() }) },
        text = { Text(appString(Res.string.eq_delete_preset_message, presetName)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.minTouchTarget()) {
                Text(appString(Res.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minTouchTarget()) {
                Text(appString(Res.string.action_cancel))
            }
        },
    )
}
