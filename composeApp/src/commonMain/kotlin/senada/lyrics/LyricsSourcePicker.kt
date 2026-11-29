package senada.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.SenadaCard
import senada.app.SenadaFilterPill
import senada.app.appString
import senada.model.Track
import senada.resources.Res
import senada.resources.lyrics_source_auto
import senada.resources.lyrics_source_auto_with
import senada.resources.lyrics_source_loading
import senada.resources.lyrics_source_missing
import senada.resources.lyrics_source_none
import senada.resources.lyrics_source_option
import senada.resources.lyrics_source_title
import senada.resources.lyrics_timing_line
import senada.resources.lyrics_timing_text
import senada.resources.lyrics_timing_word

/** Lets the user pin one provider's lyrics for [track]; [selected] null means the automatic choice. */
@Composable
internal fun LyricsSourceSection(
    track: Track,
    repository: LyricsRepository,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    var choices by remember(track.id) { mutableStateOf<LyricsSourceChoices?>(null) }
    LaunchedEffect(track.id, repository) { choices = repository.sourceChoices(track) }
    SenadaCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                appString(Res.string.lyrics_source_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            val loaded = choices
            if (loaded == null) {
                LyricsSourceNote(appString(Res.string.lyrics_source_loading))
            } else {
                LyricsSourcePills(loaded, selected, onSelect)
            }
        }
    }
}

@Composable
private fun LyricsSourcePills(choices: LyricsSourceChoices, selected: String?, onSelect: (String?) -> Unit) {
    val available = choices.options.map { it.sourceId }.toSet()
    // A pin whose provider no longer has lyrics plays the automatic choice, so show that as selected.
    val effective = selected?.takeIf { it in available }
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val automatic = choices.automaticSourceId?.let { appString(Res.string.lyrics_source_auto_with, lyricsSourceName(it)) }
            ?: appString(Res.string.lyrics_source_auto)
        SenadaFilterPill(automatic, effective == null, onClick = { onSelect(null) }, role = Role.RadioButton)
        choices.options.forEach { option ->
            SenadaFilterPill(
                label = appString(Res.string.lyrics_source_option, lyricsSourceName(option.sourceId), option.timing.label()),
                selected = option.sourceId == effective,
                onClick = { onSelect(option.sourceId) },
                role = Role.RadioButton,
            )
        }
    }
    val missing = choices.searchedSourceIds.filterNot { it in available }
    when {
        choices.options.isEmpty() -> LyricsSourceNote(appString(Res.string.lyrics_source_none))
        missing.isNotEmpty() -> LyricsSourceNote(
            appString(Res.string.lyrics_source_missing, missing.joinToString(", ") { lyricsSourceName(it) }),
        )
    }
}

@Composable
private fun LyricsTiming.label(): String = appString(
    when (this) {
        LyricsTiming.Word -> Res.string.lyrics_timing_word
        LyricsTiming.Line -> Res.string.lyrics_timing_line
        LyricsTiming.Text -> Res.string.lyrics_timing_text
    },
)

@Composable
private fun LyricsSourceNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
