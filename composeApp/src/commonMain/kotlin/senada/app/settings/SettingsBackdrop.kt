package senada.app.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import senada.liquid.LiquidState
import senada.liquid.liquefiable

private const val HAZE_ALPHA = 0.09f
private const val HAZE_RADIUS_X_FACTOR = 1.2f
private const val HAZE_RADIUS_Y_FACTOR = 0.5f
private const val HAZE_FADE_STOP = 0.7f
private const val HAZE_TOP_OFFSET_FACTOR = 0.05f

internal val LocalSettingsBackdrop = staticCompositionLocalOf<LiquidState?> { null }

@Composable
internal fun SettingsBackdrop(
    listState: LazyListState,
    state: LiquidState?,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (state != null) Modifier.liquefiable(state) else Modifier)
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsHaze(listState = listState)
    }
}

@Composable
internal fun SettingsHaze(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val offset = settingsHazeTranslation(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
                if (offset == null) {
                    alpha = 0f
                } else {
                    alpha = 1f
                    translationY = offset
                }
            },
    ) {
        val rx = size.width * HAZE_RADIUS_X_FACTOR
        val ry = size.height * HAZE_RADIUS_Y_FACTOR
        if (rx <= 0f || ry <= 0f) return@Canvas
        val center = Offset(size.width * 0.5f, -size.height * HAZE_TOP_OFFSET_FACTOR)
        val brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = HAZE_ALPHA),
            HAZE_FADE_STOP to Color.Transparent,
            center = center,
            radius = rx,
        )
        scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
            drawCircle(brush = brush, radius = rx, center = center)
        }
    }
}
