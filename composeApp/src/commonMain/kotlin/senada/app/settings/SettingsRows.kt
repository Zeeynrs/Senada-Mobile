package senada.app.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import senada.app.appString
import senada.app.detail.glassFocusOverlay
import senada.app.glass.GlassSlider
import senada.app.glass.GlassSwitch
import senada.app.glass.LocalLiquidState
import senada.app.minTouchTarget
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.liquid.rememberLiquidState
import senada.resources.Res
import senada.resources.state_active
import senada.resources.state_locked_by_system
import senada.resources.state_not_selected
import senada.resources.state_off
import senada.resources.state_on
import senada.resources.state_selected
import senada.resources.state_selected_by_system

private val RowMinHeight = 56.dp
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val ChipShape = RoundedCornerShape(16.dp)
private val NavIconShape = RoundedCornerShape(10.dp)
private val PillButtonShape = RoundedCornerShape(50)
private val PillButtonHeight = 44.dp
private val DescriptionColor = Color.White.copy(alpha = 0.55f)
private val UnselectedChipColor = Color.White.copy(alpha = 0.08f)
private val NavIconBackground = Color.White.copy(alpha = 0.10f)
private val NavChevronColor = Color.White.copy(alpha = 0.45f)
private const val DISABLED_ALPHA = 0.38f
private const val LOCKED_ALPHA = 0.45f
private const val LARGE_FONT_SCALE = 1.5f
private const val CHIP_TRANSITION_MS = 150

@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    description: String? = null,
    enabled: Boolean = true,
) {
    val stateLabel = appString(if (checked) Res.string.state_on else Res.string.state_off)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = stateLabel }
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsRowText(
            title = title,
            description = description,
            modifier = Modifier.weight(1f).graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA },
        )
        GlassSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun SettingsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    onChange: (Float) -> Unit,
    description: String? = null,
    enabled: Boolean = true,
    contentDescription: String? = null,
    stateDescription: String? = null,
) {
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    val headerAlpha = if (enabled) 1f else DISABLED_ALPHA
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (largeFont) {
            Column(
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = headerAlpha },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                RowTitleText(title)
                RowValueText(valueLabel)
                if (!description.isNullOrBlank()) RowDescriptionText(description)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = headerAlpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsRowText(title = title, description = description, modifier = Modifier.weight(1f))
                RowValueText(valueLabel)
            }
        }
        val sliderLiquid = rememberLiquidState()
        CompositionLocalProvider(LocalLiquidState provides sliderLiquid) {
            GlassSlider(
                value = value,
                valueRange = valueRange,
                step = step,
                enabled = enabled,
                contentDescription = contentDescription ?: title,
                stateDescription = stateDescription ?: valueLabel,
                onValueChange = onChange,
            )
        }
    }
}

@Composable
internal fun <T> SettingsChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    description: String? = null,
    enabled: Boolean = true,
    locked: (T) -> Boolean = { false },
    lockedDescription: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingsRowText(
            title = title,
            description = description,
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            for (option in options) {
                SettingsChip(
                    label = label(option),
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    locked = locked(option),
                    lockedDescription = lockedDescription,
                )
            }
        }
    }
}

@Composable
internal fun SettingsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    locked: Boolean = false,
    lockedDescription: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    contentDescription: String? = null,
) {
    val look = LocalSenadaLook.current
    val background by animateColorAsState(
        targetValue = if (selected) Color.White else UnselectedChipColor,
        animationSpec = look.tweenOrSnap(CHIP_TRANSITION_MS),
        label = "SettingsChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.Black else Color.White,
        animationSpec = look.tweenOrSnap(CHIP_TRANSITION_MS),
        label = "SettingsChipFg",
    )
    val stateLabel = chipStateLabel(selected, locked, lockedDescription)
    val visualAlpha = when {
        !enabled -> DISABLED_ALPHA
        locked && !selected -> LOCKED_ALPHA
        else -> 1f
    }
    Box(
        modifier = Modifier
            .minTouchTarget()
            .chipInteraction(
                selected = selected,
                enabled = enabled && !locked,
                stateLabel = stateLabel,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                contentDescription = contentDescription,
            ),
        contentAlignment = Alignment.Center,
    ) {
        SettingsChipVisual(
            label = label,
            background = background,
            contentColor = contentColor,
            alpha = visualAlpha,
            hideLabelFromSemantics = contentDescription != null,
        )
    }
}

@Composable
private fun chipStateLabel(selected: Boolean, locked: Boolean, lockedDescription: String?): String {
    val systemLocked = appString(Res.string.state_locked_by_system)
    return when {
        locked && selected -> if (lockedDescription == null || lockedDescription == systemLocked) {
            appString(Res.string.state_selected_by_system)
        } else {
            lockedDescription
        }
        locked -> lockedDescription ?: systemLocked
        selected -> appString(Res.string.state_selected)
        else -> appString(Res.string.state_not_selected)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.chipInteraction(
    selected: Boolean,
    enabled: Boolean,
    stateLabel: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onLongClickLabel: String?,
    contentDescription: String?,
): Modifier = when {
    onLongClick != null -> combinedClickable(
        enabled = enabled,
        role = Role.Button,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick,
        onClick = onClick,
    ).semantics {
        this.selected = selected
        stateDescription = stateLabel
        if (contentDescription != null) this.contentDescription = contentDescription
        if (!enabled) disabled()
        if (enabled && onLongClickLabel != null) {
            customActions = listOf(CustomAccessibilityAction(onLongClickLabel) {
                onLongClick()
                true
            })
        }
    }
    contentDescription != null -> clickable(
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
    ).semantics {
        this.contentDescription = contentDescription
        if (!enabled) disabled()
    }
    else -> selectable(
        selected = selected,
        enabled = enabled,
        role = Role.RadioButton,
        onClick = onClick,
    ).semantics { stateDescription = stateLabel }
}

@Composable
private fun SettingsChipVisual(
    label: String,
    background: Color,
    contentColor: Color,
    alpha: Float,
    hideLabelFromSemantics: Boolean,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(ChipShape)
            .background(background)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 18.sp,
                letterSpacing = 0.em,
            ),
            color = contentColor,
            modifier = if (hideLabelFromSemantics) Modifier.clearAndSetSemantics {} else Modifier,
        )
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    value: String? = null,
    icon: ImageVector? = null,
    description: String? = null,
) {
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.size(30.dp).background(NavIconBackground, NavIconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RowTitleText(title)
            if (largeFont && !value.isNullOrBlank()) RowValueText(value)
            if (!description.isNullOrBlank()) RowDescriptionText(description)
        }
        if (!largeFont && !value.isNullOrBlank()) RowValueText(value)
        Icon(
            imageVector = SenadaIcons.ProfileChevron,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = NavChevronColor,
        )
    }
}

@Composable
internal fun SettingsRadioRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    description: String? = null,
    enabled: Boolean = true,
) {
    val activeLabel = appString(Res.string.state_active)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) {
                if (selected) stateDescription = activeLabel
            }
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsRowText(title = title, description = description, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(
                imageVector = SenadaIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color.White,
            )
        } else {
            Spacer(Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun SettingsInfoRow(
    title: String,
    value: String? = null,
    description: String? = null,
) {
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RowTitleText(title)
            if (largeFont && !value.isNullOrBlank()) RowValueText(value)
            if (!description.isNullOrBlank()) RowDescriptionText(description)
        }
        if (!largeFont && !value.isNullOrBlank()) RowValueText(value)
    }
}

@Composable
internal fun SettingsPillButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentAlpha = if (enabled) 1f else DISABLED_ALPHA
    Box(
        modifier = modifier
            .minTouchTarget()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (primary) {
            Box(
                modifier = Modifier
                    .heightIn(min = PillButtonHeight)
                    .graphicsLayer { alpha = contentAlpha }
                    .clip(PillButtonShape)
                    .background(Color.White)
                    .glassFocusOverlay(focused, PillButtonShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                PillButtonText(text, Color.Black)
            }
        } else {
            SettingsGlassSurface(
                shape = PillButtonShape,
                modifier = Modifier
                    .heightIn(min = PillButtonHeight)
                    .graphicsLayer { alpha = contentAlpha },
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = PillButtonHeight)
                        .glassFocusOverlay(focused, PillButtonShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PillButtonText(text, Color.White)
                }
            }
        }
    }
}

@Composable
private fun SettingsRowText(title: String, description: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RowTitleText(title)
        if (!description.isNullOrBlank()) RowDescriptionText(description)
    }
}

@Composable
private fun RowTitleText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp,
            letterSpacing = 0.em,
        ),
        color = Color.White,
    )
}

@Composable
private fun RowDescriptionText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            letterSpacing = 0.em,
        ),
        color = DescriptionColor,
    )
}

@Composable
private fun RowValueText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 18.sp,
            letterSpacing = 0.em,
        ),
        color = Color.White,
    )
}

@Composable
private fun PillButtonText(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 18.sp,
            letterSpacing = 0.em,
        ),
        color = color,
    )
}
