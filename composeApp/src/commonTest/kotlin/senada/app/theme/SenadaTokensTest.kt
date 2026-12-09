package senada.app.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.app.accessibleAccent
import senada.app.contrastRatio
import senada.app.nowplaying.nowPlayingColorScheme

class SenadaTokensTest {
    @Test
    fun appSchemeIsDarkWithWhiteMarker() {
        val scheme = senadaColorScheme()

        assertEquals(Color.White, scheme.primary)
        assertEquals(Color.Black, scheme.onPrimary)
        assertEquals(SenadaPalette.DarkBackground, scheme.background)
        assertEquals(Color.White.copy(alpha = 0.7f), scheme.secondary)
        assertEquals(Color.White.copy(alpha = 0.7f), scheme.tertiary)
    }

    @Test
    fun contentOnPrimaryHasContrast() {
        val scheme = senadaColorScheme()

        assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f)
    }

    @Test
    fun nowPlayingFallsBackToWhiteNotTeal() {
        val cover = Color(0xFF1F5FB0)

        assertEquals(Color.White, nowPlayingColorScheme(null).primary)
        assertEquals(accessibleAccent(cover, SenadaPalette.DarkBackground), nowPlayingColorScheme(cover).primary)
    }

    @Test
    fun noTealAnywhere() {
        val oldTeal = Color(103, 205, 177)
        for (scheme in listOf(senadaColorScheme(), nowPlayingColorScheme(null))) {
            assertFalse(oldTeal in listOf(scheme.primary, scheme.secondary, scheme.tertiary))
        }
    }

    @Test
    fun secondaryContainersUseSenadaSurfaces() {
        val scheme = senadaColorScheme()

        assertEquals(Color(0xFF2A2C31), scheme.secondaryContainer)
        assertEquals(Color(0xFFF2F2F3), scheme.onSecondaryContainer)
    }

    @Test
    fun mutedTextIsReadable() {
        val scheme = senadaColorScheme()

        assertTrue(contrastRatio(scheme.onSurfaceVariant, scheme.background) >= 4.5f)
    }
}
