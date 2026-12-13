package senada.app.nowplaying

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import senada.monotonicMillis

internal data class PositionScrubPlayback(val positionMs: Long, val isLoading: Boolean)

internal class PositionScrubState(
    private val entryId: Long?,
    durationMs: Long?,
    private val nowMs: () -> Long = ::monotonicMillis,
) {
    class PendingSeek(val targetMs: Long, val startedAtMs: Long)

    private val duration = durationMs?.takeIf { it > 0L }
    var touchedFraction by mutableStateOf<Float?>(null)
    var pendingSeek by mutableStateOf<PendingSeek?>(null)
        private set

    val previewPositionMs: Long?
        get() = touchedFraction?.let { fraction -> duration?.let { scrubPositionMs(fraction, it) } }
            ?: pendingSeek?.targetMs

    fun shownFraction(reportedMs: Long): Float =
        shownFraction(touchedFraction, pendingSeek?.targetMs ?: reportedMs, duration)

    fun release(fraction: Float, currentEntryId: Long?, seek: (Long) -> Unit) {
        val touched = touchedFraction != null
        touchedFraction = null
        val target = seekTargetOnRelease(if (touched) fraction else null, duration, entryId, currentEntryId) ?: return
        seekTo(target, seek)
    }

    fun seekTo(targetMs: Long, seek: (Long) -> Unit) {
        val duration = duration ?: return
        val target = targetMs.coerceIn(0L, duration)
        pendingSeek = PendingSeek(target, nowMs())
        seek(target)
    }

    fun step(reportedMs: Long, forward: Boolean, seek: (Long) -> Unit) {
        val duration = duration ?: return
        val position = reportedMs.coerceIn(0L, duration)
        val target = if (forward) {
            position + (duration - position).coerceAtMost(POSITION_A11Y_STEP_MS)
        } else {
            (position - POSITION_A11Y_STEP_MS).coerceAtLeast(0L)
        }
        seekTo(target, seek)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun holdUntilSettled(pending: PendingSeek, playback: Flow<PositionScrubPlayback>) {
        if (pendingSeek !== pending) return
        val maxRemaining = (pending.startedAtMs + POSITION_SCRUB_LOADING_TIMEOUT_MS - nowMs()).coerceAtLeast(0L)
        if (maxRemaining > 0L) {
            withTimeoutOrNull(maxRemaining) {
                playback.transformLatest { sample ->
                    val elapsed = (nowMs() - pending.startedAtMs).coerceAtLeast(0L)
                    val remaining = holdScrubRemainingMs(
                        targetMs = pending.targetMs,
                        reportedMs = sample.positionMs,
                        elapsedMs = elapsed,
                        isLoading = sample.isLoading,
                    )
                    if (remaining > 0L) delay(remaining)
                    emit(Unit)
                }.first()
            }
        }
        if (pendingSeek === pending) pendingSeek = null
    }
}
