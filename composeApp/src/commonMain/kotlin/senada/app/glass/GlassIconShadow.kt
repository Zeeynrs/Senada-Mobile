package senada.app.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.dp

internal fun Modifier.glassIconShadow(): Modifier = drawWithCache {
    val shadow = GlassStyle.contentShadow
    val radius = shadow.blurRadius.dp.toPx()
    val blur = BlurEffect(radius, radius, TileMode.Decal)
    if (!blur.isSupported()) return@drawWithCache onDrawWithContent { drawContent() }

    val shadowLayer = obtainGraphicsLayer()
    shadowLayer.colorFilter = ColorFilter.tint(shadow.color, BlendMode.SrcIn)
    shadowLayer.renderEffect = blur
    onDrawWithContent {
        shadowLayer.record { this@onDrawWithContent.drawContent() }
        drawLayer(shadowLayer)
        drawContent()
    }
}
