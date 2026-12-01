package senada.widget

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import senada.catalog.dailymix.MAX_DAILY_MIXES

internal const val NOW_PLAYING_LINK = "senada://now-playing"
private const val DAILY_MIX_LINK_PREFIX = "senada://daily-mix/"

internal fun dailyMixLink(number: Int): String = "$DAILY_MIX_LINK_PREFIX$number"

/** Tujuan saat widget diketuk. */
internal sealed interface WidgetLink {
    data object NowPlaying : WidgetLink

    data class DailyMix(val number: Int) : WidgetLink
}

/** Hanya menerima dua bentuk tautan widget; selain itu diabaikan. */
internal fun parseWidgetLink(url: String): WidgetLink? {
    val link = url.trim()
    if (link == NOW_PLAYING_LINK) return WidgetLink.NowPlaying
    if (!link.startsWith(DAILY_MIX_LINK_PREFIX)) return null
    val number = link.removePrefix(DAILY_MIX_LINK_PREFIX).toIntOrNull() ?: return null
    return if (number in 1..MAX_DAILY_MIXES) WidgetLink.DailyMix(number) else null
}

/**
 * Menyimpan tautan widget terakhir sampai UI menanganinya. Tautan bisa datang sebelum Compose siap,
 * misalnya saat aplikasi dibuka dingin dari widget.
 */
internal object WidgetLinkInbox {
    private val mutablePending = MutableStateFlow<WidgetLink?>(null)
    val pending: StateFlow<WidgetLink?> = mutablePending.asStateFlow()

    fun offer(url: String): Boolean {
        val link = parseWidgetLink(url) ?: return false
        mutablePending.value = link
        return true
    }

    fun consume(link: WidgetLink) {
        mutablePending.compareAndSet(link, null)
    }
}
