package senada.app.shell

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DockScrollStateTest {
    @Test
    fun scrollingTowardLaterItemsCompactsOnlyAfterMeaningfulTravel() {
        val dock = DockScrollState()

        dock.onScroll(14f, atStart = false)
        assertFalse(dock.compact)

        dock.onScroll(18f, atStart = false)
        assertTrue(dock.compact)
    }

    @Test
    fun oppositeScrollReopensDockAndIgnoresSmallReversals() {
        val dock = DockScrollState()
        dock.onScroll(40f, atStart = false)

        dock.onScroll(-12f, atStart = false)
        assertTrue(dock.compact)

        dock.onScroll(-20f, atStart = false)
        assertFalse(dock.compact)
    }

    @Test
    fun reachingStartReopensDockEvenOnAShortReverse() {
        val dock = DockScrollState()
        dock.onScroll(40f, atStart = false)

        dock.onScroll(-1f, atStart = true)

        assertFalse(dock.compact)
    }

    @Test
    fun separateShortGesturesDoNotAccumulate() {
        val dock = DockScrollState()
        dock.onScroll(18f, atStart = false)
        dock.finishGesture()
        dock.onScroll(18f, atStart = false)

        assertFalse(dock.compact)
    }

    @Test
    fun openingDockFromCompactButtonClearsPendingTravel() {
        val dock = DockScrollState()
        dock.onScroll(40f, atStart = false)
        dock.onScroll(-20f, atStart = false)

        dock.expand()
        dock.onScroll(18f, atStart = false)

        assertFalse(dock.compact)
    }

    @Test
    fun lockedDockIgnoresScroll() {
        val dock = DockScrollState()
        dock.locked = true

        dock.onScroll(120f, atStart = false)

        assertFalse(dock.compact)
    }
}
