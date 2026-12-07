package senada.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricCardLayoutTest {
    @Test
    fun fontShrinksForLongSelections() {
        assertEquals(30f, cardFontSizeSp(listOf("pendek")))
        assertTrue(cardFontSizeSp(List(4) { "x".repeat(60) }) < 30f)
        assertTrue(cardFontSizeSp(List(4) { "x".repeat(200) }) >= 18f)
    }

    @Test
    fun fontShrinksLinearlyBetweenNinetyAndTwoHundredFortyCharacters() {
        assertEquals(30f, cardFontSizeSp(listOf("x".repeat(90))))
        assertEquals(24f, cardFontSizeSp(listOf("x".repeat(100), "x".repeat(65))), absoluteTolerance = .001f)
        assertEquals(18f, cardFontSizeSp(List(4) { "x".repeat(60) }))
        assertEquals(18f, cardFontSizeSp(List(4) { "x".repeat(500) }))
    }

    @Test
    fun cjkCountsDouble() {
        // 60 huruf Han berbobot 120, sama dengan 120 huruf Latin.
        val han = cardFontSizeSp(listOf("夜".repeat(60)))
        assertTrue(han < 30f)
        assertEquals(cardFontSizeSp(listOf("x".repeat(120))), han)
        assertEquals(cardFontSizeSp(listOf("x".repeat(240))), cardFontSizeSp(listOf("사랑".repeat(60))))
        assertEquals(cardFontSizeSp(listOf("x".repeat(100))), cardFontSizeSp(listOf("さくら".repeat(10), "ab".repeat(20))))
    }

    @Test
    fun longCjkSelectionStopsAtEighteen() {
        assertEquals(18f, cardFontSizeSp(List(4) { "君の名前を呼んだ夜の街で".repeat(4) }))
    }

    @Test
    fun fittingStepsDownUntilLyricsFit() {
        assertEquals(30f, fittingCardFontSizeSp(30f) { true })
        assertEquals(22f, fittingCardFontSizeSp(30f) { it <= 22f })
        assertEquals(CARD_FONT_FLOOR_SP, fittingCardFontSizeSp(18f) { false })
    }

    @Test
    fun fittingNeverAsksBelowTheFloor() {
        val asked = mutableListOf<Float>()
        fittingCardFontSizeSp(13.5f) { asked += it; false }
        assertTrue(asked.all { it >= CARD_FONT_FLOOR_SP }, "$asked")
    }

    @Test
    fun cardIsStoryNineBySixteenAtThreeTimesDensity() {
        assertEquals(CARD_WIDTH_PX, CARD_WIDTH_DP * 3)
        assertEquals(CARD_HEIGHT_PX, CARD_HEIGHT_DP * 3)
        assertEquals(9 * CARD_HEIGHT_PX, 16 * CARD_WIDTH_PX)
    }

    @Test
    fun textStaysInsideStorySafeArea() {
        val safeTop = CARD_HEIGHT_DP * CARD_SAFE_FRACTION // 89,6 dp
        val safeBottom = CARD_HEIGHT_DP - safeTop // 550,4 dp
        assertTrue(CARD_HEADER_TOP_DP >= safeTop)
        assertTrue(CARD_HEADER_TOP_DP + CARD_ARTWORK_DP <= CARD_LYRICS_TOP_DP)
        assertTrue(CARD_LYRICS_TOP_DP + CARD_LYRICS_HEIGHT_DP <= CARD_FOOTER_TOP_DP)
        // Baseline footer paling bawah ≤ 548 dp, jadi seluruh baris footer ≤ 548 dp.
        assertTrue(CARD_FOOTER_TOP_DP + CARD_FOOTER_HEIGHT_DP <= 548)
        assertTrue(CARD_FOOTER_TOP_DP + CARD_FOOTER_HEIGHT_DP <= safeBottom)
    }
}
