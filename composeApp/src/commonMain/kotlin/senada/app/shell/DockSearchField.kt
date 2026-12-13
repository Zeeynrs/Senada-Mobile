package senada.app.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import senada.app.appString
import senada.app.glass.GlassPanel
import senada.app.glass.glassIconShadow
import senada.app.minTouchTarget
import senada.resources.Res
import senada.resources.nav_search
import senada.resources.search_clear_a11y
import senada.resources.search_field_placeholder
import senada.resources.search_lyrics_field_placeholder

@Composable
internal fun DockSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    lyrics: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val searchLabel = appString(Res.string.nav_search)
    val placeholder = appString(
        if (lyrics) Res.string.search_lyrics_field_placeholder else Res.string.search_field_placeholder,
    )
    GlassPanel(shape = CircleShape, modifier = modifier.fillMaxSize()) {
        val textShadow = LocalTextStyle.current.shadow
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .onFocusChanged { onFocusChange(it.isFocused) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White, shadow = textShadow),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                DockSearchFieldRow(
                    query = query,
                    searchLabel = searchLabel,
                    placeholder = placeholder,
                    onClear = { onQueryChange("") },
                    innerTextField = innerTextField,
                )
            },
        )
    }
}

@Composable
private fun DockSearchFieldRow(
    query: String,
    searchLabel: String,
    placeholder: String,
    onClear: () -> Unit,
    innerTextField: @Composable () -> Unit,
) {
    val iconTint = Color.White.copy(alpha = 0.85f)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = SenadaIcons.Search,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(20.dp)
                .glassIconShadow(SenadaIcons.Search, iconTint)
                .semantics { text = AnnotatedString(searchLabel) },
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge.copy(shadow = LocalTextStyle.current.shadow),
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        }
        if (query.isNotEmpty()) {
            val clearDesc = appString(Res.string.search_clear_a11y)
            IconButton(
                onClick = onClear,
                modifier = Modifier.minTouchTarget().semantics { contentDescription = clearDesc },
            ) {
                Icon(
                    imageVector = SenadaIcons.Close,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp).glassIconShadow(SenadaIcons.Close, iconTint),
                )
            }
        }
    }
}
