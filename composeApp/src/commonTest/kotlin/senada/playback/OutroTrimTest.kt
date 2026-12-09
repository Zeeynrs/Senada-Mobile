package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OutroTrimTest {
    @Test
    fun aLongOutroIsCutShortlyAfterTheLastVocal() =
        assertEquals(31_500L, outroCutAtMs(30_000L, 60_000L, 60_000L))

    @Test
    fun exactlyTwentySecondsStillCounts() =
        assertEquals(41_500L, outroCutAtMs(40_000L, 60_000L, 60_000L))

    @Test
    fun aShortOutroIsKept() = assertNull(outroCutAtMs(40_001L, 60_000L, 60_000L))

    @Test
    fun audioWithinThreeSecondsOfTheCatalogIsTrusted() =
        assertEquals(31_500L, outroCutAtMs(30_000L, 57_000L, 60_000L))

    @Test
    fun anotherVersionOfTheAudioIsNotTrusted() {
        assertNull(outroCutAtMs(30_000L, 56_999L, 60_000L))
        assertNull(outroCutAtMs(30_000L, 63_001L, 60_000L))
    }

    @Test
    fun anUnknownCatalogLengthIsNotTrusted() {
        assertNull(outroCutAtMs(30_000L, null, 60_000L))
        assertNull(outroCutAtMs(30_000L, 0L, 60_000L))
    }
}
