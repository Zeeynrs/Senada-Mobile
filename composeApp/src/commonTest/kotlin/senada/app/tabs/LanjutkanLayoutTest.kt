package senada.app.tabs

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanjutkanLayoutTest {
    @Test
    fun sleeveIs178At360() {
        assertEquals(178f, lanjutkanSleeveSize(360.dp).value, absoluteTolerance = 0.01f)
    }

    @Test
    fun sleeveCappedAt220() {
        assertEquals(220f, lanjutkanSleeveSize(800.dp).value, absoluteTolerance = 0.01f)
        assertEquals(220f, lanjutkanSleeveSize(446.dp).value, absoluteTolerance = 0.01f)
    }

    @Test
    fun wideFrom600() {
        assertFalse(lanjutkanWide(599.dp))
        assertTrue(lanjutkanWide(600.dp))
        assertTrue(lanjutkanWide(840.dp))
    }

    @Test
    fun spinsOnlyWhenPlayingAndMotionOn() {
        assertTrue(vinylSpins(playing = true, motionEnabled = true))
        assertFalse(vinylSpins(playing = true, motionEnabled = false))
        assertFalse(vinylSpins(playing = false, motionEnabled = true))
        assertFalse(vinylSpins(playing = false, motionEnabled = false))
    }

    @Test
    fun stopsSpinningWhenCovered() {
        assertTrue(vinylSpins(playing = true, motionEnabled = true, covered = false))
        assertFalse(vinylSpins(playing = true, motionEnabled = true, covered = true))
    }

    @Test
    fun topScrimFadesInAfterScrollingPastTop() {
        assertEquals(0f, homeTopScrimProgress(firstVisibleItemIndex = 0, firstVisibleItemScrollOffsetDp = 0f), 0.001f)
        assertEquals(0f, homeTopScrimProgress(firstVisibleItemIndex = 0, firstVisibleItemScrollOffsetDp = 200f), 0.001f)
        assertEquals(0.5f, homeTopScrimProgress(firstVisibleItemIndex = 0, firstVisibleItemScrollOffsetDp = 240f), 0.001f)
        assertEquals(1f, homeTopScrimProgress(firstVisibleItemIndex = 0, firstVisibleItemScrollOffsetDp = 280f), 0.001f)
        assertEquals(1f, homeTopScrimProgress(firstVisibleItemIndex = 1, firstVisibleItemScrollOffsetDp = 0f), 0.001f)
    }

    @Test
    fun coverGlowFadesSmoothlyIntoThePage() {
        val stops = lanjutkanGlowFadeStops()
        assertEquals(0f, stops.first().first)
        assertEquals(1f, stops.last().first)
        assertEquals(1f, stops.last().second, "the glow must end in the page colour")
        assertTrue(stops.first().second < 0.3f)
        stops.zipWithNext().forEach { (a, b) ->
            assertTrue(b.first > a.first, "positions increase")
            assertTrue(b.second >= a.second, "the page colour only grows")
            assertTrue(b.second - a.second <= 0.25f, "no step is abrupt")
        }
    }

    @Test
    fun coverGlowReachesPastTheCard() {
        assertTrue(LANJUTKAN_GLOW_OVERFLOW_DP >= 120)
    }
}
