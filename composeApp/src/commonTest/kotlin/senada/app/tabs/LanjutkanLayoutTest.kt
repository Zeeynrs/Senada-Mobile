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
    fun wideFrom600() {
        assertFalse(lanjutkanWide(599.dp))
        assertTrue(lanjutkanWide(600.dp))
        assertTrue(lanjutkanWide(840.dp))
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

    @Test
    fun posterFlightAndNowPlayingShareOneArtworkSize() {
        // One size means one image cache entry, so the flying cover never starts on a placeholder.
        assertEquals(960, SHARED_COVER_ARTWORK_PX)
    }

    @Test
    fun textScrimFadesInAboveTheTextAndHoldsBehindIt() {
        assertEquals(0f, posterTextScrimAlpha(-POSTER_TEXT_SCRIM_LEAD_DP), 0.001f)
        assertEquals(0f, posterTextScrimAlpha(-200f), 0.001f)
        assertTrue(posterTextScrimAlpha(-POSTER_TEXT_SCRIM_LEAD_DP / 2f) in 0.05f..0.5f)
        assertEquals(POSTER_TEXT_SCRIM_ALPHA, posterTextScrimAlpha(0f), 0.001f)
        assertEquals(POSTER_TEXT_SCRIM_ALPHA, posterTextScrimAlpha(80f), 0.001f)
        assertTrue(POSTER_TEXT_SCRIM_ALPHA >= 0.55f, "white text on a white cover needs a dark scrim")
    }
}
