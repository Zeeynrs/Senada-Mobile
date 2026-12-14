package senada.app.audiolab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.audio.AudioEffects
import senada.audio.BassBoostSettings
import senada.audio.ReverbSettings

class AudioLabTilesTest {
    @Test
    fun fxTileRowsOrderAndState() {
        val effects = AudioEffects(bassBoost = BassBoostSettings(enabled = true))
        val rows = fxTileRows(effects, effectsAvailable = true, skipSilenceSupported = true)
        assertEquals(
            listOf(
                FxTileRow(FxTileEffect.BassBoost, checked = true, enabled = true),
                FxTileRow(FxTileEffect.Reverb, checked = false, enabled = true),
                FxTileRow(FxTileEffect.Loudness, checked = false, enabled = true),
                FxTileRow(FxTileEffect.SkipSilence, checked = false, enabled = true),
            ),
            rows,
        )
    }

    @Test
    fun fxTileRowsHideSkipSilence() {
        val rows = fxTileRows(AudioEffects(), effectsAvailable = true, skipSilenceSupported = false)
        assertEquals(3, rows.size)
        assertEquals(
            listOf(FxTileEffect.BassBoost, FxTileEffect.Reverb, FxTileEffect.Loudness),
            rows.map { it.effect },
        )
    }

    @Test
    fun fxTileRowsWhenUnavailable() {
        val rows = fxTileRows(AudioEffects(), effectsAvailable = false, skipSilenceSupported = true)
        assertEquals(4, rows.size)
        for (row in rows) {
            if (row.effect == FxTileEffect.Loudness) {
                assertTrue(row.enabled, "Loudness should stay enabled when full effects are unavailable")
            } else {
                assertFalse(row.enabled, "${row.effect} should be disabled when full effects are unavailable")
            }
        }
    }

    @Test
    fun toggleFxTileEffectChangesOnlyItsEffect() {
        val base = AudioEffects(
            bassBoost = BassBoostSettings(enabled = false, strength = 0.6f),
            reverb = ReverbSettings(enabled = false, mix = 0.4f, size = 0.7f),
            loudnessMatch = false,
            skipSilence = false,
        )

        val bassOn = toggleFxTileEffect(base, FxTileEffect.BassBoost, true)
        assertTrue(bassOn.bassBoost.enabled)
        assertEquals(0.6f, bassOn.bassBoost.strength)
        assertEquals(base.reverb, bassOn.reverb)
        assertFalse(bassOn.loudnessMatch)
        assertFalse(bassOn.skipSilence)

        val reverbOn = toggleFxTileEffect(base, FxTileEffect.Reverb, true)
        assertTrue(reverbOn.reverb.enabled)
        assertEquals(0.4f, reverbOn.reverb.mix)
        assertEquals(0.7f, reverbOn.reverb.size)
        assertEquals(base.bassBoost, reverbOn.bassBoost)
        assertFalse(reverbOn.loudnessMatch)
        assertFalse(reverbOn.skipSilence)

        val loudnessOn = toggleFxTileEffect(base, FxTileEffect.Loudness, true)
        assertTrue(loudnessOn.loudnessMatch)
        assertEquals(base.bassBoost, loudnessOn.bassBoost)
        assertEquals(base.reverb, loudnessOn.reverb)
        assertFalse(loudnessOn.skipSilence)

        val skipOn = toggleFxTileEffect(base, FxTileEffect.SkipSilence, true)
        assertTrue(skipOn.skipSilence)
        assertEquals(base.bassBoost, skipOn.bassBoost)
        assertEquals(base.reverb, skipOn.reverb)
        assertFalse(skipOn.loudnessMatch)
    }
}
