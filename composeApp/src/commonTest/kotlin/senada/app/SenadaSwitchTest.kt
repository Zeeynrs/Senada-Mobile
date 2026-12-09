package senada.app

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import senada.app.theme.SenadaPalette

class SenadaSwitchTest {
    @Test
    fun switchOnIsWhiteTrackDarkThumb() {
        assertEquals(SenadaSwitchColors(track = Color.White, thumb = SenadaPalette.DarkBackground), senadaSwitchColors(true))
    }

    @Test
    fun switchOffIsFaintTrackWhiteThumb() {
        assertEquals(SenadaSwitchColors(track = Color.White.copy(alpha = 0.16f), thumb = Color.White), senadaSwitchColors(false))
    }
}
