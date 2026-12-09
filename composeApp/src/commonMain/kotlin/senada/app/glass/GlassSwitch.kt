package senada.app.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.senadaSwitchColors
import senada.app.theme.LocalSenadaLook
import senada.liquid.LiquidState
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.resources.Res
import senada.resources.state_off
import senada.resources.state_on

private val TrackWidth = 56.dp
private val TrackHeight = 32.dp
private val ThumbSize = 26.dp
private val ThumbPadding = 3.dp
private val ThumbTravel = TrackWidth - ThumbSize - ThumbPadding * 2

@Composable
internal fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val changing = enabled && (pressed || dragged)
    val look = LocalSenadaLook.current
    val colors = senadaSwitchColors(checked)
    val trackColor by animateColorAsState(colors.track, look.tweenOrSnap(150), label = "Switch track")
    val thumbColor by animateColorAsState(colors.thumb, look.tweenOrSnap(150), label = "Switch thumb")
    val position by animateFloatAsState(if (checked) 1f else 0f, controlLensSpring(), label = "Switch position")
    var dragPosition by remember { mutableFloatStateOf(0f) }
    val input = if (onCheckedChange == null) Modifier else switchInput(
        checked, enabled, onCheckedChange, interaction, onDrag = { dragPosition = it },
    )
    val source = rememberControlLiquidState(changing)
    CompositionLocalProvider(LocalLiquidState provides source) {
        Box(
            modifier.then(input).graphicsLayer { alpha = if (enabled) 1f else 0.38f },
            contentAlignment = Alignment.Center,
        ) {
            SwitchTrack(trackColor, source) {
                val widthScale by animateFloatAsState(
                    if (changing) GlassStyle.switchLensWidthScale else 1f, controlLensSpring(), label = "Switch lens",
                )
                val width = ThumbSize * widthScale
                val thumb = Modifier.offset {
                    val fraction = if (dragged) dragPosition else position
                    val x = ThumbPadding + ThumbTravel * fraction + (ThumbSize - width) / 2
                    IntOffset(x.roundToPx(), 0)
                }.size(width, ThumbSize)
                if (changing) GlassPanel(CircleShape, thumb, GlassKind.Lens) {}
                else Box(thumb.background(thumbColor, CircleShape))
            }
        }
    }
}

@Composable
private fun SwitchTrack(color: Color, state: LiquidState?, thumb: @Composable () -> Unit) {
    Box(Modifier.size(TrackWidth, TrackHeight), contentAlignment = Alignment.CenterStart) {
        val source = if (state != null) Modifier.liquefiable(state) else Modifier
        Box(Modifier.matchParentSize().then(source).background(color, CircleShape))
        thumb()
    }
}

@Composable
private fun switchInput(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    interaction: MutableInteractionSource,
    onDrag: (Float) -> Unit,
): Modifier {
    val travel = with(LocalDensity.current) { ThumbTravel.toPx() }
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val description = appString(if (checked) Res.string.state_on else Res.string.state_off)
    var fraction by remember { mutableFloatStateOf(0f) }
    val latestDrag by rememberUpdatedState(onDrag)
    val drag = rememberDraggableState { delta ->
        fraction = (fraction + delta / travel).coerceIn(0f, 1f)
        latestDrag(fraction)
    }
    return Modifier.minTouchTarget().toggleable(
        value = checked,
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        role = Role.Switch,
        onValueChange = onCheckedChange,
    )
        .semantics { stateDescription = description }
        .draggable(
            state = drag,
            orientation = Orientation.Horizontal,
            enabled = enabled,
            interactionSource = interaction,
            reverseDirection = rightToLeft,
            onDragStarted = {
                fraction = if (checked) 1f else 0f
                latestDrag(fraction)
            },
            onDragStopped = {
                val next = fraction >= 0.5f
                if (enabled && next != checked) onCheckedChange(next)
            },
        )
}

@Composable
internal fun rememberControlLiquidState(active: Boolean): LiquidState? {
    val source = rememberLiquidState()
    return source.takeIf { active && LocalSenadaLook.current.glass && LocalLiquidState.current != null }
}

@Composable
internal fun controlLensSpring() = if (LocalSenadaLook.current.animationScale == 0f) snap<Float>() else GlassStyle.lensSpring
