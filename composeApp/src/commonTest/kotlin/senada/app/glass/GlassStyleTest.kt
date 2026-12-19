package senada.app.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.liquid.internal.LiquidShader

class GlassStyleTest {
    @Test
    fun panelLensSheetValuesMatchSpec() {
        assertEquals(GlassValues(0.26f, 0.5f, 0.1f, 1.0f, Color.Black.copy(alpha = 0.12f)), GlassStyle.values(GlassKind.Panel))
        assertEquals(GlassValues(0.22f, 0.6f, 0.12f, 1.0f, Color.Unspecified), GlassStyle.values(GlassKind.Lens))
        assertEquals(GlassValues(0.12f, 0.45f, 0.08f, 0.55f, Color.Black.copy(alpha = 0.6f)), GlassStyle.values(GlassKind.Sheet))
    }

    @Test
    fun missingLiquidStateRendersSolid() {
        assertEquals(GlassRendering.Solid, glassRendering(transparencyOn = true, hasLiquidState = false))
    }

    @Test
    fun reduceTransparencyRendersSolid() {
        assertEquals(GlassRendering.Solid, glassRendering(transparencyOn = false, hasLiquidState = true))
    }

    @Test
    fun liquidWhenAllowed() {
        assertEquals(GlassRendering.Liquid, glassRendering(transparencyOn = true, hasLiquidState = true))
    }

    @Test
    fun textShadowAppliesOnlyToLiquidPanelAndLens() {
        assertTrue(glassUsesTextShadow(GlassRendering.Liquid, GlassKind.Panel))
        assertTrue(glassUsesTextShadow(GlassRendering.Liquid, GlassKind.Lens))
        assertFalse(glassUsesTextShadow(GlassRendering.Liquid, GlassKind.Sheet))
        assertFalse(glassUsesTextShadow(GlassRendering.Solid, GlassKind.Panel))
        assertFalse(glassUsesTextShadow(GlassRendering.Solid, GlassKind.Lens))
        assertFalse(glassUsesTextShadow(GlassRendering.Solid, GlassKind.Sheet))
    }

    @Test
    fun glassTintAndRimShowOnAnEmptyBackground() {
        assertFalse(LiquidShader.contains("tint.rgb * fragColor.a"), "the tint must not scale with the content behind the glass")
        assertFalse(LiquidShader.contains(") * fragColor.a;"), "the rim must not scale with the content behind the glass")
    }

    @Test
    fun glassUsesKubeSquircleBezelWithSnellRefraction() {
        assertTrue(LiquidShader.contains("const float IOR = 1.5;"), "air to glass at index 1.5")
        assertTrue(LiquidShader.contains("pow(max(1.0 - t * t * t * t, 0.0), 0.25)"), "convex squircle height profile")
        assertTrue(LiquidShader.contains("asin(sin(theta1) / IOR)"), "Snell's law for the refracted angle")
        assertTrue(LiquidShader.contains("const float SPECULAR = 0.55;"))
    }

    @Test
    fun panelsAreLightlyFrostedAndTintedLikeAppleMusic() {
        // A thin frost lets colour from behind fill the glass while refracted text stays readable.
        assertEquals(2.dp, GlassStyle.frost)
        assertEquals(1.6f, GlassStyle.backdropSaturation)
    }
}
