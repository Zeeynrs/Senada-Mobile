package senada.app.audiolab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EqualizerCurveRulesTest {
    @Test
    fun bandXSpreadsEvenly() {
        assertEquals(20f, eqBandX(0, widthPx = 300f, edgePx = 20f), absoluteTolerance = 0.01f)
        assertEquals(280f, eqBandX(9, widthPx = 300f, edgePx = 20f), absoluteTolerance = 0.01f)
        assertEquals(48.89f, eqBandX(1, widthPx = 300f, edgePx = 20f), absoluteTolerance = 0.01f)
    }

    @Test
    fun bandAtPicksNearest() {
        assertEquals(0, eqBandAt(30f, widthPx = 300f, edgePx = 20f, deadZonePx = 24f))
        assertEquals(5, eqBandAt(152f, widthPx = 300f, edgePx = 20f, deadZonePx = 24f))
        assertEquals(9, eqBandAt(290f, widthPx = 300f, edgePx = 20f, deadZonePx = 24f))
    }

    @Test
    fun leftEdgeIsIgnored() {
        assertNull(eqBandAt(10f, widthPx = 300f, edgePx = 20f, deadZonePx = 24f))
    }

    @Test
    fun gainAndYRoundTrip() {
        assertEquals(0f, eqGainToY(12f, plotTop = 0f, plotBottom = 120f), absoluteTolerance = 0.01f)
        assertEquals(120f, eqGainToY(-12f, plotTop = 0f, plotBottom = 120f), absoluteTolerance = 0.01f)
        assertEquals(60f, eqGainToY(0f, plotTop = 0f, plotBottom = 120f), absoluteTolerance = 0.01f)
        assertEquals(5.5f, eqYToGain(33f, plotTop = 0f, plotBottom = 120f), absoluteTolerance = 0.01f)
        assertEquals(12f, eqYToGain(-40f, plotTop = 0f, plotBottom = 120f), absoluteTolerance = 0.01f)
    }

    @Test
    fun gestureClaimsOnlyVerticalPastSlop() {
        assertEquals(true, curveGestureClaim(dx = 0f, dy = 9f, touchSlop = 8f))
        assertEquals(false, curveGestureClaim(dx = 9f, dy = 2f, touchSlop = 8f))
        assertNull(curveGestureClaim(dx = 3f, dy = 5f, touchSlop = 8f))
        assertEquals(false, curveGestureClaim(dx = 10f, dy = 10f, touchSlop = 8f))
    }

    @Test
    fun labelIndicesAreEveryOtherBand() {
        assertEquals(listOf(0, 2, 4, 6, 8), EqCurveLabelIndices)
    }
}
