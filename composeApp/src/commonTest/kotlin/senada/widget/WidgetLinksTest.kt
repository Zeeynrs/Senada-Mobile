package senada.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetLinksTest {
    @Test
    fun widgetLinksRoundTrip() {
        assertEquals(WidgetLink.NowPlaying, parseWidgetLink(NOW_PLAYING_LINK))
        assertEquals(WidgetLink.DailyMix(1), parseWidgetLink(dailyMixLink(1)))
        assertEquals(WidgetLink.DailyMix(3), parseWidgetLink(" senada://daily-mix/3 "))
    }

    @Test
    fun otherLinksAreIgnored() {
        listOf(
            "senada://daily-mix/0",
            "senada://daily-mix/4",
            "senada://daily-mix/abc",
            "senada://daily-mix/",
            "senada://settings",
            "https://music.youtube.com/watch?v=abc",
            "",
        ).forEach { assertNull(parseWidgetLink(it), it) }
    }

    @Test
    fun inboxKeepsTheLinkUntilTheUiConsumesIt() {
        assertFalse(WidgetLinkInbox.offer("senada://unknown"))
        assertTrue(WidgetLinkInbox.offer(dailyMixLink(2)))
        assertEquals(WidgetLink.DailyMix(2), WidgetLinkInbox.pending.value)

        // Tautan yang sudah diganti tidak ikut terhapus oleh penanganan tautan lama.
        assertTrue(WidgetLinkInbox.offer(NOW_PLAYING_LINK))
        WidgetLinkInbox.consume(WidgetLink.DailyMix(2))
        assertEquals(WidgetLink.NowPlaying, WidgetLinkInbox.pending.value)

        WidgetLinkInbox.consume(WidgetLink.NowPlaying)
        assertNull(WidgetLinkInbox.pending.value)
    }
}
