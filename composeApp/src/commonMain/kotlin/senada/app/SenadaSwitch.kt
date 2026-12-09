package senada.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import senada.app.glass.GlassStyle
import senada.app.glass.GlassSwitch
import senada.app.theme.SenadaPalette

internal data class SenadaSwitchColors(val track: Color, val thumb: Color)

internal fun senadaSwitchColors(checked: Boolean): SenadaSwitchColors =
    if (checked) SenadaSwitchColors(Color.White, SenadaPalette.DarkBackground)
    else SenadaSwitchColors(GlassStyle.switchTrackOff, Color.White)

@Composable
internal fun SenadaSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    GlassSwitch(checked, onCheckedChange, modifier, enabled)
}
