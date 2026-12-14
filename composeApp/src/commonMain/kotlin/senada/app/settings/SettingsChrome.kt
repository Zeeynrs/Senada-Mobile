package senada.app.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.appString
import senada.app.detail.glassFocusOverlay
import senada.app.glass.LocalLiquidState
import senada.app.minTouchTarget
import senada.app.shell.ProfileRoute
import senada.app.shell.SenadaIcons
import senada.resources.Res
import senada.resources.profile_back_to

private const val HAZE_ALPHA = 0.09f
private const val HAZE_RADIUS_X_FACTOR = 1.2f
private const val HAZE_RADIUS_Y_FACTOR = 0.5f
private const val HAZE_FADE_STOP = 0.7f
private const val HAZE_TOP_OFFSET_FACTOR = 0.05f
private const val SETTINGS_MIN_PADDING_DP = 16f
private const val SETTINGS_MAX_CONTENT_WIDTH_DP = 640f

private val BackPillShape = RoundedCornerShape(50)
private val BackPillHeight = 44.dp

internal fun settingsHazeRoute(route: ProfileRoute?): Boolean = when (route) {
    ProfileRoute.Appearance,
    ProfileRoute.Lyrics,
    ProfileRoute.Language,
    ProfileRoute.Playback,
    ProfileRoute.Backup,
    ProfileRoute.Storage,
    ProfileRoute.Developer,
    ProfileRoute.About,
    ProfileRoute.AudioLab,
    ProfileRoute.Equalizer,
    ProfileRoute.SoundFx,
    -> true
    ProfileRoute.Stats,
    ProfileRoute.MostPlayed,
    null,
    -> false
}

internal fun settingsHazeTranslation(firstVisibleIndex: Int, firstVisibleOffsetPx: Int): Float? =
    if (firstVisibleIndex != 0) null
    else if (firstVisibleOffsetPx == 0) 0f
    else -firstVisibleOffsetPx.toFloat()

internal fun settingsHorizontalPadding(widthDp: Float): Float =
    maxOf(SETTINGS_MIN_PADDING_DP, (widthDp - SETTINGS_MAX_CONTENT_WIDTH_DP) / 2f)

@Composable
internal fun settingsShellHorizontalPadding(maxWidth: Dp): Dp {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeHorizontal = with(density) {
        (WindowInsets.safeDrawing.getLeft(this, layoutDirection) +
            WindowInsets.safeDrawing.getRight(this, layoutDirection)).toDp()
    }
    return settingsHorizontalPadding((maxWidth - safeHorizontal).coerceAtLeast(0.dp).value).dp
}

internal fun LazyListScope.settingsItem(
    key: Any? = null,
    content: @Composable LazyItemScope.() -> Unit,
) {
    item(key = key) {
        CompositionLocalProvider(LocalLiquidState provides null) {
            content()
        }
    }
}

@Composable
internal fun SettingsHaze(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val offset = settingsHazeTranslation(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
                if (offset == null) {
                    alpha = 0f
                } else {
                    alpha = 1f
                    translationY = offset
                }
            },
    ) {
        val rx = size.width * HAZE_RADIUS_X_FACTOR
        val ry = size.height * HAZE_RADIUS_Y_FACTOR
        if (rx <= 0f || ry <= 0f) return@Canvas
        val center = Offset(size.width * 0.5f, -size.height * HAZE_TOP_OFFSET_FACTOR)
        val brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = HAZE_ALPHA),
            HAZE_FADE_STOP to Color.Transparent,
            center = center,
            radius = rx,
        )
        scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
            drawCircle(brush = brush, radius = rx, center = center)
        }
    }
}

@Composable
internal fun SettingsBackPill(
    label: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val backDescription = appString(Res.string.profile_back_to, label)
    Box(
        modifier = Modifier
            .minTouchTarget()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                contentDescription = backDescription
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        SettingsGlassSurface(
            shape = BackPillShape,
            modifier = Modifier.heightIn(min = BackPillHeight),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = BackPillHeight)
                    .glassFocusOverlay(focused, BackPillShape)
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = SenadaIcons.ChevronLeft,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
