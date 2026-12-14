package senada.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import senada.app.appString
import senada.app.theme.MonoLabel
import senada.resources.Res
import senada.resources.lyrics_preview_heading

private val PreviewPadding = 12.dp
private const val LARGE_FONT_SCALE = 1.5f

@Composable
internal fun SettingsPreview(
    caption: String?,
    summary: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    SettingsGlassSurface(
        shape = SettingsPanelShape,
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = summary },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(PreviewPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsPreviewHeader(caption)
            Box(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsPreviewHeader(caption: String?) {
    val heading = appString(Res.string.lyrics_preview_heading)
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    if (largeFont) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MonoLabel(heading)
            if (!caption.isNullOrBlank()) MonoLabel(caption)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoLabel(heading)
            if (!caption.isNullOrBlank()) {
                MonoLabel(caption, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
