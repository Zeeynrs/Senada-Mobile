package senada.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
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
        val scope = rememberCoroutineScope()
        val pressScale = remember { Animatable(1f) }
        var dragging by remember { mutableStateOf(false) }
        val drag = rememberTabDrag(
            center = center,
            tabWidth = tabWidth,
            tabCount = tabCount,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            onDragging = { dragging = it },
            onPress = { down ->
                val target = if (down) GlassStyle.lensPressScale else 1f
                val spring = if (down) GlassStyle.lensPressSpring else GlassStyle.lensReleaseSpring
                scope.launch {
                    if (look.animationScale == 0f) pressScale.snapTo(target)
                    else pressScale.animateTo(target, spring)
                }
            },
        )
        val lensActive by remember(center, pressScale) {
            derivedStateOf { center.isRunning || pressScale.value > 1.001f }
        }
        // The clear glass fades into the resting pill instead of switching in one frame.
        val liquidAmount = animateFloatAsState(
            targetValue = if (!GlassStyle.lensRefractsOnlyWhileMoving || lensActive || dragging) 1f else 0f,
            animationSpec = look.tweenOrSnap(GlassStyle.lensLiquidFadeMillis),
            label = "Dock lens glass",
        )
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
            TabLens(rendering, liquidAmount, center, pressScale, alpha, tabWidth, Modifier.matchParentSize())
        }
    }
}

/**
 * Pressing the bar swells the lens like a drop of glass; sliding moves it under the finger with a little lag,
 * so it stretches as it travels. On release the tab under it is selected, or it springs back over the current tab.
 * Taps are left to the tabs themselves.
 */
@Composable
private fun rememberTabDrag(
    center: Animatable<Float, AnimationVector1D>,
    tabWidth: Dp,
    tabCount: Int,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    onDragging: (Boolean) -> Unit,
    onPress: (Boolean) -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnDragging by rememberUpdatedState(onDragging)
    val currentOnPress by rememberUpdatedState(onPress)
    return remember(center, tabWidth, tabCount, scope) {
        Modifier.pointerInput(center, tabWidth, tabCount) {
            fun follow(x: Float) {
                val target = dragLensCenter(x.toDp(), TabInset, tabWidth, tabCount).value
                scope.launch { center.animateTo(target, GlassStyle.lensFollowSpring) }
            }
            fun release() {
                currentOnDragging(false)
                val index = tabIndexAt(center.targetValue.dp, TabInset, tabWidth, tabCount)
                val target = (TabInset + tabWidth * (index + 0.5f)).value
                // Glide into the tab first and switch screens once the lens has landed, so building the
                // new screen can't make the lens skip frames.
                scope.launch {
                    center.animateTo(target, GlassStyle.lensSettleSpring)
                    if (index != currentSelected) currentOnSelect(index)
                }
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                currentOnPress(true)
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                if (start != null) {
                    currentOnDragging(true)
                    follow(start.position.x)
                    horizontalDrag(start.id) { change ->
                        change.consume()
                        follow(change.position.x)
                    }
                    release()
                }
                currentOnPress(false)
            }
        }
    }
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
    liquidAmount: State<Float>,
    center: Animatable<Float, AnimationVector1D>,
    pressScale: Animatable<Float, AnimationVector1D>,
    alpha: State<Float>,
    tabWidth: Dp,
    modifier: Modifier,
) {
    val lens = modifier.layout { measurable, constraints ->
        val barWidth = constraints.maxWidth.toDp()
        val rest = restingLensSize(tabWidth, constraints.maxHeight.toDp())
        val scale = pressScale.value
        val size = lensSize(rest.width * scale, rest.height * scale, lensStretch(center.velocity))
        val x = lensCenterX(center.value.dp, rest.width, barWidth, overflow = 0.dp) - size.width / 2f
        val placeable = measurable.measure(Constraints.fixed(size.width.roundToPx(), size.height.roundToPx()))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeRelative(x.roundToPx(), (constraints.maxHeight - placeable.height) / 2)
        }
    }
    val showGlass by remember(liquidAmount) { derivedStateOf { liquidAmount.value > 0.001f } }
    val showPill by remember(liquidAmount) { derivedStateOf { liquidAmount.value < 0.999f } }
    if (showPill || rendering != GlassRendering.Liquid) {
        Box(
            lens.graphicsLayer {
                this.alpha = alpha.value * if (rendering == GlassRendering.Liquid) 1f - liquidAmount.value else 1f
            }.background(GlassStyle.solidLensFill, CircleShape),
        )
    }
    if (showGlass && rendering == GlassRendering.Liquid) {
        GlassPanel(CircleShape, lens.graphicsLayer { this.alpha = alpha.value * liquidAmount.value }, GlassKind.Lens) {}
    }
}
