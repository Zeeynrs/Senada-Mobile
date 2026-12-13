package senada.app.nowplaying

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import senada.app.LocalAppLanguage
import senada.app.accessibleDuration
import senada.app.appString
import senada.app.excludeSystemGestures
import senada.app.playbackTime
import senada.app.theme.LocalSenadaLook
import senada.resources.Res
import senada.resources.player_position_back
import senada.resources.player_position_forward
import senada.resources.player_position_of

@Composable
internal fun PositionBar(
    positionMs: () -> Long,
    durationMs: Long?,
    entryId: Long?,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
    scale: Float,
    semanticsLabel: String,
    semanticsState: String,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs?.takeIf { it > 0L }
    val canSeek = enabled && duration != null
    val currentEntry by rememberUpdatedState(entryId)
    val latestPosition by rememberUpdatedState(positionMs)
    val latestSeek by rememberUpdatedState(onSeek)
    var touched by remember(entryId, duration, canSeek) { mutableStateOf<Float?>(null) }
    var pendingSeek by remember(entryId, duration, canSeek) { mutableStateOf<Long?>(null) }
    val seek: (Long) -> Unit = { target ->
        pendingSeek = target
        latestSeek(target)
    }
    LaunchedEffect(entryId, duration, canSeek, pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        withTimeoutOrNull(POSITION_SCRUB_TIMEOUT_MS) {
            snapshotFlow { latestPosition() }.first { !holdScrub(target, it, elapsedMs = 0L) }
        }
        pendingSeek = null
    }
    val scrub = touched ?: pendingSeek?.let { shownFraction(null, it, duration) }
    val preview = if (scrub != null && duration != null) scrubPositionMs(scrub, duration) else null
    val reportedSecond by remember { derivedStateOf { latestPosition().coerceAtLeast(0L) / 1_000L } }
    val touchHeight = (48.dp * scale).coerceAtLeast(48.dp)
    Box(modifier.fillMaxWidth().height(touchHeight)) {
        PositionTrack(scale, touched != null) { shownFraction(scrub, positionMs(), duration) }
        PositionTimes(preview ?: (reportedSecond * 1_000L), duration, touched != null, scale)
        val barSemantics = positionBarSemantics(
            semanticsLabel, preview?.let { spokenPlaybackPosition(it, duration) } ?: semanticsState,
            { preview ?: latestPosition() }, duration, canSeek, seek,
        )
        val gestures = if (canSeek) {
            Modifier.positionBarGestures(entryId, duration, { touched = it }) { fraction ->
                seekTargetOnRelease(fraction, duration, entryId, currentEntry)?.let(seek)
            }
        } else Modifier
        Box(Modifier.matchParentSize().excludeSystemGestures().then(barSemantics).then(gestures))
    }
}

@Composable
internal fun spokenPlaybackPosition(positionMs: Long, durationMs: Long?): String {
    val language = LocalAppLanguage.current
    val spokenPosition = accessibleDuration(positionMs, language)
    return if (durationMs == null) spokenPosition
    else appString(Res.string.player_position_of, spokenPosition, accessibleDuration(durationMs, language))
}

@Composable
private fun positionBarSemantics(
    label: String,
    state: String,
    positionMs: () -> Long,
    durationMs: Long?,
    enabled: Boolean,
    seek: (Long) -> Unit,
): Modifier {
    val forward = appString(Res.string.player_position_forward)
    val back = appString(Res.string.player_position_back)
    val steps = durationMs?.let { (it.toDouble() / POSITION_A11Y_STEP_MS).roundToInt().minus(1).coerceAtLeast(0) } ?: 0
    return Modifier.semantics {
        contentDescription = label
        stateDescription = state
        progressBarRangeInfo = ProgressBarRangeInfo(shownFraction(null, positionMs(), durationMs), 0f..1f, steps)
        if (enabled && durationMs != null) {
            setProgress { fraction ->
                if (!fraction.isFinite()) false else {
                    seek(scrubPositionMs(fraction, durationMs))
                    true
                }
            }
            customActions = listOf(
                CustomAccessibilityAction(back) {
                    seek((positionMs() - POSITION_A11Y_STEP_MS).coerceAtLeast(0L))
                    true
                },
                CustomAccessibilityAction(forward) {
                    seek((positionMs() + POSITION_A11Y_STEP_MS).coerceAtMost(durationMs))
                    true
                },
            )
        } else disabled()
    }
}

private fun Modifier.positionBarGestures(
    entryId: Long?,
    durationMs: Long?,
    onTouch: (Float?) -> Unit,
    onRelease: (Float) -> Unit,
): Modifier = pointerInput(entryId, durationMs) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onTouch(scrubFraction(down.position.x, size.width.toFloat()))
        try {
            val up = awaitPositionRelease(down) { x ->
                onTouch(scrubFraction(x, size.width.toFloat()))
            }
            if (up != null) onRelease(scrubFraction(up.position.x, size.width.toFloat()))
        } finally {
            onTouch(null)
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitPositionRelease(
    down: PointerInputChange,
    onDrag: (Float) -> Unit,
): PointerInputChange? {
    var dragging = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return null
        if (change.isConsumed) return null
        if (!change.pressed) {
            change.consume()
            return change
        }
        if (!dragging) {
            val delta = change.position - down.position
            val slop = viewConfiguration.touchSlop
            if (abs(delta.y) > slop && abs(delta.y) > abs(delta.x)) return null
            dragging = abs(delta.x) > slop
        }
        if (dragging) {
            change.consume()
            onDrag(change.position.x)
        }
    }
}

@Composable
private fun PositionTrack(scale: Float, touched: Boolean, fraction: () -> Float) {
    val target = (if (touched) 10.dp else 4.dp) * scale
    val animationScale = LocalSenadaLook.current.animationScale
    val animatedHeight by animateDpAsState(
        target,
        spring(
            dampingRatio = .7f,
            stiffness = Spring.StiffnessMediumLow / animationScale.coerceAtLeast(.1f).let { it * it },
        ),
        label = "Position bar thickness",
    )
    val trackColor = Color.White.copy(alpha = if (touched) .30f else .22f)
    Canvas(Modifier.fillMaxWidth().height(20.dp * scale)) {
        val height = (if (animationScale > 0f) animatedHeight else target).toPx()
        val top = (size.height - height) / 2f
        val corner = CornerRadius(height / 2f)
        val width = size.width * fraction()
        drawRoundRect(trackColor, Offset(0f, top), Size(size.width, height), corner)
        if (width > 0f) drawRoundRect(Color.White, Offset(0f, top), Size(width, height), corner)
    }
}

@Composable
private fun PositionTimes(positionMs: Long, durationMs: Long?, touched: Boolean, scale: Float) {
    val tint = Color.White.copy(alpha = if (touched) 1f else .60f)
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp * scale).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PositionTime(playbackTime(positionMs), tint, scale)
        if (durationMs != null) PositionTime("-${playbackTime(remainingLabelMs(positionMs, durationMs))}", tint, scale)
    }
}

@Composable
private fun PositionTime(text: String, tint: Color, scale: Float) {
    Text(text, color = tint, fontWeight = FontWeight.SemiBold, fontSize = playerSp(12, scale), lineHeight = playerSp(16, scale))
}
