package senada.app.tabs

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.appString
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.app.theme.SenadaPalette
import senada.resources.Res
import senada.resources.a11y_open_now_playing

private const val DISC_DIAMETER_RATIO = 0.90f
private const val DISC_OFFSET_X_RATIO = 0.52f
private const val SLEEVE_ARTWORK_SIZE_PX = 544
internal const val VINYL_LABEL_RADIUS_RATIO = 0.36f
private val DefaultVinylLabelColor = Color(0xFF343038)
private val DefaultStaticVinylLabelColor = Color.White.copy(alpha = 0.30f)

/**
 * Sampul lagu terakhir dengan piringan hitam mengintip keluar ke kanan.
 * Mengetuk sampul atau piringan membuka Sedang diputar.
 */
@Composable
internal fun VinylSleeve(
    artworkUrl: String?,
    accent: Color?,
    sleeveSize: Dp,
    spinning: Boolean,
    hidden: FlightHidden,
    onOpen: () -> Unit,
    onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val discSize = sleeveSize * DISC_DIAMETER_RATIO
    val discOffsetX = sleeveSize * DISC_OFFSET_X_RATIO
    val discOffsetY = (sleeveSize - discSize) / 2f
    val coverShape = RoundedCornerShape(LocalSenadaLook.current.coverRadius)
    val openDesc = appString(Res.string.a11y_open_now_playing)
    val latestBounds = remember { arrayOfNulls<Rect>(2) }
    val reportBounds = {
        val disc = latestBounds[0]
        val sleeve = latestBounds[1]
        if (disc != null && sleeve != null) onSourceBounds(disc, sleeve)
    }

    Box(
        modifier = modifier
            .size(width = discOffsetX + discSize, height = sleeveSize)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = openDesc },
    ) {
        VinylSleeveDisc(accent, spinning, hidden == FlightHidden.Disc, discSize, discOffsetX, discOffsetY) {
            latestBounds[0] = it
            reportBounds()
        }
        VinylSleeveCover(artworkUrl, sleeveSize, coverShape, hidden == FlightHidden.Sleeve) {
            latestBounds[1] = it
            reportBounds()
        }
    }
}

@Composable
private fun VinylSleeveDisc(
    accent: Color?,
    spinning: Boolean,
    hidden: Boolean,
    discSize: Dp,
    offsetX: Dp,
    offsetY: Dp,
    onBounds: (Rect) -> Unit,
) {
    VinylDisc(
        accent = accent,
        spinning = spinning,
        modifier = Modifier
            .offset(x = offsetX, y = offsetY)
            .size(discSize)
            .onGloballyPositioned { coords -> coords.unclippedBoundsInWindow()?.let(onBounds) }
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .clip(CircleShape),
    )
}

@Composable
private fun VinylSleeveCover(
    artworkUrl: String?,
    sleeveSize: Dp,
    coverShape: Shape,
    hidden: Boolean,
    onBounds: (Rect) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(sleeveSize)
            .onGloballyPositioned { coords -> coords.unclippedBoundsInWindow()?.let(onBounds) }
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .shadow(
                elevation = 14.dp,
                shape = coverShape,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.55f),
            )
            .clip(coverShape),
    ) {
        HomeCover(
            modifier = Modifier.fillMaxSize(),
            icon = SenadaIcons.MusicNote,
            artworkUrl = artworkUrl,
            imageSize = SLEEVE_ARTWORK_SIZE_PX,
            iconSize = 44.dp,
        )
    }
}

/** Piringan hitam statis atau berputar pada sudut [rotationDegrees], berbagi gambar alur yang di-cache. */
@Composable
internal fun VinylRecord(
    labelColor: Color?,
    rotationDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val positioned = if (rotationDegrees != 0f) {
        modifier.graphicsLayer { rotationZ = rotationDegrees }
    } else {
        modifier
    }
    Box(modifier = positioned.drawCachedVinylDisc(accent = labelColor ?: DefaultStaticVinylLabelColor))
}

/** Piringan hitam dengan alur, label aksen, dan lubang tengah; berputar hanya saat [spinning] benar. */
@Composable
internal fun VinylDisc(
    accent: Color?,
    spinning: Boolean,
    modifier: Modifier = Modifier,
) {
    val durationMs = LocalSenadaLook.current.durationMillis(VINYL_TURN_MS).coerceAtLeast(1)
    var savedAngle by remember { mutableFloatStateOf(0f) }
    val liveAngle = remember { FloatArray(1) }
    val spinDelta = if (spinning) rememberVinylSpinDelta(durationMs) else null
    if (spinning) {
        DisposableEffect(durationMs) { onDispose { savedAngle = liveAngle[0] } }
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                val angle = if (spinDelta != null) (savedAngle + spinDelta.value) % 360f else savedAngle
                liveAngle[0] = angle
                rotationZ = angle
            }
            .drawCachedVinylDisc(accent = accent),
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

@Composable
private fun rememberVinylSpinDelta(durationMs: Int): State<Float> {
    val transition = rememberInfiniteTransition(label = "VinylSpin")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "VinylAngle",
    )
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
