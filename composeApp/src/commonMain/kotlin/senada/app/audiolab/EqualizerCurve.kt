package senada.app.audiolab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sqrt
import senada.app.AppLanguage
import senada.app.LocalAppLanguage
import senada.app.theme.SenadaType
import senada.audio.EqPreset

internal val CurveEdgePadding = 40.dp
internal val CurveDeadZone = 24.dp
private val CurveStrokeWidth = 2.5.dp
private val CurvePointRadius = 5.dp
private val CurveDraggedRadius = 7.dp
private val CurveHaloRadius = 10.dp
private val GuideStrokeWidth = 1.dp
private val TopPlotInset = 12.dp
private val BottomPointPadding = 10.dp
private val LabelTopGap = 6.dp
private val WideScreenThreshold = 600.dp

private val GuideColor = Color.White.copy(alpha = 0.08f)
private val LabelColor = Color.White.copy(alpha = 0.50f)
private val GuideGainsDb = listOf(6f, 0f, -6f)

private const val FILL_TOP_ALPHA = 0.30f
private const val HALO_ALPHA = 0.35f
private const val OFF_CURVE_ALPHA = 0.45f
private const val DISABLED_ALPHA = 0.38f
private const val BAND_PROGRESS_STEPS = 47

internal fun Modifier.bleedHorizontal(bleed: Dp = 16.dp): Modifier = layout { measurable, constraints ->
    val wide = !constraints.hasBoundedWidth || constraints.maxWidth >= WideScreenThreshold.roundToPx()
    val bleedPx = if (wide) 0 else bleed.roundToPx()
    val targetWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + bleedPx * 2 else constraints.maxWidth
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = if (constraints.hasBoundedWidth) targetWidth else constraints.minWidth,
            maxWidth = targetWidth,
        ),
    )
    layout(constraints.maxWidth.coerceAtMost(placeable.width), placeable.height) {
        placeable.placeRelative(x = -bleedPx, y = 0)
    }
}

@Composable
internal fun EqualizerCurve(
    gains: List<Float>,
    equalizerOn: Boolean,
    enabled: Boolean,
    height: Dp,
    onBandChange: (index: Int, gainDb: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = SenadaType.monoLabel.copy(fontSize = 9.sp, letterSpacing = 0.em, color = LabelColor)
    val measuredLabels = remember(textMeasurer, labelStyle) {
        EqCurveLabelIndices.map { index -> index to textMeasurer.measure(EqFrequencyLabels[index], labelStyle) }
    }
    val labelHeightPx = measuredLabels.maxOfOrNull { it.second.size.height }?.toFloat() ?: 0f
    val topInsetPx = with(density) { TopPlotInset.toPx() }
    val labelGapPx = with(density) { LabelTopGap.toPx() }
    val bottomInsetPx = labelHeightPx + labelGapPx + with(density) { BottomPointPadding.toPx() }
    val edgePx = with(density) { CurveEdgePadding.toPx() }
    val deadZonePx = with(density) { CurveDeadZone.toPx() }
    val curveAlpha = if (!enabled || equalizerOn) 1f else OFF_CURVE_ALPHA
    var activeBand by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA }
            .curveDragGesture(
                enabled = enabled,
                edgePx = edgePx,
                deadZonePx = deadZonePx,
                topInsetPx = topInsetPx,
                bottomInsetPx = bottomInsetPx,
                onActiveBand = { activeBand = it },
                onBandChange = onBandChange,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawEqualizerCurve(
                gains = gains,
                edgePx = edgePx,
                plotTop = topInsetPx,
                plotBottom = (size.height - bottomInsetPx).coerceAtLeast(topInsetPx + 1f),
                fillBottom = (size.height - labelHeightPx - labelGapPx).coerceAtLeast(topInsetPx + 1f),
                curveAlpha = curveAlpha,
                activeBand = activeBand,
                measuredLabels = measuredLabels,
            )
        }
        CurveAccessibilityOverlay(
            gains = gains,
            enabled = enabled,
            language = language,
            onBandChange = onBandChange,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun Modifier.curveDragGesture(
    enabled: Boolean,
    edgePx: Float,
    deadZonePx: Float,
    topInsetPx: Float,
    bottomInsetPx: Float,
    onActiveBand: (Int?) -> Unit,
    onBandChange: (Int, Float) -> Unit,
): Modifier {
    if (!enabled) return this
    val latestOnBandChange by rememberUpdatedState(onBandChange)
    val latestOnActiveBand by rememberUpdatedState(onActiveBand)
    return pointerInput(edgePx, deadZonePx, topInsetPx, bottomInsetPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val band = eqBandAt(down.position.x, size.width.toFloat(), edgePx, deadZonePx) ?: return@awaitEachGesture
            val plotBottom = (size.height.toFloat() - bottomInsetPx).coerceAtLeast(topInsetPx + 1f)
            var claimed = false
            var lastGain = Float.NaN
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed || !change.pressed) break
                    if (!claimed) {
                        val delta = change.position - down.position
                        when (curveGestureClaim(delta.x, delta.y, viewConfiguration.touchSlop)) {
                            true -> {
                                claimed = true
                                latestOnActiveBand(band)
                            }
                            false -> break
                            null -> continue
                        }
                    }
                    change.consume()
                    val gain = eqYToGain(change.position.y, topInsetPx, plotBottom)
                    if (gain != lastGain) {
                        lastGain = gain
                        latestOnBandChange(band, gain)
                    }
                }
            } finally {
                if (claimed) latestOnActiveBand(null)
            }
        }
    }
}

@Composable
private fun CurveAccessibilityOverlay(
    gains: List<Float>,
    enabled: Boolean,
    language: AppLanguage,
    onBandChange: (Int, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnBandChange by rememberUpdatedState(onBandChange)
    Row(modifier = modifier) {
        for (index in EqPreset.FrequenciesHz.indices) {
            val gain = gains.getOrElse(index) { 0f }.coerceIn(EQ_MIN_DB, EQ_MAX_DB)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics {
                        contentDescription = bandContentDescription(index, gain, language)
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = gain,
                            range = EQ_MIN_DB..EQ_MAX_DB,
                            steps = BAND_PROGRESS_STEPS,
                        )
                        if (enabled) {
                            setProgress { target ->
                                latestOnBandChange(index, snapHalfDb(target, EQ_MIN_DB, EQ_MAX_DB))
                                true
                            }
                        } else {
                            disabled()
                        }
                    },
            )
        }
    }
}

private fun DrawScope.drawEqualizerCurve(
    gains: List<Float>,
    edgePx: Float,
    plotTop: Float,
    plotBottom: Float,
    fillBottom: Float,
    curveAlpha: Float,
    activeBand: Int?,
    measuredLabels: List<Pair<Int, TextLayoutResult>>,
) {
    val guideWidth = GuideStrokeWidth.toPx()
    for (guideDb in GuideGainsDb) {
        val y = eqGainToY(guideDb, plotTop, plotBottom)
        drawLine(GuideColor, Offset(0f, y), Offset(size.width, y), strokeWidth = guideWidth)
    }
    val points = List(EqPreset.FrequenciesHz.size) { index ->
        val gain = gains.getOrElse(index) { 0f }
        Offset(eqBandX(index, size.width, edgePx), eqGainToY(gain, plotTop, plotBottom))
    }
    val (strokePath, fillPath) = buildMonotoneCurvePaths(points, size.width, fillBottom)
    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = FILL_TOP_ALPHA * curveAlpha), Color.Transparent),
            startY = plotTop,
            endY = fillBottom,
        ),
    )
    drawPath(
        path = strokePath,
        color = Color.White.copy(alpha = curveAlpha),
        style = Stroke(width = CurveStrokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawBandPoints(points, activeBand, curveAlpha)
    drawFrequencyLabels(measuredLabels, edgePx)
}

private fun DrawScope.drawBandPoints(points: List<Offset>, activeBand: Int?, curveAlpha: Float) {
    val baseRadius = CurvePointRadius.toPx()
    val draggedRadius = CurveDraggedRadius.toPx()
    val haloRadius = CurveHaloRadius.toPx()
    val pointColor = Color.White.copy(alpha = curveAlpha)
    val haloColor = Color.White.copy(alpha = HALO_ALPHA * curveAlpha)
    for (index in points.indices) {
        val center = points[index]
        if (index == activeBand) {
            drawCircle(color = haloColor, radius = haloRadius, center = center)
            drawCircle(color = pointColor, radius = draggedRadius, center = center)
        } else {
            drawCircle(color = pointColor, radius = baseRadius, center = center)
        }
    }
}

private fun DrawScope.drawFrequencyLabels(
    measuredLabels: List<Pair<Int, TextLayoutResult>>,
    edgePx: Float,
) {
    for ((index, layoutResult) in measuredLabels) {
        val centerX = eqBandX(index, size.width, edgePx)
        val maxLeft = (size.width - layoutResult.size.width).coerceAtLeast(0f)
        val left = (centerX - layoutResult.size.width / 2f).coerceIn(0f, maxLeft)
        val top = (size.height - layoutResult.size.height).coerceAtLeast(0f)
        drawText(layoutResult, topLeft = Offset(left, top))
    }
}

private fun buildMonotoneCurvePaths(
    points: List<Offset>,
    width: Float,
    fillBottom: Float,
): Pair<Path, Path> {
    val ext = buildList(points.size + 2) {
        add(Offset(0f, points.first().y))
        addAll(points)
        add(Offset(width, points.last().y))
    }
    val tangents = monotoneTangents(ext)
    val stroke = Path().apply {
        moveTo(ext.first().x, ext.first().y)
        for (i in 0 until ext.lastIndex) {
            val dx = ext[i + 1].x - ext[i].x
            val c1 = Offset(ext[i].x + dx / 3f, ext[i].y + tangents[i] * dx / 3f)
            val c2 = Offset(ext[i + 1].x - dx / 3f, ext[i + 1].y - tangents[i + 1] * dx / 3f)
            cubicTo(c1.x, c1.y, c2.x, c2.y, ext[i + 1].x, ext[i + 1].y)
        }
    }
    val fill = Path().apply {
        addPath(stroke)
        lineTo(width, fillBottom)
        lineTo(0f, fillBottom)
        close()
    }
    return stroke to fill
}

private fun monotoneTangents(points: List<Offset>): FloatArray {
    val n = points.size
    val secants = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        val dx = points[i + 1].x - points[i].x
        secants[i] = if (dx > 1e-4f) (points[i + 1].y - points[i].y) / dx else 0f
    }
    val tangents = FloatArray(n)
    tangents[0] = secants[0]
    tangents[n - 1] = secants[n - 2]
    for (i in 1 until n - 1) {
        tangents[i] = if (secants[i - 1] * secants[i] <= 0f) 0f else (secants[i - 1] + secants[i]) * 0.5f
    }
    for (i in 0 until n - 1) {
        val s = secants[i]
        if (abs(s) < 1e-6f) {
            tangents[i] = 0f
            tangents[i + 1] = 0f
        } else {
            val a = tangents[i] / s
            val b = tangents[i + 1] / s
            val normSq = a * a + b * b
            if (normSq > 9f) {
                val tau = 3f / sqrt(normSq)
                tangents[i] = tau * a * s
                tangents[i + 1] = tau * b * s
            }
        }
    }
    return tangents
}
