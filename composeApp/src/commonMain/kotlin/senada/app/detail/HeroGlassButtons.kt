package senada.app.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.glass.GlassKind
import senada.app.glass.GlassPanel
import senada.app.glass.glassIconShadow
import senada.app.minTouchTarget

private const val DISABLED_CONTENT_ALPHA = 0.38f
private const val FOCUS_FILL_ALPHA = 0.12f
private const val FOCUS_BORDER_ALPHA = 0.60f
private val FOCUS_BORDER_WIDTH = 2.dp
private val HeroPillShape = RoundedCornerShape(50)

internal fun Modifier.glassFocusOverlay(focused: Boolean, shape: Shape): Modifier =
    if (!focused) {
        this
    } else {
        this
            .background(Color.White.copy(alpha = FOCUS_FILL_ALPHA), shape)
            .border(FOCUS_BORDER_WIDTH, Color.White.copy(alpha = FOCUS_BORDER_ALPHA), shape)
    }

@Composable
internal fun HeroGlassCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val iconSize = when {
        size >= 52.dp -> 24.dp
        size <= 40.dp -> 18.dp
        else -> 20.dp
    }
    Box(
        modifier = modifier
            .minTouchTarget()
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(shape = CircleShape, modifier = Modifier.size(size), kind = GlassKind.Lens) {
            Box(Modifier.fillMaxSize().glassFocusOverlay(focused, CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(iconSize)
                        .graphicsLayer { alpha = if (enabled) 1f else DISABLED_CONTENT_ALPHA }
                        .glassIconShadow(icon),
                )
            }
        }
    }
}

@Composable
internal fun HeroGlassPill(
    text: String,
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    fillWidth: Boolean = false,
    stateDescription: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentAlpha = if (enabled) 1f else DISABLED_CONTENT_ALPHA
    val widthModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier
    Box(
        modifier = modifier
            .minTouchTarget()
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                stateDescription?.let { this.stateDescription = it }
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(shape = HeroPillShape, modifier = widthModifier.heightIn(min = height), kind = GlassKind.Panel) {
            HeroGlassPillContent(
                text = text,
                icon = icon,
                contentAlpha = contentAlpha,
                modifier = widthModifier.heightIn(min = height).glassFocusOverlay(focused, HeroPillShape),
            )
        }
    }
}

@Composable
private fun HeroGlassPillContent(
    text: String,
    icon: ImageVector?,
    contentAlpha: Float,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 18.dp, vertical = 8.dp).graphicsLayer { alpha = contentAlpha },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp).glassIconShadow(icon),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                shadow = LocalTextStyle.current.shadow,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
