package senada.app.nowplaying

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PositionScrubStateTest {
    @Test
    fun releaseSeeksOnceAndHoldsUntilWithinTolerance() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = false))
        val seeks = mutableListOf<Long>()

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L, seek = seeks::add)
        scrub.release(0.5f, currentEntryId = 7L, seek = seeks::add)
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        playback.value = PositionScrubPlayback(98_499L, isLoading = false)
        runCurrent()
        assertEquals(listOf(100_000L), seeks)
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))

        playback.value = PositionScrubPlayback(98_500L, isLoading = false)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.4925f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun holdTimesOutAt800MsWithoutFurtherReports() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = false))

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L) {}
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        advanceTimeBy(799L)
        runCurrent()
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))
        advanceTimeBy(1L)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun releaseAfterTrackChangeDoesNotSeek() {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { 0L }
        val seeks = mutableListOf<Long>()

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 8L, seek = seeks::add)

        assertEquals(emptyList(), seeks)
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(40_000L))
    }

    @Test
    fun rapidDragsKeepOnlyTheLatestTargetAndDeadline() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = false))
        val seeks = mutableListOf<Long>()

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L, seek = seeks::add)
        val first = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(first, playback) }
        runCurrent()

        advanceTimeBy(400L)
        scrub.touchedFraction = 0.7f
        scrub.release(0.75f, currentEntryId = 7L, seek = seeks::add)
        val latest = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(latest, playback) }
        runCurrent()

        advanceTimeBy(400L)
        runCurrent()
        assertEquals(listOf(100_000L, 150_000L), seeks)
        assertEquals(0.75f, scrub.shownFraction(playback.value.positionMs))

        advanceTimeBy(400L)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun accessibilityStepsMoveFiveSecondsAndClampAtBothEdges() {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { 0L }
        val seeks = mutableListOf<Long>()

        scrub.step(50_000L, forward = false, seek = seeks::add)
        scrub.step(50_000L, forward = true, seek = seeks::add)
        scrub.step(1_500L, forward = false, seek = seeks::add)
        scrub.step(0L, forward = false, seek = seeks::add)
        scrub.step(198_500L, forward = true, seek = seeks::add)
        scrub.step(200_000L, forward = true, seek = seeks::add)

        assertEquals(listOf(45_000L, 55_000L, 0L, 0L, 200_000L, 200_000L), seeks)
    }

    @Test
    fun loadingExtendsTheHoldUntilPlaybackLeavesLoading() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = false))

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L) {}
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        advanceTimeBy(500L)
        playback.value = PositionScrubPlayback(99_000L, isLoading = true)
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))

        playback.value = PositionScrubPlayback(40_000L, isLoading = false)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun loadingHoldsFarSeekPast800MsUntilBufferingFinishes() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = false))

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L) {}
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        advanceTimeBy(300L)
        playback.value = PositionScrubPlayback(40_000L, isLoading = true)
        advanceTimeBy(1_200L)
        runCurrent()
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))

        playback.value = PositionScrubPlayback(100_200L, isLoading = false)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.501f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun leavingLoadingBefore800MsStillHonorsBaseTimeout() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = true))

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L) {}
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        advanceTimeBy(300L)
        playback.value = PositionScrubPlayback(40_000L, isLoading = false)
        advanceTimeBy(499L)
        runCurrent()
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))

        advanceTimeBy(1L)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(playback.value.positionMs))
    }

    @Test
    fun loadingCannotHoldPastFiveSecondsFromRelease() = runTest {
        val scrub = PositionScrubState(entryId = 7L, durationMs = 200_000L) { testScheduler.currentTime }
        val playback = MutableStateFlow(PositionScrubPlayback(40_000L, isLoading = true))

        scrub.touchedFraction = 0.5f
        scrub.release(0.5f, currentEntryId = 7L) {}
        val pending = assertNotNull(scrub.pendingSeek)
        launch { scrub.holdUntilSettled(pending, playback) }
        runCurrent()

        advanceTimeBy(4_999L)
        runCurrent()
        assertEquals(0.5f, scrub.shownFraction(playback.value.positionMs))
        advanceTimeBy(1L)
        runCurrent()
        assertNull(scrub.pendingSeek)
        assertEquals(0.2f, scrub.shownFraction(playback.value.positionMs))
    }
}
