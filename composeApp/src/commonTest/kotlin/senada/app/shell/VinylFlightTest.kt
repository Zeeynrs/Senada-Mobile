package senada.app.shell

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import senada.app.tabs.FlightHidden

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

    @Test
    fun targetStateLifecycleArmsUpdatesClearsAndHidesHomePart() {
        val disc = Rect(200f, 100f, 500f, 400f)
        val sleeve = Rect(50f, 80f, 390f, 420f)
        val movedDisc = Rect(200f, 40f, 500f, 340f)
        val movedSleeve = Rect(50f, 20f, 390f, 360f)
        val state = NowPlayingTargetState(FlightKind.Disc).apply { window = this@VinylFlightTest.window }

        // armFromHome does nothing before bounds are recorded.
        state.armFromHome()
        assertNull(state.source)

        // updateHomeBounds caches bounds without arming source.
        state.updateHomeBounds(disc, sleeve)
        assertNull(state.source)

        // armFromHome selects the rect matching kind; updateHomeBounds keeps armed source in sync.
        state.armFromHome()
        assertEquals(disc, state.source)
        state.updateHomeBounds(movedDisc, movedSleeve)
        assertEquals(movedDisc, state.source)

        state.reportTarget(target, progress = 1f, panelHeightPx = 2400f)
        assertEquals(FlightHidden.Disc, state.hiddenHomePart(progress = 0.5f, motionEnabled = true))
        assertEquals(FlightHidden.None, state.hiddenHomePart(progress = 1f, motionEnabled = true))
        assertEquals(FlightHidden.None, state.hiddenHomePart(progress = 0.5f, motionEnabled = false))

        // Opening a sheet suppresses flight without clearing source, so closing the sheet preserves return flight.
        state.suppressed = true
        assertFalse(state.isActive(progress = 0.5f, motionEnabled = true))
        assertEquals(FlightHidden.None, state.hiddenHomePart(progress = 0.5f, motionEnabled = true))
        assertEquals(movedDisc, state.source)
        state.suppressed = false
        assertTrue(state.isActive(progress = 0.5f, motionEnabled = true))
        assertEquals(FlightHidden.Disc, state.hiddenHomePart(progress = 0.5f, motionEnabled = true))

        // Changing kind clears source and target; re-arming uses sleeve and hides Sleeve.
        state.updateKind(FlightKind.Cover)
        assertEquals(FlightKind.Cover, state.kind)
        assertNull(state.source)
        assertNull(state.target)
        state.armFromHome()
        state.reportTarget(target, progress = 1f, panelHeightPx = 2400f)
        assertEquals(movedSleeve, state.source)
        assertEquals(FlightHidden.Sleeve, state.hiddenHomePart(progress = 0.5f, motionEnabled = true))

        // Closing panel clears source, target, and suppression.
        state.suppressed = true
        state.onPanelVisibilityChanged(visible = true)
        assertEquals(movedSleeve, state.source)
        state.onPanelVisibilityChanged(visible = false)
        assertNull(state.source)
        assertNull(state.target)
        assertFalse(state.suppressed)
    }

    @Test
    fun discFlightStartsAsTheCoverAndEndsAsTheDisc() {
        assertEquals(1f, flightCoverAlpha(FlightKind.Disc, 0f))
        assertEquals(0.5f, flightCoverAlpha(FlightKind.Disc, 0.5f), 0.001f)
        assertEquals(0f, flightCoverAlpha(FlightKind.Disc, 1f))
        assertEquals(1f, flightCoverAlpha(FlightKind.Disc, -0.2f))
    }

    @Test
    fun coverFlightIsAlwaysTheCover() {
        assertEquals(1f, flightCoverAlpha(FlightKind.Cover, 0.7f))
    }

    @Test
    fun flyingCoverStartsLookingLikeThePosterAndEndsAsARoundedCover() {
        assertEquals(0f, flightCornerFraction(0f))
        assertEquals(1f, flightCornerFraction(1f))
        assertEquals(0.5f, flightCornerFraction(0.5f), 0.001f)
        assertEquals(1f, flightPosterShadeAlpha(0f))
        assertEquals(0f, flightPosterShadeAlpha(1f))
        assertEquals(1f, flightPosterShadeAlpha(-0.3f))
        assertEquals(0f, flightCornerFraction(-0.3f))
    }
}
