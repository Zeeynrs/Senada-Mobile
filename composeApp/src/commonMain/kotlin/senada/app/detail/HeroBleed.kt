package senada.app.detail

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val DetailPagePadding: Dp = 16.dp

internal fun Modifier.heroBleed(horizontal: Dp = DetailPagePadding): Modifier = layout { measurable, constraints ->
    val extraPx = horizontal.roundToPx()
    val widenedMax = if (constraints.hasBoundedWidth) constraints.maxWidth + extraPx * 2 else constraints.maxWidth
    val widenedMin = if (constraints.hasBoundedWidth && constraints.minWidth > 0) {
        (constraints.minWidth + extraPx * 2).coerceAtMost(widenedMax)
    } else {
        constraints.minWidth
    }
    val placeable = measurable.measure(constraints.copy(minWidth = widenedMin, maxWidth = widenedMax))
    val reportedWidth = if (constraints.hasBoundedWidth) {
        (placeable.width - extraPx * 2).coerceIn(constraints.minWidth, constraints.maxWidth)
    } else {
        placeable.width
    }
    layout(reportedWidth, placeable.height) {
        placeable.place(-extraPx, 0)
    }
}
