package senada.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.model.Track

/**
 * Putar otomatis: saat lagu terakhir antrean mulai, lagu dari radio YouTube Music lagu itu ditambahkan
 * agar musik tidak berhenti. Mode ulangi dibiarkan apa adanya, dan setiap lagu terakhir hanya meminta radio sekali.
 *
 * Radio yang baru tiba setelah lagu terakhir selesai langsung diputar. Lagu yang ditambahkan pengguna
 * selama radio dimuat menang, sehingga radio itu dibuang.
 */
internal class QueueAutoplay(
    private val playback: PlaybackController,
    private val scope: CoroutineScope,
    private val enabled: suspend () -> Boolean,
    private val radio: suspend (Track) -> List<Track>,
) {
    private var seededEntryId: Long? = null
    private var failedEntryId: Long? = null
    private var failures = 0

    fun attach() {
        playback.addListener(::onChanged)
    }

    private fun onChanged(state: PlaybackState) {
        if (state.queue.repeatMode != RepeatMode.Off) return
        val current = state.currentEntry ?: return
        if (current.id == seededEntryId || !state.audio.wantsMore()) return
        val order = state.queue.playOrder
        val index = order.indexOfFirst { it.id == current.id }
        if (index != order.lastIndex) return
        val seed = order.subList(0, index + 1).lastOrNull { it.track.source == YOUTUBE_MUSIC_SOURCE }?.track ?: return
        if (current.id == failedEntryId && failures >= MAX_ATTEMPTS) return
        seededEntryId = current.id
        scope.launch {
            if (!extend(current.id, seed)) {
                // Tidak ada yang ditambahkan: perubahan status berikutnya boleh mencoba lagi, dengan batas.
                if (seededEntryId == current.id) seededEntryId = null
            }
        }
    }

    /** True bila radio tersambung ke antrean, atau sengaja tidak diminta karena putar otomatis mati. */
    private suspend fun extend(lastEntryId: Long, seed: Track): Boolean {
        if (!enabled()) return false
        val found = try {
            withTimeoutOrNull(RADIO_TIMEOUT_MS) { radio(seed) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (found == null) {
            // Tanpa jaringan antrean berakhir seperti biasa; dicoba ulang beberapa kali saja.
            if (failedEntryId != lastEntryId) failures = 0
            failedEntryId = lastEntryId
            failures++
            return false
        }
        val state = playback.state.value
        // Pengguna sudah menambah lagu atau mengubah urutan: radio ini tidak lagi menyambung antrean.
        if (state.queue.playOrder.lastOrNull()?.id != lastEntryId || state.queue.repeatMode != RepeatMode.Off) return false
        val queued = state.queue.entries.mapTo(mutableSetOf()) { it.track.id }
        val fresh = found.filter { queued.add(it.id) }.take(AUTOPLAY_BATCH)
        if (fresh.isEmpty()) return true
        val endedHere = state.currentEntry?.id == lastEntryId && state.audio.status == SampleAudioStatus.Ended
        playback.addAll(fresh)
        if (endedHere) playback.next()
        return true
    }

    private fun SampleAudioState.wantsMore() = isActive || status == SampleAudioStatus.Ended

    private companion object {
        const val AUTOPLAY_BATCH = 10
        const val MAX_ATTEMPTS = 3

        /** Radio yang terlambat jauh tidak lagi memulai musik yang mungkin sudah tidak diharapkan. */
        const val RADIO_TIMEOUT_MS = 15_000L
    }
}
