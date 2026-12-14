package senada.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import senada.app.shell.ProfileRoute

class SettingsChromeTest {
    @Test
    fun hazeOnSettingsRoutes() {
        val routes = listOf(
            ProfileRoute.Appearance,
            ProfileRoute.Lyrics,
            ProfileRoute.Language,
            ProfileRoute.Playback,
            ProfileRoute.Backup,
            ProfileRoute.Storage,
            ProfileRoute.Developer,
            ProfileRoute.About,
            ProfileRoute.AudioLab,
            ProfileRoute.Equalizer,
            ProfileRoute.SoundFx,
        )
        assertEquals(11, routes.size)
        for (route in routes) {
            assertTrue(settingsHazeRoute(route), "Expected haze on $route")
        }
    }

    @Test
    fun noHazeOnStatsOrRoot() {
        assertFalse(settingsHazeRoute(ProfileRoute.Stats))
        assertFalse(settingsHazeRoute(ProfileRoute.MostPlayed))
        assertFalse(settingsHazeRoute(null))
    }

    @Test
    fun hazeFollowsFirstItem() {
        assertEquals(-120f, settingsHazeTranslation(0, 120))
        assertEquals(0f, settingsHazeTranslation(0, 0))
    }

    @Test
    fun hazeHiddenAfterFirstItem() {
        assertNull(settingsHazeTranslation(1, 0))
    }

    @Test
    fun narrowWidthKeepsSixteen() {
        assertEquals(16f, settingsHorizontalPadding(390f))
        assertEquals(16f, settingsHorizontalPadding(672f))
    }

    @Test
    fun wideWidthCentresContent() {
        assertEquals(80f, settingsHorizontalPadding(800f))
        assertEquals(180f, settingsHorizontalPadding(1000f))
    }
}
