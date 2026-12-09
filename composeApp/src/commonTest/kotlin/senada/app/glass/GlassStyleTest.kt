package senada.app.glass

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlassStyleTest {
    @Test
    fun panelLensSheetValuesMatchSpec() {
        assertEquals(GlassValues(0.2f, 0.5f, 0.1f, 0.55f, Color.Unspecified), GlassStyle.values(GlassKind.Panel))
        assertEquals(GlassValues(0.22f, 0.6f, 0.12f, 0.7f, Color.Unspecified), GlassStyle.values(GlassKind.Lens))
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
}
