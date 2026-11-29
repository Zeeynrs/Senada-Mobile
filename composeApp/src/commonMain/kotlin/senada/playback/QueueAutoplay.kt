package senada.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
        seededEntryId = current.id
        scope.launch { extend(current.id, seed) }
    }

    private suspend fun extend(lastEntryId: Long, seed: Track) {
        if (!enabled()) return
        val found = try {
            radio(seed)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Tanpa jaringan antrean berakhir seperti biasa.
            return
        }
        val state = playback.state.value
        // Pengguna sudah menambah lagu atau mengubah urutan: radio ini tidak lagi menyambung antrean.
        if (state.queue.playOrder.lastOrNull()?.id != lastEntryId || state.queue.repeatMode != RepeatMode.Off) return
        val queued = state.queue.entries.mapTo(mutableSetOf()) { it.track.id }
        val fresh = found.filter { queued.add(it.id) }.take(AUTOPLAY_BATCH)
        if (fresh.isEmpty()) return
        val endedHere = state.currentEntry?.id == lastEntryId && state.audio.status == SampleAudioStatus.Ended
        playback.addAll(fresh)
        if (endedHere) playback.next()
    }

    private fun SampleAudioState.wantsMore() = isActive || status == SampleAudioStatus.Ended

    private companion object {
        const val AUTOPLAY_BATCH = 10
    }
}
