package senada.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import senada.app.AppStrings
import senada.app.LibraryActions
import senada.app.nowplaying.PlaySource
import senada.app.tabs.displayTitle
import senada.catalog.dailymix.dailyMixStore
import senada.playback.PlaybackController
import senada.widget.WidgetLink
import senada.widget.WidgetLinkInbox

/**
 * Membuka tujuan ketukan widget: layar Sedang diputar, atau memutar mix harian lalu membuka
 * halamannya. Mix dibaca dari cache yang sama dengan Beranda, jadi isinya sama dengan widget.
 */
@Composable
internal fun WidgetLinkHandler(navigator: AppNavigator, actions: LibraryActions, playback: PlaybackController) {
    val context = LocalPlatformContext.current
    LaunchedEffect(navigator, actions, playback, context) {
        WidgetLinkInbox.pending.collectLatest { link ->
            if (link == null) return@collectLatest
            when (link) {
                WidgetLink.NowPlaying -> if (playback.state.value.currentEntry != null) navigator.openNowPlaying()
                is WidgetLink.DailyMix -> {
                    val mix = withContext(Dispatchers.IO) {
                        dailyMixStore(context).load().mixes.firstOrNull { it.titleNumber == link.number }
                    }
                    if (mix != null) {
                        val title = mix.displayTitle(AppStrings.currentLanguage)
                        actions.playAll(mix.tracks, PlaySource.Playlist.fromCatalog(mix.id, title), resetShuffle = true)
                        navigator.openDailyMix(mix)
                    }
                }
            }
            WidgetLinkInbox.consume(link)
        }
    }
}
