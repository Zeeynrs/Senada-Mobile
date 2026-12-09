package senada.app.glass

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import kotlin.math.abs

internal fun lensStretch(velocityDpPerSecond: Float): Float =
    (abs(velocityDpPerSecond) / GlassStyle.lensStretchVelocity).coerceAtMost(GlassStyle.lensMaxStretch)

internal fun lensSize(baseWidth: Dp, baseHeight: Dp, stretch: Float): DpSize =
    DpSize(baseWidth * (1f + stretch), baseHeight * (1f - stretch * GlassStyle.lensHeightStretchFactor))

internal fun lensCenterX(target: Dp, lensWidth: Dp, barWidth: Dp, overflow: Dp = GlassStyle.lensOverflow): Dp {
    val inset = minOf(lensWidth / 2f - overflow, barWidth / 2f)
    return target.coerceIn(inset, barWidth - inset)
}

internal fun lensAlphaTarget(selectedIndex: Int?, compact: Boolean): Float =
    if (selectedIndex == null || compact) 0f else 1f
