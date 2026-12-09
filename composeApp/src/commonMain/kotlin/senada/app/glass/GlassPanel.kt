package senada.app.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import senada.app.theme.LocalSenadaLook
import senada.liquid.LiquidState
import senada.liquid.liquid

internal val LocalLiquidState = staticCompositionLocalOf<LiquidState?> { null }

@Composable
internal fun GlassPanel(
    shape: Shape,
    modifier: Modifier = Modifier,
    kind: GlassKind = GlassKind.Panel,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = LocalLiquidState.current
    val rendering = glassRendering(LocalSenadaLook.current.glass, state != null)
    val surface = if (state != null && rendering == GlassRendering.Liquid) {
        Modifier.liquidPanel(state, shape, kind)
    } else {
        val fill = if (kind == GlassKind.Sheet) GlassStyle.solidSheetFill else GlassStyle.solidFill
        Modifier.clip(shape).background(fill).border(GlassStyle.solidBorderWidth, GlassStyle.solidBorder, shape)
    }
    val shadow = GlassStyle.contentShadow
    val shadowPx = Shadow(shadow.color, shadow.offset, with(LocalDensity.current) { shadow.blurRadius.dp.toPx() })
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        ProvideTextStyle(TextStyle(shadow = shadowPx)) {
            Box(modifier.then(surface), content = content)
        }
    }
}

private fun Modifier.liquidPanel(state: LiquidState, panelShape: Shape, kind: GlassKind): Modifier {
    val values = GlassStyle.values(kind)
    val panelTint = if (supportsLiquidShader()) values.tint else GlassStyle.backupTint
    return liquid(state) {
        shape = panelShape
        refraction = values.refraction
        curve = values.curve
        dispersion = values.dispersion
        edge = values.edge
        tint = panelTint
        frost = GlassStyle.frost
    }
}
