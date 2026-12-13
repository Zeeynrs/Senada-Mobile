package senada.app.glass

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor

internal fun lensStretch(velocityDpPerSecond: Float): Float =
    (abs(velocityDpPerSecond) / GlassStyle.lensStretchVelocity).coerceAtMost(GlassStyle.lensMaxStretch)

internal fun lensSize(baseWidth: Dp, baseHeight: Dp, stretch: Float): DpSize =
    DpSize(baseWidth * (1f + stretch), baseHeight * (1f - stretch * GlassStyle.lensHeightStretchFactor))

/** The selection lens at rest: one tab wide and the bar's height, minus [inset] on every side, so it sits inside the glass. */
internal fun restingLensSize(tabWidth: Dp, barHeight: Dp, inset: Dp = GlassStyle.lensInset): DpSize =
    DpSize((tabWidth - inset * 2).coerceAtLeast(0.dp), (barHeight - inset * 2).coerceAtLeast(0.dp))

internal fun lensCenterX(target: Dp, lensWidth: Dp, barWidth: Dp, overflow: Dp = GlassStyle.lensOverflow): Dp {
    val inset = minOf(lensWidth / 2f - overflow, barWidth / 2f)
    return target.coerceIn(inset, barWidth - inset)
}

/** The tab under [x], measured from the bar's left edge. Positions outside the bar pick the nearest end tab. */
internal fun tabIndexAt(x: Dp, inset: Dp, tabWidth: Dp, count: Int): Int =
    floor((x - inset) / tabWidth).toInt().coerceIn(0, count - 1)

/** Where the lens sits while a finger drags it: under the finger, but never past the first or last tab's center. */
internal fun dragLensCenter(x: Dp, inset: Dp, tabWidth: Dp, count: Int): Dp =
    x.coerceIn(inset + tabWidth * 0.5f, inset + tabWidth * (count - 0.5f))

internal fun lensAlphaTarget(selectedIndex: Int?, compact: Boolean): Float =
    if (selectedIndex == null || compact) 0f else 1f
