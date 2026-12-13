package senada.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import senada.app.theme.LocalSenadaLook
import senada.liquid.liquefiable

private val TabInset = 3.dp

@Composable
internal fun GlassTabBar(
    tabCount: Int,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
    compactContent: (@Composable BoxScope.() -> Unit)? = null,
    tab: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    val state = LocalLiquidState.current
    val look = LocalSenadaLook.current
    val rendering = glassRendering(look.glass, state != null)
    val source = remember(state, rendering) {
        if (state != null && rendering == GlassRendering.Liquid) Modifier.liquefiable(state) else Modifier
    }
    val alpha = animateFloatAsState(
        lensAlphaTarget(selectedIndex, compact), look.tweenOrSnap(GlassStyle.lensFadeMillis), label = "Dock lens alpha",
    )
    val showLens by remember(alpha) { derivedStateOf { alpha.value > 0f } }
    BoxWithConstraints(modifier) {
        val tabWidth = (maxWidth - TabInset * 2) / tabCount.toFloat()
        val targetX = selectedIndex?.let { TabInset + tabWidth * (it + 0.5f) }
        val center = remember { Animatable((targetX ?: maxWidth / 2f).value) }
        var lastTab by remember { mutableStateOf(selectedIndex) }
        LaunchedEffect(targetX, compact, look.animationScale) {
            if (targetX != null && !compact) {
                val movedBetweenTabs = lastTab != selectedIndex && look.animationScale != 0f
                lastTab = selectedIndex
                if (movedBetweenTabs) center.animateTo(targetX.value, GlassStyle.lensSpring)
                else center.snapTo(targetX.value)
            }
        }
        var dragging by remember { mutableStateOf(false) }
        val drag = rememberTabDrag(center, tabWidth, tabCount, selectedIndex, onSelect) { dragging = it }
        val lensRendering = if (GlassStyle.lensRefractsOnlyWhileMoving && !center.isRunning && !dragging) {
            GlassRendering.Solid
        } else rendering
        val canDrag = !compact && selectedIndex != null
        val barModifier = remember(source, canDrag, drag) {
            Modifier.fillMaxSize().then(source).then(if (canDrag) drag else Modifier)
        }
        GlassPanel(CircleShape, barModifier) {
            if (compact) {
                if (compactContent != null) compactContent() else selectedIndex?.let { tab(it, true) }
            } else {
                GlassTabItems(tabCount, selectedIndex, onSelect, tab)
            }
        }
        if (showLens) {
            TabLens(lensRendering, center, alpha, Modifier.matchParentSize())
        }
    }
}

/**
 * Lets a finger slide the lens along the bar. The lens follows the finger and, on release,
 * the tab under it is selected; releasing over the current tab springs the lens back.
 */
@Composable
private fun rememberTabDrag(
    center: Animatable<Float, AnimationVector1D>,
    tabWidth: Dp,
    tabCount: Int,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    onDragging: (Boolean) -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnDragging by rememberUpdatedState(onDragging)
    return remember(center, tabWidth, tabCount, scope) {
        Modifier.pointerInput(center, tabWidth, tabCount) {
            fun follow(x: Float) = scope.launch { center.snapTo(dragLensCenter(x.toDp(), TabInset, tabWidth, tabCount).value) }
            fun release() {
                currentOnDragging(false)
                val index = tabIndexAt(center.value.dp, TabInset, tabWidth, tabCount)
                if (index != currentSelected) {
                    currentOnSelect(index)
                } else {
                    scope.springLensTo(center, TabInset + tabWidth * (index + 0.5f))
                }
            }
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    currentOnDragging(true)
                    follow(offset.x)
                },
                onDragEnd = { release() },
                onDragCancel = { release() },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    follow(change.position.x)
                },
            )
        }
    }
}

private fun CoroutineScope.springLensTo(center: Animatable<Float, AnimationVector1D>, target: Dp) {
    launch { center.animateTo(target.value, GlassStyle.lensSpring) }
}

@Composable
private fun GlassTabItems(
    count: Int,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    tab: @Composable (Int, Boolean) -> Unit,
) {
    Row(Modifier.fillMaxSize().padding(TabInset)) {
        repeat(count) { index ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .selectable(selected, interactionSource = null, indication = null, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) { tab(index, selected) }
        }
    }
}

@Composable
private fun TabLens(
    rendering: GlassRendering,
    center: Animatable<Float, AnimationVector1D>,
    alpha: State<Float>,
    modifier: Modifier,
) {
    val lens = modifier.layout { measurable, constraints ->
        val barWidth = constraints.maxWidth.toDp()
        val barHeight = constraints.maxHeight.toDp()
        val size = lensSize(GlassStyle.lensWidth, barHeight + GlassStyle.lensExtraHeight, lensStretch(center.velocity))
        val width = size.width.coerceAtMost(barWidth + GlassStyle.lensOverflow * 2)
        val x = lensCenterX(center.value.dp, width, barWidth) - width / 2f
        val placeable = measurable.measure(Constraints.fixed(width.roundToPx(), size.height.roundToPx()))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeRelative(x.roundToPx(), (constraints.maxHeight - placeable.height) / 2)
        }
    }.graphicsLayer { this.alpha = alpha.value }
    if (rendering == GlassRendering.Liquid) {
        GlassPanel(CircleShape, lens, GlassKind.Lens) {}
    } else {
        Box(lens.background(GlassStyle.solidLensFill, CircleShape))
    }
}
