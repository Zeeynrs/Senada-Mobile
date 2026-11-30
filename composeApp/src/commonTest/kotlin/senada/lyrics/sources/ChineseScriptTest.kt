package senada.lyrics.sources

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ChineseScriptTest {
    @Test
    fun traditionalCharactersBecomeSimplified() {
        assertEquals("告白气球 周杰伦", "告白氣球 周杰倫".toSimplifiedChinese())
        assertEquals("说好的幸福呢", "說好的幸福呢".toSimplifiedChinese())
        assertEquals("演员 薛之谦", "演員 薛之謙".toSimplifiedChinese())
    }

    @Test
    fun simplifiedAndLatinTextStayAsTheyAre() {
        assertEquals("告白气球", "告白气球".toSimplifiedChinese())
        val latin = "Circles - Post Malone"
        assertSame(latin, latin.toSimplifiedChinese())
    }
}
