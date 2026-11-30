package senada.library

import kotlinx.coroutines.withContext
import senada.catalog.dailymix.DailyMixLibrary

private const val DAILY_MIX_LIBRARY_WINDOW = 150L

/** Mengambil riwayat dan favorit yang lebih luas dari rak Discover, sekali saat mix perlu dibuat. */
internal suspend fun LibraryRepository.dailyMixLibrary(): DailyMixLibrary = withContext(dispatcher) {
    queries.transactionWithResult {
        DailyMixLibrary(
            history = queries.history(DAILY_MIX_LIBRARY_WINDOW, ::trackOf).executeAsList(),
            favorites = queries.favoritesPage(DAILY_MIX_LIBRARY_WINDOW, ::trackOf).executeAsList(),
            recentPlayCounts = queries.rankedTrackPlays(now() - PLAY_STATS_WINDOW_MS, DAILY_MIX_LIBRARY_WINDOW) {
                id, title, artists, duration, artwork, source, plays ->
                trackOf(id, title, artists, duration, artwork, source) to plays.toInt()
            }.executeAsList(),
        )
    }
}
