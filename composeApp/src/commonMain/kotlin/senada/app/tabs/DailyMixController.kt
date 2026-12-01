package senada.app.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import coil3.compose.LocalPlatformContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import senada.app.SenadaSources
import senada.catalog.dailymix.DailyMixRepository
import senada.catalog.dailymix.DailyMixState
import senada.catalog.dailymix.dailyMixStore
import senada.library.LibraryRepository
import senada.library.dailyMixLibrary
import senada.widget.DailyMixFeed

/** Memuat di latar saat Beranda terlihat dan menyegarkan saat tanggal lokal berganti. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun rememberDailyMixes(
    library: LibraryRepository,
    homeVisible: Boolean,
    saveData: Boolean,
    hasListeningSignal: Boolean,
): DailyMixState {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val latestSaveData by rememberUpdatedState(saveData)
    val repository = remember(library, context) {
        DailyMixRepository(dailyMixStore(context), SenadaSources.discover, library::dailyMixLibrary)
    }

    // Widget mengikuti mix yang dimuat atau dibuat Beranda; nilai awal kosong bukan hasil muat.
    LaunchedEffect(repository) {
        repository.state.drop(1).collect { DailyMixFeed.update(it.mixes) }
    }

    LaunchedEffect(repository, homeVisible, saveData, hasListeningSignal) {
        if (!homeVisible) return@LaunchedEffect
        while (true) {
            val zone = TimeZone.currentSystemDefault()
            val now = Clock.System.now()
            val date = now.toLocalDateTime(zone).date
            // Pindah tab tidak membatalkan radio yang sudah memakai jatah harian.
            scope.launch(Dispatchers.IO) { repository.refresh(date) { latestSaveData } }
            val midnight = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
            delay((midnight - now).inWholeMilliseconds.coerceAtLeast(1))
        }
    }
    return repository.state.collectAsState().value
}
