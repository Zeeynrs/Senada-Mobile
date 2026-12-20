package senada.app.tabs

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import senada.app.theme.SenadaPalette

internal const val VINYL_LABEL_RADIUS_RATIO = 0.36f
private val DefaultVinylLabelColor = Color(0xFF343038)
private val DefaultStaticVinylLabelColor = Color.White.copy(alpha = 0.30f)

/** Piringan hitam statis dengan layer terpisah, berbagi gambar alur yang di-cache. */
@Composable
internal fun VinylRecord(
    labelColor: Color?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .graphicsLayer {}
            .drawCachedVinylDisc(accent = labelColor ?: DefaultStaticVinylLabelColor),
    )
}

internal fun Modifier.drawCachedVinylDisc(
    accent: Color?,
    labelRadiusRatio: () -> Float = { VINYL_LABEL_RADIUS_RATIO },
): Modifier = drawWithCache {
    val radius = minOf(size.width, size.height) / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    val bodyBrush = if (radius > 0f) {
        Brush.radialGradient(
            colors = listOf(Color(0xFF29282C), Color(0xFF101014), Color(0xFF1D1C21)),
            center = center,
            radius = radius,
        )
    } else null
    val grooveStroke = Stroke(0.65.dp.toPx())
    val rimStroke = Stroke(1.dp.toPx())
    onDrawBehind {
        drawVinylDisc(
            accent = accent,
            center = center,
            radius = radius,
            labelRadiusRatio = labelRadiusRatio(),
            bodyBrush = bodyBrush,
            grooveStroke = grooveStroke,
            rimStroke = rimStroke,
        )
    }
}

/** Menggambar piringan hitam (tanpa lengan/jarum) untuk Beranda maupun lapisan terbang. */
internal fun DrawScope.drawVinylDisc(
    accent: Color?,
    center: Offset = this.center,
    radius: Float = minOf(size.width, size.height) / 2f,
    labelRadiusRatio: Float = VINYL_LABEL_RADIUS_RATIO,
    bodyBrush: Brush? = null,
    grooveStroke: Stroke? = null,
    rimStroke: Stroke? = null,
) {
    if (radius <= 0f) return
    val body = bodyBrush ?: Brush.radialGradient(
        colors = listOf(Color(0xFF29282C), Color(0xFF101014), Color(0xFF1D1C21)),
        center = center,
        radius = radius,
    )
    val groove = grooveStroke ?: Stroke(0.65.dp.toPx())
    val rim = rimStroke ?: Stroke(1.dp.toPx())
    drawCircle(Color.Black.copy(alpha = 0.45f), radius, center + Offset(0f, 3.dp.toPx()))
    drawCircle(brush = body, radius = radius, center = center)
    drawVinylGrooves(center, radius, labelRadiusRatio, groove)
    drawCircle(
        color = Color.White.copy(alpha = 0.21f),
        radius = (radius - 0.8.dp.toPx()).coerceAtLeast(1f),
        center = center,
        style = rim,
    )
    drawVinylCenterLabel(center, radius, labelRadiusRatio, accent, rim)
}

private fun DrawScope.drawVinylGrooves(
    center: Offset,
    radius: Float,
    labelRadiusRatio: Float,
    groove: Stroke,
) {
    val grooveStart = (labelRadiusRatio + 0.09f).coerceAtMost(0.55f)
    val grooveStep = (0.95f - grooveStart) / 18f
    for (index in 0..18) {
        val inset = radius * (grooveStart + index * grooveStep)
        val reflectance = if (index % 5 == 0) 0.14f else 0.06f
        drawCircle(Color.White.copy(alpha = reflectance), inset, center, style = groove)
    }
}

private fun DrawScope.drawVinylCenterLabel(
    center: Offset,
    radius: Float,
    labelRadiusRatio: Float,
    accent: Color?,
    rim: Stroke,
) {
    val labelRadius = radius * labelRadiusRatio
    drawCircle(Color(0xFF08090B), labelRadius + 2.dp.toPx(), center)
    drawCircle(accent ?: DefaultVinylLabelColor, labelRadius, center)
    val arcRadius = labelRadius * 0.68f
    val arcBox = Size(arcRadius * 2f, arcRadius * 2f)
    val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
    val arcStroke = Stroke(width = (labelRadius * 0.09f).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round)
    drawArc(
        color = Color.White.copy(alpha = 0.24f),
        startAngle = -35f,
        sweepAngle = 50f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcBox,
        style = arcStroke,
    )
    drawArc(
        color = Color.White.copy(alpha = 0.14f),
        startAngle = 145f,
        sweepAngle = 50f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcBox,
        style = arcStroke,
    )
    drawCircle(Color.Black.copy(alpha = 0.22f), labelRadius * 0.34f, center, style = rim)
    val holeRadius = (radius * 0.07f).coerceAtLeast(3.dp.toPx())
    drawCircle(SenadaPalette.DarkBackground, holeRadius, center)
}

internal fun LayoutCoordinates.unclippedBoundsInWindow(): Rect? {
    if (!isAttached) return null
    val topLeft = positionInWindow()
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    if (w <= 0f || h <= 0f) return null
    return Rect(topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + h)
}
