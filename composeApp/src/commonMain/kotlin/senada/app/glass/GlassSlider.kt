package senada.app.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import senada.app.excludeSystemGestures
import senada.liquid.liquefiable

private val ThumbWidth = 28.dp
private val ThumbHeight = 18.dp

internal data class GlassSliderColors(val fill: Color, val track: Color)

internal fun glassSliderColors() = GlassSliderColors(Color.White, GlassStyle.sliderTrack)

internal fun snapGlassSliderValue(raw: Float, range: ClosedFloatingPointRange<Float>, step: Float): Float {
    val clamped = raw.coerceIn(range)
    if (!step.isFinite() || step <= 0f) return clamped
    val count = ((clamped - range.start) / step).roundToInt()
    return (range.start + count * step).coerceIn(range)
}

@Composable
internal fun GlassSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    enabled: Boolean,
    contentDescription: String,
    stateDescription: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(valueRange)
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0f) (clamped - valueRange.start) / span else 0f
    val steps = if (step.isFinite() && step > 0f) ((span / step).roundToInt() - 1).coerceAtLeast(0) else 0
    val latestOnChange by rememberUpdatedState(onValueChange)
    var dragged by remember { mutableStateOf(false) }
    val update = remember(valueRange, step) {
        { raw: Float -> latestOnChange(snapGlassSliderValue(raw, valueRange, step)) }
    }
    val insetPx = with(LocalDensity.current) { (ThumbWidth / 2).toPx() }
    val gestures = if (enabled) Modifier.sliderGestures(valueRange, insetPx, { dragged = it }, update) else Modifier

    BoxWithConstraints(
        modifier.fillMaxWidth().height(48.dp).excludeSystemGestures()
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .semantics {
                this.contentDescription = contentDescription
                this.stateDescription = stateDescription
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, valueRange, steps)
                if (enabled) {
                    setProgress { target ->
                        update(target)
                        true
                    }
                } else disabled()
            }.then(gestures),
        contentAlignment = AbsoluteAlignment.CenterLeft,
    ) {
        SliderTrack(maxWidth, fraction, enabled && dragged)
    }
}

private fun Modifier.sliderGestures(
    range: ClosedFloatingPointRange<Float>,
    insetPx: Float,
    onDrag: (Boolean) -> Unit,
    update: (Float) -> Unit,
): Modifier {
    fun updateFromX(x: Float, width: Int) {
        val usable = (width - insetPx * 2f).coerceAtLeast(1f)
        val fraction = ((x - insetPx) / usable).coerceIn(0f, 1f)
        update(range.start + fraction * (range.endInclusive - range.start))
    }
    return pointerInput(range, insetPx, update) {
        detectTapGestures { updateFromX(it.x, size.width) }
    }.pointerInput(range, insetPx, update) {
        detectHorizontalDragGestures(
            onDragStart = { offset ->
                onDrag(true)
                updateFromX(offset.x, size.width)
            },
            onDragCancel = { onDrag(false) },
            onDragEnd = { onDrag(false) },
            onHorizontalDrag = { change, _ ->
                change.consume()
                updateFromX(change.position.x, size.width)
            },
        )
    }
}

@Composable
private fun SliderTrack(width: Dp, fraction: Float, dragged: Boolean) {
    val colors = glassSliderColors()
    val center = ThumbWidth / 2 + (width - ThumbWidth).coerceAtLeast(0.dp) * fraction
    val source = rememberControlLiquidState(dragged)
    val track = if (source != null) Modifier.liquefiable(source) else Modifier
    Canvas(Modifier.fillMaxWidth().height(6.dp).then(track)) {
        val corners = CornerRadius(size.height / 2)
        drawRoundRect(colors.track, cornerRadius = corners)
        if (fraction > 0f) drawRoundRect(colors.fill, size = Size(center.toPx(), size.height), cornerRadius = corners)
    }
    val scale by animateFloatAsState(
        if (dragged) GlassStyle.sliderLensWidthScale else 1f, controlLensSpring(), label = "Slider lens",
    )
    val thumbWidth = ThumbWidth * scale
    val thumb = Modifier.absoluteOffset(x = center - thumbWidth / 2).size(thumbWidth, ThumbHeight)
    if (dragged) {
        CompositionLocalProvider(LocalLiquidState provides source) {
            GlassPanel(CircleShape, thumb, GlassKind.Lens) {}
        }
    } else {
        Box(thumb.background(colors.fill, CircleShape))
    }
}
