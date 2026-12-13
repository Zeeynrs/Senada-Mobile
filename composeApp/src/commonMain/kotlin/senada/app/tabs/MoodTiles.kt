package senada.app.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.catalog.MoodChip
import senada.resources.Res
import senada.resources.search_moods_show_all

private val MoodTileShape = RoundedCornerShape(14.dp)
private val MoodTileMinHeight = 64.dp
private val MoodTileCircleRadius = 27.dp
private val MoodTileCircleInset = 13.dp

private val MoodGradients: List<List<Color>> = listOf(
    listOf(Color(0xFFFF6F61), Color(0xFFC2185B)),
    listOf(Color(0xFF4FC3F7), Color(0xFF283593)),
    listOf(Color(0xFFAED581), Color(0xFF2E7D32)),
    listOf(Color(0xFFFFB74D), Color(0xFFE65100)),
    listOf(Color(0xFFBA68C8), Color(0xFF4A148C)),
    listOf(Color(0xFF90A4AE), Color(0xFF37474F)),
)

internal fun LazyListScope.moodTiles(
    moods: List<MoodChip>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (MoodChip) -> Unit,
) {
    val shown = visibleMoods(moods, expanded)
    val rows = shown.chunked(2)
    itemsIndexed(
        items = rows,
        key = { index, pair -> "mood-row-$index-${pair.first().browseId}-${pair.first().params.orEmpty()}" },
    ) { _, pair ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MoodTile(chip = pair[0], onOpen = { onOpen(pair[0]) }, modifier = Modifier.weight(1f))
            if (pair.size > 1) {
                MoodTile(chip = pair[1], onOpen = { onOpen(pair[1]) }, modifier = Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
    if (!expanded && moods.size > MOOD_TILE_LIMIT) {
        item(key = "search-moods-show-all") {
            MoodShowAllButton(onClick = onToggle)
        }
    }
}

@Composable
private fun MoodTile(
    chip: MoodChip,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoodGradients[moodPaletteIndex(chip.title, MoodGradients.size)]
    val label = moodChipAccessibilityLabel(chip, LocalAppLanguage.current)
    Box(
        modifier = modifier
            .heightIn(min = MoodTileMinHeight)
            .clip(MoodTileShape)
            .drawBehind {
                drawRect(Brush.linearGradient(colors = colors, start = Offset.Zero, end = Offset(size.width, size.height)))
                drawRect(Color.Black.copy(alpha = 0.14f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.18f),
                    radius = MoodTileCircleRadius.toPx(),
                    center = Offset(size.width - MoodTileCircleInset.toPx(), size.height - MoodTileCircleInset.toPx()),
                )
            }
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Text(
            text = chip.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun MoodShowAllButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, colors.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(
            text = appString(Res.string.search_moods_show_all),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        )
    }
}
