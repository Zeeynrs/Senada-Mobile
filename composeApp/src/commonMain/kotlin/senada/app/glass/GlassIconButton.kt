package senada.app.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.minTouchTarget
import senada.app.theme.LocalSenadaLook

@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    size: Dp = 64.dp,
    kind: GlassKind = if (selected) GlassKind.Lens else GlassKind.Panel,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) GlassStyle.iconPressScale else 1f,
        animationSpec = if (LocalSenadaLook.current.animationScale == 0f) snap() else GlassStyle.iconPressSpring,
        label = "Glass button scale",
    )
    Box(
        modifier.minTouchTarget()
            .clickable(
                interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(
            CircleShape,
            Modifier.size(size).graphicsLayer { scaleX = scale.value; scaleY = scale.value },
            kind,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}
