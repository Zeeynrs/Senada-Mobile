package senada.app.tabs

import senada.app.nowplaying.PlaySource
import senada.model.Track
import senada.playback.PlaybackState
import senada.playback.QueueItem

/** Keadaan turunan murni untuk kartu Lanjutkan di bagian atas Beranda. */
internal sealed interface LanjutkanState {
    data object Welcome : LanjutkanState

    data class Resume(
        val track: Track,
        val positionMs: Long,
        val durationMs: Long?,
        val playing: Boolean,
        val source: PlaySource?,
    ) : LanjutkanState
}

/** Aturan tunggal pemilihan entri antrean untuk kartu Lanjutkan maupun lapisan terbang. */
internal fun lanjutkanEntry(state: PlaybackState): QueueItem? =
    state.currentEntry ?: state.queue.playOrder.firstOrNull()

internal fun lanjutkanState(state: PlaybackState, source: PlaySource?): LanjutkanState {
    val current = state.currentEntry
    val entry = lanjutkanEntry(state) ?: return LanjutkanState.Welcome
    val isCurrent = current == entry
    val durationMs = if (isCurrent) {
        state.audio.durationMs ?: entry.track.durationMs
    } else {
        entry.track.durationMs
    }
    val rawPosition = if (isCurrent) state.audio.positionMs else 0L
    val clampedPosition = if (durationMs != null && durationMs >= 0L) {
        rawPosition.coerceIn(0L, durationMs)
    } else {
        rawPosition.coerceAtLeast(0L)
    }
    return LanjutkanState.Resume(
        track = entry.track,
        positionMs = clampedPosition,
        durationMs = durationMs,
        playing = isCurrent && state.audio.isActive,
        source = source,
    )
}

internal val LanjutkanState.Resume.fraction: Float
    get() {
        val total = durationMs ?: return 0f
        if (total <= 0L) return 0f
        return (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

internal fun lanjutkanSubtitle(track: Track, fromLabel: String?): String {
    val artists = track.artists.filter { it.isNotBlank() }.joinToString(", ")
    val source = fromLabel?.takeIf { it.isNotBlank() }
    return listOfNotNull(artists.takeIf { it.isNotEmpty() }, source).joinToString(" · ")
}
