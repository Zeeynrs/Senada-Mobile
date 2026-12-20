package senada.app.tabs

import androidx.compose.ui.unit.dp
import senada.app.AppLanguage
import senada.app.nowplaying.PlaySource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    @Test
    fun posterFillsNarrowScreensAndCapsOnWideOnes() {
        assertEquals(360f, posterArtworkSide(360.dp).value, 0.01f)
        assertEquals(599f, posterArtworkSide(599.dp).value, 0.01f)
        assertEquals(420f, posterArtworkSide(600.dp).value, 0.01f)
        assertEquals(420f, posterArtworkSide(800.dp).value, 0.01f)
    }

    @Test
    fun chipNamesTheSourceInCapitals() {
        val en = AppLanguage.English
        assertEquals("CONTINUE · DAILY MIX 3", lanjutkanChipLabel(PlaySource.Playlist.fromCatalog("m3", "Daily Mix 3"), en))
        assertEquals("CONTINUE · TULUS", lanjutkanChipLabel(PlaySource.Artist("Tulus"), en))
        assertEquals("CONTINUE · MANUSIA", lanjutkanChipLabel(PlaySource.Album("Manusia"), en))
        assertEquals("CONTINUE", lanjutkanChipLabel(null, en))
        assertEquals("LANJUTKAN", lanjutkanChipLabel(null, AppLanguage.Indonesian))
    }

    @Test
    fun remainingTimeCountsDownWithAMinusSign() {
        assertEquals("\u22122:46", lanjutkanRemainingTime(91_000, 257_000))
    }

    @Test
    fun remainingTimeIsAbsentWithoutDuration() {
        assertNull(lanjutkanRemainingTime(91_000, null))
        assertNull(lanjutkanRemainingTime(0, 0))
    }

    @Test
    fun remainingTimeNeverGoesNegative() {
        assertEquals("\u22120:00", lanjutkanRemainingTime(300_000, 257_000))
    }
}
