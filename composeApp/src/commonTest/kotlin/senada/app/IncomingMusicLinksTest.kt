package senada.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IncomingMusicLinksTest {
    @Test
    fun keepsTheLatestShareUntilThatRequestIsHandled() {
        val links = IncomingMusicLinks()
        val text = "https://youtu.be/dQw4w9WgXcQ"
        links.offer(text)
        val first = assertNotNull(links.pending.value)
        links.offer(text)
        val second = assertNotNull(links.pending.value)
        assertNotSame(first, second)
        links.consume(first)
        assertEquals(text, links.pending.value?.text)
        links.consume(second)
        assertNull(links.pending.value)
    }
}
