package senada.app.shell

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VinylFlightTest {
    private val window = Rect(0f, 0f, 1080f, 2400f)
    private val source = Rect(100f, 200f, 500f, 600f)
    private val target = Rect(40f, 120f, 940f, 1020f)

    @Test
    fun frameAtZeroIsSource() {
        assertEquals(source, flightFrame(source, target, 0f))
    }

    @Test
    fun frameAtOneIsTarget() {
        assertEquals(target, flightFrame(source, target, 1f))
    }

    @Test
    fun frameAtHalfIsMidway() {
        val from = Rect(0f, 0f, 100f, 100f)
        val to = Rect(100f, 200f, 400f, 500f)
        assertEquals(Rect(50f, 100f, 250f, 300f), flightFrame(from, to, 0.5f))
    }

    @Test
    fun frameClampsProgress() {
        assertEquals(source, flightFrame(source, target, -0.5f))
        assertEquals(target, flightFrame(source, target, 1.5f))
    }

    @Test
    fun restingTargetUndoesSlide() {
        val measured = Rect(50f, 900f, 450f, 1300f)
        val resting = restingTarget(measured, progress = 0.25f, panelHeightPx = 1_000f)
        assertEquals(Rect(50f, 150f, 450f, 550f), resting)
    }

    @Test
    fun noFlightWithoutSource() {
        assertFalse(flightActive(source = null, target = target, progress = 0.5f, motionEnabled = true, window = window))
    }

    @Test
    fun noFlightWithoutTarget() {
        assertFalse(flightActive(source = source, target = null, progress = 0.5f, motionEnabled = true, window = window))
    }

    @Test
    fun noFlightAtRest() {
        assertFalse(flightActive(source = source, target = target, progress = 0f, motionEnabled = true, window = window))
        assertFalse(flightActive(source = source, target = target, progress = 1f, motionEnabled = true, window = window))
    }

    @Test
    fun noFlightWithMotionOff() {
        assertFalse(flightActive(source = source, target = target, progress = 0.5f, motionEnabled = false, window = window))
    }

    @Test
    fun noFlightWhenSourceLeftTheWindow() {
        val scrolledAbove = Rect(100f, -450f, 500f, -50f)
        val scrolledBelow = Rect(100f, 2450f, 500f, 2850f)
        assertFalse(flightActive(source = scrolledAbove, target = target, progress = 0.5f, motionEnabled = true, window = window))
        assertFalse(flightActive(source = scrolledBelow, target = target, progress = 0.5f, motionEnabled = true, window = window))
    }

    @Test
    fun activeWhenAllConditionsHold() {
        assertTrue(flightActive(source = source, target = target, progress = 0.5f, motionEnabled = true, window = window))
        val partiallyVisible = Rect(100f, -100f, 500f, 300f)
        assertTrue(flightActive(source = partiallyVisible, target = target, progress = 0.5f, motionEnabled = true, window = window))
    }

    @Test
    fun targetStateSelectsRectMatchingKind() {
        val disc = Rect(200f, 100f, 500f, 400f)
        val sleeve = Rect(50f, 80f, 390f, 420f)
        val state = NowPlayingTargetState(FlightKind.Disc)

        state.setSource(disc, sleeve)
        assertEquals(disc, state.source)

        state.kind = FlightKind.Cover
        state.setSource(disc, sleeve)
        assertEquals(sleeve, state.source)

        state.reportTarget(Rect(50f, 900f, 450f, 1300f), progress = 0.25f, panelHeightPx = 1_000f)
        assertEquals(Rect(50f, 150f, 450f, 550f), state.target)

        state.clearSource()
        assertNull(state.source)
    }
}
