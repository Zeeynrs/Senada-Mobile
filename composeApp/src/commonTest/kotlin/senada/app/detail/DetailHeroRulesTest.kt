package senada.app.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DetailHeroRulesTest {
    private fun assertDpEquals(expected: Dp, actual: Dp) {
        assertEquals(expected.value, actual.value, 0.01f)
    }

    @Test
    fun coverHeroFollowsWidthOnTallPhones() =
        assertDpEquals(390.dp, coverHeroHeight(390.dp, 844.dp))

    @Test
    fun coverHeroCapsAtHalfTheScreen() =
        assertDpEquals(332.8.dp, coverHeroHeight(360.dp, 640.dp))

    @Test
    fun coverHeroInLandscapeIsShortButNeverBelowMinimum() {
        assertDpEquals(208.dp, coverHeroHeight(800.dp, 400.dp))
        assertDpEquals(200.dp, coverHeroHeight(300.dp, 300.dp))
    }

    @Test
    fun artistHeroIsSlightlyTaller() {
        assertDpEquals(409.5.dp, artistHeroHeight(390.dp, 844.dp))
        assertDpEquals(220.dp, artistHeroHeight(800.dp, 400.dp))
        assertDpEquals(200.dp, artistHeroHeight(180.dp, 300.dp))
    }

    @Test
    fun favoritesHeroIsSixTenthsOfWidth() =
        assertDpEquals(234.dp, favoritesHeroHeight(390.dp))

    @Test
    fun wideMeansTabletOrLandscape() {
        assertFalse(heroIsWide(390.dp, 844.dp))
        assertFalse(heroIsWide(599.dp, 900.dp))
        assertTrue(heroIsWide(600.dp, 1000.dp))
        assertTrue(heroIsWide(700.dp, 400.dp))
    }

    @Test
    fun heroArtworkSizeFollowsDataSaver() {
        val g = "https://lh3.googleusercontent.com/abc=w120-h120"
        assertEquals("https://lh3.googleusercontent.com/abc=w1080-h1080", heroArtworkUrl(g, dataSaver = false))
        assertEquals("https://lh3.googleusercontent.com/abc=w544-h544", heroArtworkUrl(g, dataSaver = true))
        assertEquals("https://example.com/a.jpg", heroArtworkUrl("https://example.com/a.jpg", dataSaver = false))
        assertNull(heroArtworkUrl("  ", dataSaver = false))
        assertNull(heroArtworkUrl(null, dataSaver = false))
    }

    @Test
    fun titleBarShowsOnceTheTitlePassesUnderTheBar() {
        assertFalse(detailTitleBarVisible(heroVisible = true, heroScrollPx = 0, titleBottomPx = 900, barBottomPx = 300))
        assertFalse(detailTitleBarVisible(heroVisible = true, heroScrollPx = 599, titleBottomPx = 900, barBottomPx = 300))
        assertTrue(detailTitleBarVisible(heroVisible = true, heroScrollPx = 600, titleBottomPx = 900, barBottomPx = 300))
        assertTrue(detailTitleBarVisible(heroVisible = false, heroScrollPx = 0, titleBottomPx = 900, barBottomPx = 300))
    }

    @Test
    fun titleBarHiddenWhileTitlePositionUnknown() =
        assertFalse(detailTitleBarVisible(heroVisible = true, heroScrollPx = 5_000, titleBottomPx = 0, barBottomPx = 300))

    @Test
    fun heroBleedPaddingIncludesAsymmetricHorizontalSafeInsets() {
        assertEquals(HeroBleedPadding(16.dp, 16.dp), heroBleedPadding(0.dp, 0.dp))
        assertEquals(HeroBleedPadding(64.dp, 40.dp), heroBleedPadding(48.dp, 24.dp))
        assertEquals(HeroBleedPadding(16.dp, 28.dp), heroBleedPadding((-8).dp, 12.dp))
    }
}
