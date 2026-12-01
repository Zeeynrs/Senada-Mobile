package senada.widget

import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.tabs.displayTitle
import senada.app.tabs.subtitle
import senada.catalog.dailymix.DailyMix
import senada.playback.PlaybackState
import senada.resources.Res
import senada.resources.action_pause
import senada.resources.action_play
import senada.resources.daily_mix_shelf_title
import senada.resources.player_next
import senada.resources.player_previous
import senada.resources.widget_no_daily_mixes
import senada.resources.widget_nothing_playing
import senada.resources.widget_open_app

internal fun widgetLabels(language: AppLanguage) = WidgetLabels(
    nothingPlaying = AppStrings.get(Res.string.widget_nothing_playing, language),
    openApp = AppStrings.get(Res.string.widget_open_app, language),
    dailyMixes = AppStrings.get(Res.string.daily_mix_shelf_title, language),
    noDailyMixes = AppStrings.get(Res.string.widget_no_daily_mixes, language),
    play = AppStrings.get(Res.string.action_play, language),
    pause = AppStrings.get(Res.string.action_pause, language),
    next = AppStrings.get(Res.string.player_next, language),
    previous = AppStrings.get(Res.string.player_previous, language),
)

/**
 * Lagu terpilih, termasuk antrean yang dipulihkan dalam keadaan jeda. Sebelumnya selalu tersedia
 * selama ada lagu karena tombol itu juga mengulang lagu dari awal.
 */
internal fun widgetNowPlaying(state: PlaybackState): WidgetNowPlaying? {
    val track = state.currentEntry?.track ?: return null
    return WidgetNowPlaying(
        title = track.title,
        artist = track.artists.joinToString(),
        artworkUrl = track.artworkUrl,
        isPlaying = state.audio.isActive,
        canPrevious = true,
        canNext = state.canGoNext,
    )
}

internal fun widgetDailyMixes(mixes: List<DailyMix>, language: AppLanguage): List<WidgetDailyMix> =
    mixes.sortedBy(DailyMix::titleNumber).map { mix ->
        WidgetDailyMix(
            number = mix.titleNumber,
            title = mix.displayTitle(language),
            subtitle = mix.subtitle(language),
            artworkUrl = mix.artworkUrl,
        )
    }
