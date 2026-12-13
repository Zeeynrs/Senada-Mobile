package senada.app.nowplaying

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionBarMathTest {
    @Test
    fun fractionAtEdgesAndMiddle() {
        assertEquals(0f, scrubFraction(0f, 300f))
        assertEquals(0.5f, scrubFraction(150f, 300f))
        assertEquals(1f, scrubFraction(300f, 300f))
    }

    @Test
    fun fractionClampsOutsideBar() {
        assertEquals(0f, scrubFraction(-20f, 300f))
        assertEquals(1f, scrubFraction(340f, 300f))
    }

    @Test
    fun fractionZeroForZeroWidth() {
        assertEquals(0f, scrubFraction(20f, 0f))
    }

    @Test
    fun halfOf220sIs110s() {
        assertEquals(110_000L, scrubPositionMs(0.5f, 220_000L))
    }

    @Test
    fun remainingNeverNegative() {
        assertEquals(0L, remainingLabelMs(230_000L, 220_000L))
    }

    @Test
    fun shownUsesScrubFirst() {
        assertEquals(0.25f, shownFraction(0.25f, 110_000L, 220_000L))
    }

    @Test
    fun shownUsesPositionWithoutScrub() {
        assertEquals(0.5f, shownFraction(null, 110_000L, 220_000L))
    }

    @Test
    fun shownZeroForUnknownDuration() {
        assertEquals(0f, shownFraction(null, 110_000L, null))
    }

    @Test
    fun tapSeeksToTappedFraction() {
        assertEquals(110_000L, seekTargetOnRelease(0.5f, 220_000L, 7L, 7L))
    }

    @Test
    fun noSeekWhenTrackChangedDuringDrag() {
        assertNull(seekTargetOnRelease(0.5f, 220_000L, 7L, 8L))
    }

    @Test
    fun noSeekWithoutDuration() {
        assertNull(seekTargetOnRelease(0.5f, null, 7L, 7L))
        assertNull(seekTargetOnRelease(0.5f, 0L, 7L, 7L))
    }

    @Test
    fun noSeekWithoutScrub() {
        assertNull(seekTargetOnRelease(null, 220_000L, 7L, 7L))
    }

    @Test
    fun holdWhileFarFromTarget() {
        assertTrue(holdScrub(110_000L, 40_000L, 100L))
    }

    @Test
    fun holdReleasesNearTarget() {
        assertFalse(holdScrub(110_000L, 109_000L, 100L))
        assertFalse(holdScrub(110_000L, 111_500L, 100L))
    }

    @Test
    fun holdReleasesAfterTimeout() {
        assertFalse(holdScrub(110_000L, 40_000L, 800L))
    }

    @Test
    fun holdExtendsWhileLoadingUpToFiveSeconds() {
        assertTrue(holdScrub(110_000L, 40_000L, 800L, isLoading = true))
        assertTrue(holdScrub(110_000L, 40_000L, 4_999L, isLoading = true))
        assertFalse(holdScrub(110_000L, 40_000L, 5_000L, isLoading = true))
    }

    @Test
    fun a11yStepIsFiveSeconds() {
        assertEquals(5_000L, POSITION_A11Y_STEP_MS)
    }
}
