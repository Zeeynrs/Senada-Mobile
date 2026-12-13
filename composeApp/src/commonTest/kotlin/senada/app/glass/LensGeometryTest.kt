package senada.app.glass

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class LensGeometryTest {
    @Test
    fun stretchIsZeroAtRest() {
        assertEquals(0f, lensStretch(0f))
    }

    @Test
    fun stretchGrowsWithSpeedInBothDirections() {
        assertEquals(0.2f, lensStretch(520f))
        assertEquals(0.2f, lensStretch(-520f))
    }

    @Test
    fun stretchIsCappedAt028() {
        assertEquals(0.28f, lensStretch(100_000f))
    }

    @Test
    fun lensSizeFollowsStretch() {
        val size = lensSize(90.dp, 70.dp, 0.2f)
        assertEquals(108f, size.width.value, 0.0001f)
        assertEquals(66.5f, size.height.value, 0.0001f)
    }

    @Test
    fun lensClampedAtBothEnds() {
        assertEquals(42.dp, lensCenterX(target = 10.dp, lensWidth = 90.dp, barWidth = 300.dp))
        assertEquals(258.dp, lensCenterX(295.dp, 90.dp, 300.dp))
        assertEquals(28.dp, lensCenterX(10.dp, 90.dp, 56.dp))
    }

    @Test
    fun lensHiddenWhenNothingSelectedOrCompact() {
        assertEquals(0f, lensAlphaTarget(null, false))
        assertEquals(0f, lensAlphaTarget(1, true))
        assertEquals(1f, lensAlphaTarget(1, false))
    }

    @Test
    fun tabIndexAtPicksTheTabUnderTheFinger() {
        assertEquals(0, tabIndexAt(50.dp, 3.dp, 100.dp, 3))
        assertEquals(1, tabIndexAt(160.dp, 3.dp, 100.dp, 3))
        assertEquals(2, tabIndexAt(290.dp, 3.dp, 100.dp, 3))
    }

    @Test
    fun tabIndexAtClampsOutsideTheBar() {
        assertEquals(0, tabIndexAt((-20).dp, 3.dp, 100.dp, 3))
        assertEquals(2, tabIndexAt(500.dp, 3.dp, 100.dp, 3))
    }

    @Test
    fun dragLensCenterStaysBetweenFirstAndLastTab() {
        assertEquals(53f, dragLensCenter(10.dp, 3.dp, 100.dp, 3).value, 0.0001f)
        assertEquals(253f, dragLensCenter(400.dp, 3.dp, 100.dp, 3).value, 0.0001f)
        assertEquals(170f, dragLensCenter(170.dp, 3.dp, 100.dp, 3).value, 0.0001f)
    }

    @Test
    fun restingLensFitsInsideTheBar() {
        val size = restingLensSize(tabWidth = 100.dp, barHeight = 56.dp)
        assertEquals(90f, size.width.value, 0.0001f)
        assertEquals(46f, size.height.value, 0.0001f)
    }

    @Test
    fun restingLensNeverGoesNegative() {
        val size = restingLensSize(tabWidth = 6.dp, barHeight = 8.dp)
        assertEquals(0f, size.width.value, 0.0001f)
        assertEquals(0f, size.height.value, 0.0001f)
    }
}
