package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaybackSettingsTest {
    @Test
    fun settingsSurviveARoundTrip() {
        var saved: String? = null
        val store = PlaybackSettingsStore({ saved }, { saved = it })
        val settings = PlaybackSettings(
            autoplay = false, skipUnavailable = false, normalizeVolume = false,
            crossfadeSeconds = 6, speed = 1.25f, skipSilence = true,
        )

        store.save(settings)

        assertEquals(settings, store.load())
    }

    @Test
    fun brokenOrUnknownValuesFallBackToDefaults() {
        assertEquals(PlaybackSettings(), PlaybackSettingsStore({ "bukan json" }, {}).load())
        assertEquals(PlaybackSettings(), PlaybackSettingsStore({ """{"version":9}""" }, {}).load())
        val odd = PlaybackSettingsStore({ """{"version":1,"speed":3.0,"crossfadeSeconds":7,"autoplay":"ya"}""" }, {}).load()
        assertEquals(PlaybackSettings(), odd)
    }

    @Test
    fun loudSongsAreTurnedDownAndQuietSongsAreLeftAlone() {
        assertEquals(1f, gainForLoudness(null))
        assertEquals(1f, gainForLoudness(-3.0))
        assertEquals(0.5f, gainForLoudness(6.0206), 0.001f)
        assertTrue(gainForLoudness(40.0) > 0.12f)
    }
}
