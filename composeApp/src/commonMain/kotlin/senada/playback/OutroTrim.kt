package senada.playback

import kotlin.math.abs

internal const val MIN_TRIMMED_OUTRO_MS = 20_000L
internal const val OUTRO_TRIM_PAD_MS = 1_500L
internal const val MAX_AUDIO_LENGTH_MISMATCH_MS = 3_000L

internal fun outroCutAtMs(vocalEndMs: Long, catalogDurationMs: Long?, audioDurationMs: Long): Long? {
    if (catalogDurationMs == null || catalogDurationMs <= 0L || audioDurationMs <= 0L) return null
    if (abs(audioDurationMs - catalogDurationMs) > MAX_AUDIO_LENGTH_MISMATCH_MS) return null
    if (audioDurationMs - vocalEndMs < MIN_TRIMMED_OUTRO_MS) return null
    return vocalEndMs + OUTRO_TRIM_PAD_MS
}
