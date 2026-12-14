package senada.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import senada.app.AppLanguage
import senada.app.AppStrings

class CrossfadePreviewTest {
    private val tolerance = 0.001f

    @Test
    fun sixSecondsTrimOff() {
        val g = crossfadeGeometry(seconds = 6, trimLongOutros = false)
        assertEquals(0.52f, g.nextStart, tolerance)
        assertEquals(0.52f, g.overlapStart, tolerance)
        assertEquals(0.72f, g.overlapEnd, tolerance)
        assertNull(g.trimStart)
        assertNull(g.trimEnd)
    }

    @Test
    fun sixSecondsTrimOn() {
        val g = crossfadeGeometry(seconds = 6, trimLongOutros = true)
        assertEquals(0.42f, g.nextStart, tolerance)
        assertEquals(0.42f, g.overlapStart, tolerance)
        assertEquals(0.62f, g.overlapEnd, tolerance)
        assertEquals(0.62f, g.trimStart!!, tolerance)
        assertEquals(0.72f, g.trimEnd!!, tolerance)
    }

    @Test
    fun twelveSecondsTrimOn() {
        val g = crossfadeGeometry(seconds = 12, trimLongOutros = true)
        assertEquals(0.22f, g.overlapStart, tolerance)
        assertEquals(0.62f, g.overlapEnd, tolerance)
    }

    @Test
    fun twelveSecondsTrimOff() {
        val g = crossfadeGeometry(seconds = 12, trimLongOutros = false)
        assertEquals(0.32f, g.overlapStart, tolerance)
        assertEquals(0.72f, g.overlapEnd, tolerance)
    }

    @Test
    fun zeroSecondsIgnoresTrim() {
        val g = crossfadeGeometry(seconds = 0, trimLongOutros = true)
        assertEquals(0.72f, g.nextStart, tolerance)
        assertEquals(0.72f, g.overlapStart, tolerance)
        assertEquals(0.72f, g.overlapEnd, tolerance)
        assertNull(g.trimStart)
        assertNull(g.trimEnd)
    }

    @Test
    fun secondsAreClamped() {
        assertEquals(crossfadeGeometry(12, true), crossfadeGeometry(20, true))
        assertEquals(crossfadeGeometry(0, true), crossfadeGeometry(-3, true))
    }

    @Test
    fun captionTruncatesTitles() = runTest {
        AppStrings.ensureLoadedAsync()
        assertEquals("Bara → Langit Kota", previewTrackCaption("Bara", "Langit Kota", AppLanguage.Indonesian))
        assertEquals("1234567890123…", truncateTitle("12345678901234567890"))
    }

    @Test
    fun captionFallsBackWithoutTracks() = runTest {
        AppStrings.ensureLoadedAsync()
        assertEquals("Lagu ini → berikutnya", previewTrackCaption(null, "X", AppLanguage.Indonesian))
        assertEquals("Lagu ini → berikutnya", previewTrackCaption("X", null, AppLanguage.Indonesian))
        assertEquals("This song → next", previewTrackCaption(null, "X", AppLanguage.English))
        assertEquals("This song → next", previewTrackCaption("X", null, AppLanguage.English))
    }

    @Test
    fun summaryReadsSecondsAndTrim() = runTest {
        AppStrings.ensureLoadedAsync()
        assertEquals(
            "Pratinjau: lagu berikutnya masuk dengan crossfade 6 detik, outro panjang dipangkas",
            crossfadeSummary(seconds = 6, trimLongOutros = true, language = AppLanguage.Indonesian),
        )
        assertEquals(
            "Pratinjau: lagu berikutnya mulai tanpa crossfade",
            crossfadeSummary(seconds = 0, trimLongOutros = true, language = AppLanguage.Indonesian),
        )
    }

    @Test
    fun waveformIsDeterministicAndShaped() {
        val first = waveformHeights(40, seed = 7)
        val second = waveformHeights(40, seed = 7)
        assertEquals(first, second)
        assertTrue(first.all { it in 0.12f..1f })
        for (seed in 0..20) {
            val heights = waveformHeights(40, seed = seed)
            assertTrue(heights.all { it in 0.12f..1f }, "Out of bounds for seed $seed")
            assertTrue(heights.first() < 0.4f, "First bar too tall for seed $seed: ${heights.first()}")
            assertTrue(heights.last() < 0.4f, "Last bar too tall for seed $seed: ${heights.last()}")
        }
    }
}
