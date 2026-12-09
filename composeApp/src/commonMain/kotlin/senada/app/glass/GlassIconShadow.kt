package senada.app.glass

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import senada.app.theme.LocalSenadaLook

@Composable
internal fun Modifier.glassIconShadow(icon: ImageVector, tint: Color = LocalContentColor.current): Modifier {
    if (glassRendering(LocalSenadaLook.current.glass, LocalLiquidState.current != null) != GlassRendering.Liquid) {
        return this
    }
    return then(remember(icon, tint) { cachedGlassIconShadow() })
}

private fun cachedGlassIconShadow(): Modifier = Modifier.drawWithCache {
    if (size.minDimension < 1f) return@drawWithCache onDrawWithContent { drawContent() }

    val shadow = GlassStyle.contentShadow
    val radius = shadow.blurRadius.dp.toPx()
    val blur = BlurEffect(radius, radius, TileMode.Decal)
    if (!blur.isSupported()) return@drawWithCache onDrawWithContent { drawContent() }

    val shadowLayer = obtainGraphicsLayer()
    shadowLayer.colorFilter = ColorFilter.tint(shadow.color, BlendMode.SrcIn)
    shadowLayer.renderEffect = blur
    // Size changes rebuild this cache, and a different vector or tint replaces the modifier.
    var recorded = false
    onDrawWithContent {
        if (!recorded) {
            shadowLayer.record { this@onDrawWithContent.drawContent() }
            recorded = true
        }
        drawLayer(shadowLayer)
        drawContent()
    }
}
