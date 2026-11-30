package senada.catalog.dailymix

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import senada.catalog.CatalogException
import senada.catalog.youtube.DiscoverSource

internal data class DailyMixState(
    val mixes: List<DailyMix> = emptyList(),
    val loading: Boolean = false,
)

/** Memuat mix dari cache lokal dan mengelola jatah radio per tanggal. */
internal class DailyMixRepository(
    private val store: DailyMixStore,
    private val source: DiscoverSource,
    private val loadLibrary: suspend () -> DailyMixLibrary,
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(DailyMixState())
    val state = mutableState.asStateFlow()

    suspend fun refresh(date: LocalDate, saveData: () -> Boolean) = mutex.withLock {
        var snapshot = store.load()
        val previous = snapshot.mixes
        mutableState.value = DailyMixState(previous)
        if (previous.firstOrNull()?.date == date || saveData()) return@withLock
        if (snapshot.attemptDate != date) snapshot = snapshot.copy(attemptDate = date, radioCalls = 0)
        val remaining = MAX_DAILY_MIXES - snapshot.radioCalls
        if (remaining == 0) return@withLock

        try {
            val library = loadLibrary()
            val callsBefore = snapshot.radioCalls
            val generated = buildDailyMixes(date, library, maxAnchors = remaining) { videoId ->
                if (saveData()) throw DataSaverActive()
                mutableState.value = DailyMixState(previous, loading = previous.isEmpty())
                snapshot = snapshot.copy(radioCalls = snapshot.radioCalls + 1)
                // Catat sebelum permintaan agar proses yang terhenti tetap memakai jatah.
                store.save(snapshot)
                try {
                    source.radio(videoId)
                } catch (e: CatalogException) {
                    if (e.kind != CatalogException.Kind.RateLimited) {
                        snapshot = snapshot.copy(radioCalls = snapshot.radioCalls - 1)
                        store.save(snapshot)
                    }
                    throw e
                }
            }
            if (generated.isNotEmpty() || (previous.isNotEmpty() && callsBefore == snapshot.radioCalls)) {
                store.save(snapshot.copy(mixes = generated))
                mutableState.value = DailyMixState(generated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Pertahankan cache terakhir bila radio gagal atau penghemat data mulai aktif.
        } finally {
            mutableState.value = mutableState.value.copy(loading = false)
        }
    }

    private class DataSaverActive : Exception()
}
