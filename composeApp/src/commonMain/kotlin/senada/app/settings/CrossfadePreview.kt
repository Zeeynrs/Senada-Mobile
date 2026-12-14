package senada.app.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.clampCrossfadeSeconds
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.model.Track
import senada.resources.Res
import senada.resources.crossfade_seconds
import senada.resources.preview_crossfade_a11y
import senada.resources.preview_crossfade_caption
import senada.resources.preview_crossfade_off
import senada.resources.preview_crossfade_off_a11y
import senada.resources.preview_outro_trimmed
import senada.resources.preview_outro_trimmed_a11y
import senada.resources.preview_tracks_fallback

internal const val PREVIEW_WINDOW_SECONDS = 30
internal const val SONG_A_END = 0.72f
internal const val TRIMMED_END = 0.62f

private val LaneHeight = 30.dp
private val LaneGap = 10.dp
private val LaneTopInset = 4.dp
private val TimelineHeight = LaneTopInset * 2 + LaneHeight * 2 + LaneGap
private val CoverSize = 22.dp
private val CoverShape = RoundedCornerShape(6.dp)
private val OverlapShape = RoundedCornerShape(6.dp)
private val HatchShape = RoundedCornerShape(4.dp)
private val WaveBarWidth = 1.5.dp
private val WaveBarGap = 1.5.dp
private val WaveColor = Color.White.copy(alpha = 0.55f)
private val FooterTextColor = Color.White.copy(alpha = 0.75f)
private const val PREVIEW_TRANSITION_MS = 180
private const val LARGE_FONT_SCALE = 1.5f
private const val WAVE_SEED_A = 7
private const val WAVE_SEED_B = 20

internal data class CrossfadeGeometry(
    val nextStart: Float,
    val overlapStart: Float,
    val overlapEnd: Float,
    val trimStart: Float?,
    val trimEnd: Float?,
)

internal fun crossfadeGeometry(seconds: Int, trimLongOutros: Boolean): CrossfadeGeometry {
    val clamped = clampCrossfadeSeconds(seconds)
    val trimmed = trimLongOutros && clamped > 0
    val end = if (trimmed) TRIMMED_END else SONG_A_END
    val overlapWidth = clamped.toFloat() / PREVIEW_WINDOW_SECONDS.toFloat()
    val start = end - overlapWidth
    return CrossfadeGeometry(
        nextStart = start,
        overlapStart = start,
        overlapEnd = end,
        trimStart = if (trimmed) TRIMMED_END else null,
        trimEnd = if (trimmed) SONG_A_END else null,
    )
}

internal fun truncateTitle(title: String, max: Int = 14): String {
    if (title.length <= max) return title
    return if (max <= 1) title.take(max.coerceAtLeast(0)) else title.take(max - 1) + "…"
}

internal fun previewTrackCaption(current: String?, next: String?, language: AppLanguage): String {
    val a = current?.trim()?.takeIf { it.isNotEmpty() }
    val b = next?.trim()?.takeIf { it.isNotEmpty() }
    if (a == null || b == null) return AppStrings.get(Res.string.preview_tracks_fallback, language)
    return "${truncateTitle(a)} → ${truncateTitle(b)}"
}

internal fun crossfadeSummary(seconds: Int, trimLongOutros: Boolean, language: AppLanguage): String {
    val clamped = clampCrossfadeSeconds(seconds)
    if (clamped == 0) return AppStrings.get(Res.string.preview_crossfade_off_a11y, language)
    val duration = AppStrings.get(Res.string.crossfade_seconds, language, clamped)
    val base = AppStrings.get(Res.string.preview_crossfade_a11y, language, duration)
    return if (trimLongOutros) base + AppStrings.get(Res.string.preview_outro_trimmed_a11y, language) else base
}

internal fun waveformHeights(count: Int, seed: Int): List<Float> {
    if (count <= 0) return emptyList()
    val random = Random(seed)
    return List(count) { i ->
        val r = random.nextFloat()
        val env = 0.3 + 0.7 * sin(PI * (i + 1).toDouble() / (count + 1).toDouble())
        maxOf(0.12f, ((0.35 + 0.65 * r) * env).toFloat()).coerceAtMost(1f)
    }
}

@Composable
internal fun CrossfadePreview(
    seconds: Int,
    trimLongOutros: Boolean,
    current: Track?,
    next: Track?,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val clamped = clampCrossfadeSeconds(seconds)
    val geometry = remember(clamped, trimLongOutros) { crossfadeGeometry(clamped, trimLongOutros) }
    val caption = remember(current?.title, next?.title, language) {
        previewTrackCaption(current?.title, next?.title, language)
    }
    val summary = remember(clamped, trimLongOutros, language) {
        crossfadeSummary(clamped, trimLongOutros, language)
    }
    SettingsPreview(caption = caption, summary = summary, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CrossfadeTimeline(geometry = geometry, hasOverlap = clamped > 0, current = current, next = next)
            CrossfadeFooterLine(seconds = clamped, trimmed = geometry.trimStart != null)
        }
    }
}

@Composable
private fun CrossfadeTimeline(
    geometry: CrossfadeGeometry,
    hasOverlap: Boolean,
    current: Track?,
    next: Track?,
) {
    val look = LocalSenadaLook.current
    val spec = look.tweenOrSnap<Float>(PREVIEW_TRANSITION_MS)
    val nextStart by animateFloatAsState(geometry.nextStart, spec, label = "CrossfadeNextStart")
    val overlapEnd by animateFloatAsState(geometry.overlapEnd, spec, label = "CrossfadeOverlapEnd")
    val overlapAlpha by animateFloatAsState(if (hasOverlap) 1f else 0f, spec, label = "CrossfadeOverlapAlpha")
    val trimAlpha by animateFloatAsState(if (geometry.trimStart != null) 1f else 0f, spec, label = "CrossfadeTrimAlpha")

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(TimelineHeight)) {
        val totalWidth = maxWidth
        CrossfadeLane(
            artworkUrl = current?.artworkUrl,
            seed = WAVE_SEED_A,
            fallbackColors = listOf(Color(0xFF525660), Color(0xFF272A30)),
            startX = 0.dp,
            laneWidth = totalWidth * SONG_A_END,
            topY = LaneTopInset,
        )
        if (trimAlpha > 0.01f) {
            OutroHatchOverlay(
                startX = totalWidth * TRIMMED_END,
                hatchWidth = totalWidth * (SONG_A_END - TRIMMED_END),
                topY = LaneTopInset,
                alpha = trimAlpha,
            )
        }
        CrossfadeLane(
            artworkUrl = next?.artworkUrl,
            seed = WAVE_SEED_B,
            fallbackColors = listOf(Color(0xFF3E424A), Color(0xFF1D1F24)),
            startX = totalWidth * nextStart,
            laneWidth = (totalWidth * (1f - nextStart)).coerceAtLeast(0.dp),
            topY = LaneTopInset + LaneHeight + LaneGap,
        )
        val overlapFraction = (overlapEnd - nextStart).coerceAtLeast(0f)
        if (overlapAlpha > 0.01f && overlapFraction > 0f) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((totalWidth * nextStart).roundToPx(), 0) }
                    .width(totalWidth * overlapFraction)
                    .fillMaxHeight()
                    .clip(OverlapShape)
                    .background(Color.White.copy(alpha = 0.14f * overlapAlpha))
                    .border(1.dp, Color.White.copy(alpha = 0.50f * overlapAlpha), OverlapShape),
            )
        }
    }
}

@Composable
private fun CrossfadeLane(
    artworkUrl: String?,
    seed: Int,
    fallbackColors: List<Color>,
    startX: Dp,
    laneWidth: Dp,
    topY: Dp,
) {
    Row(
        modifier = Modifier
            .offset { IntOffset(startX.roundToPx(), topY.roundToPx()) }
            .width(laneWidth)
            .height(LaneHeight),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CrossfadeCover(artworkUrl = artworkUrl, fallbackColors = fallbackColors)
        CrossfadeWaveform(seed = seed, modifier = Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun CrossfadeCover(artworkUrl: String?, fallbackColors: List<Color>) {
    val gradient = remember(fallbackColors) { Brush.linearGradient(fallbackColors) }
    Box(
        modifier = Modifier
            .size(CoverSize)
            .clip(CoverShape)
            .background(gradient),
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = remember(artworkUrl) { resizeGoogleArtwork(artworkUrl, 120) },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun CrossfadeWaveform(seed: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val barPx = with(density) { WaveBarWidth.toPx() }
        val gapPx = with(density) { WaveBarGap.toPx() }
        val step = (barPx + gapPx).coerceAtLeast(1f)
        val count = ((widthPx + gapPx) / step).toInt().coerceAtLeast(1)
        val heights = remember(count, seed) { waveformHeights(count, seed) }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = CornerRadius(barPx / 2f, barPx / 2f)
            for (i in heights.indices) {
                val x = i * step
                if (x + barPx > size.width + 0.5f) break
                val h = (size.height * heights[i]).coerceAtLeast(barPx)
                drawRoundRect(
                    color = WaveColor,
                    topLeft = Offset(x, (size.height - h) / 2f),
                    size = Size(barPx, h),
                    cornerRadius = radius,
                )
            }
        }
    }
}

@Composable
private fun OutroHatchOverlay(startX: Dp, hatchWidth: Dp, topY: Dp, alpha: Float) {
    Canvas(
        modifier = Modifier
            .offset { IntOffset(startX.roundToPx(), topY.roundToPx()) }
            .width(hatchWidth.coerceAtLeast(0.dp))
            .height(LaneHeight)
            .clip(HatchShape),
    ) {
        clipRect {
            val spacing = 7.dp.toPx()
            val stroke = 2.dp.toPx()
            val color = Color.White.copy(alpha = 0.14f * alpha)
            var x = -size.height
            while (x < size.width + size.height) {
                drawLine(
                    color = color,
                    start = Offset(x, size.height),
                    end = Offset(x + size.height, 0f),
                    strokeWidth = stroke,
                )
                x += spacing
            }
        }
    }
}

@Composable
private fun CrossfadeFooterLine(seconds: Int, trimmed: Boolean) {
    val leftText = if (seconds > 0) {
        appString(Res.string.preview_crossfade_caption, appString(Res.string.crossfade_seconds, seconds))
    } else {
        appString(Res.string.preview_crossfade_off)
    }
    val rightText = if (trimmed) appString(Res.string.preview_outro_trimmed) else null
    val style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 14.sp,
    )
    if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(leftText, style = style, color = FooterTextColor)
            if (rightText != null) Text(rightText, style = style, color = FooterTextColor)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(leftText, style = style, color = FooterTextColor)
            if (rightText != null) Text(rightText, style = style, color = FooterTextColor)
        }
    }
}
