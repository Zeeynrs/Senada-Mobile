package senada.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsGlassLookTest {
    @Test
    fun settingsGlassLookSolidWhenGlassOff() {
        assertEquals(
            SettingsGlassLook.Solid,
            settingsGlassLook(glassOn = false, hasBackdrop = true, shaderSupported = true),
        )
        assertEquals(
            SettingsGlassLook.Solid,
            settingsGlassLook(glassOn = false, hasBackdrop = false, shaderSupported = false),
        )
    }

    @Test
    fun settingsGlassLookLiquidWithBackdropAndShader() {
        assertEquals(
            SettingsGlassLook.Liquid,
            settingsGlassLook(glassOn = true, hasBackdrop = true, shaderSupported = true),
        )
    }

    @Test
    fun settingsGlassLookFrostedWithoutShader() {
        assertEquals(
            SettingsGlassLook.Frosted,
            settingsGlassLook(glassOn = true, hasBackdrop = true, shaderSupported = false),
        )
    }

    @Test
    fun settingsGlassLookFrostedWithoutBackdrop() {
        assertEquals(
            SettingsGlassLook.Frosted,
            settingsGlassLook(glassOn = true, hasBackdrop = false, shaderSupported = true),
        )
    }
}
