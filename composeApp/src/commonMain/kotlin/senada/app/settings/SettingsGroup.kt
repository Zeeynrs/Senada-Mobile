package senada.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.glass.GlassStyle
import senada.app.glass.LocalLiquidState
import senada.app.glass.liquidGlassSurface
import senada.app.glass.supportsLiquidShader
import senada.app.theme.LocalSenadaLook
import senada.app.theme.MonoLabel

internal enum class SettingsGlassLook { Liquid, Frosted, Solid }

internal fun settingsGlassLook(
    glassOn: Boolean,
    hasBackdrop: Boolean,
    shaderSupported: Boolean,
): SettingsGlassLook = when {
    !glassOn -> SettingsGlassLook.Solid
    hasBackdrop && shaderSupported -> SettingsGlassLook.Liquid
    else -> SettingsGlassLook.Frosted
}

internal val SettingsPanelShape = RoundedCornerShape(22.dp)

private val GroupLabelTopSpacing = 18.dp
private val GroupLabelBottomSpacing = 8.dp
private val GroupLabelInset = 4.dp
private val GroupFooterTopSpacing = 8.dp
private val DividerThickness = 1.dp

private val SettingsGlassFill = Color.White.copy(alpha = 0.06f)
private val SettingsDividerColor = Color.White.copy(alpha = 0.07f)
private val SettingsFooterColor = Color.White.copy(alpha = 0.55f)
private val SettingsGlassRim = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.55f),
    0.5f to Color.White.copy(alpha = 0.10f),
    1f to Color.White.copy(alpha = 0.35f),
    start = Offset.Zero,
    end = Offset.Infinite,
)

private class DividerOffsets {
    var ys = FloatArray(0)
    var count = 0
}

@Composable
internal fun SettingsGlassSurface(
    shape: Shape = SettingsPanelShape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalLiquidState.current
    val surface = when (settingsGlassLook(LocalSenadaLook.current.glass, backdrop != null, supportsLiquidShader())) {
        SettingsGlassLook.Liquid -> Modifier
            .clip(shape)
            .liquidGlassSurface(requireNotNull(backdrop), shape)
        SettingsGlassLook.Frosted -> Modifier
            .clip(shape)
            .background(SettingsGlassFill)
            .border(1.dp, SettingsGlassRim, shape)
        SettingsGlassLook.Solid -> Modifier
            .clip(shape)
            .background(GlassStyle.solidFill)
            .border(GlassStyle.solidBorderWidth, GlassStyle.solidBorder, shape)
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(modifier = modifier.then(surface), content = content)
    }
}

@Composable
internal fun SettingsGroup(
    label: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    footerLiveRegion: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            MonoLabel(
                text = label,
                modifier = Modifier
                    .padding(
                        start = GroupLabelInset,
                        end = GroupLabelInset,
                        top = GroupLabelTopSpacing,
                        bottom = GroupLabelBottomSpacing,
                    )
                    .semantics { heading() },
            )
        }
        SettingsGlassSurface(shape = SettingsPanelShape, modifier = Modifier.fillMaxWidth()) {
            SettingsDividedColumn(content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = SettingsFooterColor,
                modifier = Modifier
                    .padding(start = GroupLabelInset, end = GroupLabelInset, top = GroupFooterTopSpacing)
                    .then(if (footerLiveRegion) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
            )
        }
    }
}

@Composable
private fun SettingsDividedColumn(content: @Composable ColumnScope.() -> Unit) {
    val offsets = remember { DividerOffsets() }
    Column(Modifier.fillMaxWidth()) {
        val columnScope = this
        Layout(
            content = { columnScope.content() },
            modifier = Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                val stroke = DividerThickness.toPx()
                for (i in 0 until offsets.count) {
                    drawRect(
                        color = SettingsDividerColor,
                        topLeft = Offset(0f, offsets.ys[i]),
                        size = Size(size.width, stroke),
                    )
                }
            },
        ) { measurables, constraints ->
            measureDividedRows(measurables, constraints, DividerThickness.roundToPx(), offsets)
        }
    }
}

private fun MeasureScope.measureDividedRows(
    measurables: List<Measurable>,
    constraints: Constraints,
    dividerPx: Int,
    offsets: DividerOffsets,
): MeasureResult {
    val childConstraints = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
    } else {
        constraints.copy(minWidth = 0, minHeight = 0)
    }
    val placeables = measurables.map { it.measure(childConstraints) }
    val dividerSlots = (placeables.count { it.height > 0 } - 1).coerceAtLeast(0)
    if (offsets.ys.size < dividerSlots) offsets.ys = FloatArray(dividerSlots)
    var y = 0
    var visiblePlaced = 0
    var dividerIndex = 0
    val positions = IntArray(placeables.size)
    for (i in placeables.indices) {
        val placeable = placeables[i]
        if (placeable.height > 0 && visiblePlaced > 0) {
            offsets.ys[dividerIndex++] = y.toFloat()
            y += dividerPx
        }
        positions[i] = y
        y += placeable.height
        if (placeable.height > 0) visiblePlaced++
    }
    offsets.count = dividerIndex
    val width = if (constraints.hasBoundedWidth) {
        constraints.maxWidth
    } else {
        placeables.maxOfOrNull { it.width } ?: 0
    }.coerceIn(constraints.minWidth, constraints.maxWidth)
    return layout(width, y.coerceIn(constraints.minHeight, constraints.maxHeight)) {
        for (i in placeables.indices) {
            placeables[i].placeRelative(0, positions[i])
        }
    }
}
