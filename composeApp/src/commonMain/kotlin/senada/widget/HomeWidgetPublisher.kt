package senada.widget

import coil3.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.appearanceStore
import senada.catalog.dailymix.DailyMix
import senada.catalog.dailymix.dailyMixStore
import senada.playback.PlaybackController
import senada.playback.PlaybackState

/** Jeda singkat agar rentetan perubahan (lagu berganti lalu mulai diputar) cukup sekali dikirim. */
internal const val WIDGET_PUBLISH_DEBOUNCE_MS = 300L

/**
 * Menggabungkan lagu yang diputar, mix harian, dan bahasa aplikasi menjadi satu [HomeWidgetSnapshot].
 * Posisi pemutaran tidak ikut, jadi detak posisi tidak memicu pembaruan widget.
 */
internal class HomeWidgetPublisher(
    private val playback: Flow<PlaybackState>,
    private val dailyMixes: Flow<List<DailyMix>>,
    private val language: Flow<AppLanguage>,
    private val publish: suspend (HomeWidgetSnapshot) -> Unit,
    private val debounceMs: Long = WIDGET_PUBLISH_DEBOUNCE_MS,
) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope): Job = scope.launch {
        combine(
            playback.map(::widgetNowPlaying).distinctUntilChanged(),
            dailyMixes.distinctUntilChanged(),
            language.distinctUntilChanged(),
        ) { nowPlaying, mixes, lang ->
            HomeWidgetSnapshot(widgetLabels(lang), nowPlaying, widgetDailyMixes(mixes, lang))
        }
            .distinctUntilChanged()
            .debounce(debounceMs)
            .collect { publish(it) }
    }
}

/**
 * Mix harian terakhir untuk widget. Beranda memperbaruinya setelah memuat atau membuat mix; sebelum
 * itu widget memakai cache yang tersimpan.
 */
internal object DailyMixFeed {
    private val latest = MutableStateFlow<List<DailyMix>?>(null)

    fun update(mixes: List<DailyMix>) {
        latest.value = mixes
    }

    fun mixes(loadCached: () -> List<DailyMix>): Flow<List<DailyMix>> =
        latest.filterNotNull().onStart { if (latest.value == null) emit(loadCached()) }
}

/**
 * Memulai widget untuk seluruh proses. Bahasa dibaca dari pengaturan karena proses bisa hidup
 * tanpa UI (audio latar atau tombol widget), saat bahasa aplikasi belum dipasang oleh tema.
 */
internal fun startHomeWidgets(
    context: PlatformContext,
    playback: PlaybackController,
    scope: CoroutineScope,
    publish: suspend (HomeWidgetSnapshot) -> Unit,
): Job {
    AppStrings.setLanguage(appearanceStore(context).load().language)
    return HomeWidgetPublisher(
        playback = playback.state,
        dailyMixes = DailyMixFeed.mixes { dailyMixStore(context).load().mixes },
        language = AppStrings.languageFlow,
        publish = publish,
    ).start(scope)
}
