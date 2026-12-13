package senada.app.nowplaying

import kotlin.math.abs
import kotlin.math.roundToLong

internal const val POSITION_A11Y_STEP_MS = 5_000L
internal const val POSITION_SCRUB_TIMEOUT_MS = 800L

internal fun scrubFraction(x: Float, width: Float): Float =
    if (width > 0f) (x / width).coerceIn(0f, 1f) else 0f

internal fun scrubPositionMs(fraction: Float, durationMs: Long): Long =
    (fraction.coerceIn(0f, 1f).toDouble() * durationMs.coerceAtLeast(0L)).roundToLong()

internal fun remainingLabelMs(positionMs: Long, durationMs: Long): Long =
    (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)

internal fun shownFraction(scrub: Float?, positionMs: Long, durationMs: Long?): Float =
    scrub ?: if (durationMs != null && durationMs > 0L) {
        (positionMs.toDouble() / durationMs).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

internal fun seekTargetOnRelease(
    scrub: Float?,
    durationMs: Long?,
    startedOnEntry: Long?,
    currentEntry: Long?,
): Long? {
    if (scrub == null || durationMs == null || durationMs <= 0L || startedOnEntry != currentEntry) return null
    return scrubPositionMs(scrub, durationMs)
}

internal fun holdScrub(targetMs: Long, reportedMs: Long, elapsedMs: Long): Boolean =
    elapsedMs < POSITION_SCRUB_TIMEOUT_MS && abs(reportedMs - targetMs) > 1_500L
