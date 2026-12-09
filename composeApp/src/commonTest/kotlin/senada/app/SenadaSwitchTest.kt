package senada.app

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import senada.app.theme.senadaColorScheme

class SenadaSwitchTest {
    @Test
    fun darkDefaultKeepsReadableTrackAndThumb() {
        val scheme = senadaColorScheme()

        val onColors = senadaSwitchColors(scheme, checked = true)
        assertEquals(Color.White, onColors.track)
        assertEquals(Color(0xFF0B0C0E), onColors.thumb)

        val offColors = senadaSwitchColors(scheme, checked = false)
        assertEquals(Color(0xFF2A2C31), offColors.track)
        assertEquals(Color(0xFFA3A6AD), offColors.thumb)
    }

    @Test
    fun checkedUsesPrimaryAndHighContrastThumb() {
        val scheme = senadaColorScheme()
        val colors = senadaSwitchColors(scheme, checked = true)

        assertEquals(scheme.primary, colors.track)
        assertTrue(contrastRatio(colors.thumb, colors.track) >= 4.5f)
    }
}
