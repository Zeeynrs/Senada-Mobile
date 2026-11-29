package senada.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals

class LyricsTranslationTest {
    @Test
    fun usesClosestTimestampOnceAndSkipsDistantTranslations() {
        val lyrics = listOf(LyricLine(1003L, "A"), LyricLine(1260L, "B"), LyricLine(1290L, "C"), LyricLine(4000L, "D"))
        val translations = parseLrcTranslations("[00:01.00]First\n[00:01.30]Closest\n[00:04.60]Too far")

        assertEquals(
            listOf("First", null, "Closest", null),
            lyrics.withTimestampTranslations(translations).map { it.translation },
        )
    }

    @Test
    fun keepsLeadTranslationAtDuplicateTimestamp() {
        val translations = parseLrcTranslations("[00:01.00]{bg}Echo\n[00:01.00]Lead\n[00:01.00]Other")

        assertEquals(mapOf(1000L to "Lead"), translations)
    }
}
