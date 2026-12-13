package senada.app.detail

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val DetailPagePadding: Dp = 16.dp

internal data class HeroBleedPadding(
    val start: Dp,
    val end: Dp,
)

internal fun heroBleedPadding(
    safeStart: Dp,
    safeEnd: Dp,
    pagePadding: Dp = DetailPagePadding,
): HeroBleedPadding = HeroBleedPadding(
    start = pagePadding + safeStart.coerceAtLeast(0.dp),
    end = pagePadding + safeEnd.coerceAtLeast(0.dp),
)

@Composable
internal fun rememberHeroSafeHorizontal(): HeroBleedPadding {
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    return HeroBleedPadding(
        start = safePadding.calculateStartPadding(layoutDirection),
        end = safePadding.calculateEndPadding(layoutDirection),
    )
}

internal fun Modifier.heroBleed(horizontal: Dp = DetailPagePadding): Modifier =
    heroBleed(start = horizontal, end = horizontal)

internal fun Modifier.heroBleed(start: Dp, end: Dp): Modifier = layout { measurable, constraints ->
    val startPx = start.roundToPx()
    val endPx = end.roundToPx()
    val extraPx = startPx + endPx
    val widenedMax = if (constraints.hasBoundedWidth) constraints.maxWidth + extraPx else constraints.maxWidth
    val widenedMin = if (constraints.hasBoundedWidth && constraints.minWidth > 0) {
        (constraints.minWidth + extraPx).coerceAtMost(widenedMax)
    } else {
        constraints.minWidth
    }
    val placeable = measurable.measure(constraints.copy(minWidth = widenedMin, maxWidth = widenedMax))
    val reportedWidth = if (constraints.hasBoundedWidth) {
        (placeable.width - extraPx).coerceIn(constraints.minWidth, constraints.maxWidth)
    } else {
        placeable.width
    }
    val offsetX = if (layoutDirection == LayoutDirection.Rtl) -endPx else -startPx
    layout(reportedWidth, placeable.height) {
        placeable.place(offsetX, 0)
    }
}
