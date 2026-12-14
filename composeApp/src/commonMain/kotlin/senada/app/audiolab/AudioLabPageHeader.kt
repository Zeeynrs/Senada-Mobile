package senada.app.audiolab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import senada.app.settings.SettingsBackPill
import senada.app.settings.settingsItem

private const val LARGE_FONT_SCALE = 1.5f

internal fun LazyListScope.audioLabPageHeader(
    key: String,
    title: String,
    previousLabel: String,
    onBack: () -> Unit,
    topTrailing: (@Composable () -> Unit)? = null,
    titleTrailing: (@Composable () -> Unit)? = null,
) {
    settingsItem(key = key) {
        val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
        Column(modifier = Modifier.fillMaxWidth()) {
            HeaderTopRow(
                previousLabel = previousLabel,
                onBack = onBack,
                largeFont = largeFont,
                topTrailing = topTrailing,
            )
            HeaderTitleRow(
                title = title,
                largeFont = largeFont,
                titleTrailing = titleTrailing,
            )
        }
    }
}

@Composable
private fun HeaderTopRow(
    previousLabel: String,
    onBack: () -> Unit,
    largeFont: Boolean,
    topTrailing: (@Composable () -> Unit)?,
) {
    if (topTrailing == null) {
        SettingsBackPill(label = previousLabel, onClick = onBack)
    } else if (largeFont) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsBackPill(label = previousLabel, onClick = onBack)
            topTrailing()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsBackPill(label = previousLabel, onClick = onBack)
            topTrailing()
        }
    }
}

@Composable
private fun HeaderTitleRow(
    title: String,
    largeFont: Boolean,
    titleTrailing: (@Composable () -> Unit)?,
) {
    val titleModifier = Modifier.semantics { heading() }
    val titleStyle = MaterialTheme.typography.displayMedium.copy(
        fontSize = 40.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.05).em,
    )
    val rowModifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
    if (titleTrailing == null) {
        Text(text = title, style = titleStyle, modifier = rowModifier.then(titleModifier))
    } else if (largeFont) {
        Column(modifier = rowModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = title, style = titleStyle, modifier = titleModifier)
            titleTrailing()
        }
    } else {
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(text = title, style = titleStyle, modifier = Modifier.weight(1f).then(titleModifier))
            titleTrailing()
        }
    }
}
