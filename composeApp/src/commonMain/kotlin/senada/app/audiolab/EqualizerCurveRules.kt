package senada.app.audiolab

import kotlin.math.abs
import kotlin.math.roundToInt
import senada.audio.EqPreset

internal const val EQ_MIN_DB = -12f
internal const val EQ_MAX_DB = 12f

internal val EqCurveLabelIndices = listOf(0, 2, 4, 6, 8)

private val LastBandIndex = EqPreset.FrequenciesHz.lastIndex

internal fun eqBandX(index: Int, widthPx: Float, edgePx: Float): Float {
    val usable = widthPx - 2f * edgePx
    return edgePx + index * usable / LastBandIndex.toFloat()
}

internal fun eqBandAt(x: Float, widthPx: Float, edgePx: Float, deadZonePx: Float): Int? {
    if (x < deadZonePx) return null
    val usable = widthPx - 2f * edgePx
    if (usable <= 0f) return 0
    val raw = ((x - edgePx) / usable * LastBandIndex.toFloat()).roundToInt()
    return raw.coerceIn(0, LastBandIndex)
}

internal fun eqGainToY(gainDb: Float, plotTop: Float, plotBottom: Float): Float {
    val clamped = gainDb.coerceIn(EQ_MIN_DB, EQ_MAX_DB)
    val fraction = (EQ_MAX_DB - clamped) / (EQ_MAX_DB - EQ_MIN_DB)
    return plotTop + fraction * (plotBottom - plotTop)
}

internal fun eqYToGain(y: Float, plotTop: Float, plotBottom: Float): Float {
    val height = plotBottom - plotTop
    if (height <= 0f) return 0f
    val fraction = ((y - plotTop) / height).coerceIn(0f, 1f)
    val rawGain = EQ_MAX_DB - fraction * (EQ_MAX_DB - EQ_MIN_DB)
    return snapHalfDb(rawGain, EQ_MIN_DB, EQ_MAX_DB)
}

internal fun curveGestureClaim(dx: Float, dy: Float, touchSlop: Float): Boolean? {
    val absX = abs(dx)
    val absY = abs(dy)
    return when {
        absY > touchSlop && absY > absX -> true
        absX > touchSlop && absX >= absY -> false
        else -> null
    }
}
