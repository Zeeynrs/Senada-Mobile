package senada.app.audiolab

import kotlin.test.Test
import kotlin.test.assertEquals

class SoundFxLayoutTest {
    @Test
    fun speedItemIndexMatchesLayout() {
        assertEquals(3, soundFxSpeedItemIndex(effectsAvailable = true))
        assertEquals(4, soundFxSpeedItemIndex(effectsAvailable = false))
    }
}
