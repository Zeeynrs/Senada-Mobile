package senada.app.glass

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class GlassControlsTest {
    @Test
    fun sliderFillIsWhiteOnFaintTrack() {
        val colors = glassSliderColors()
        assertEquals(Color.White, colors.fill)
        assertEquals(Color.White.copy(alpha = 0.2f), colors.track)
    }

    @Test
    fun sliderSnapsToStepsRelativeToMinimumAndClamps() {
        val range = -3f..3f
        assertEquals(0.5f, snapGlassSliderValue(0.6f, range, 0.5f))
        assertEquals(-3f, snapGlassSliderValue(-4f, range, 0.5f))
        assertEquals(3f, snapGlassSliderValue(8f, range, 0.5f))
        assertEquals(0.75f, snapGlassSliderValue(0.75f, range, 0f))
    }
}
