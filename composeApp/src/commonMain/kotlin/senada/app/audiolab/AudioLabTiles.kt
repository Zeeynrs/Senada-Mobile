package senada.app.audiolab

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.nowplaying.SleepTimerMenu
import senada.app.senadaSwitchColors
import senada.app.settings.SettingsGlassSurface
import senada.app.shell.AudioLabRouteDeps
import senada.app.shell.ProfileRoute
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.app.theme.MonoLabel
import senada.audio.AudioEffects
import senada.audio.supportsSkipSilence
import senada.resources.Res
import senada.resources.audiolab_audio_quality_title
import senada.resources.audiolab_fx_label
import senada.resources.audiolab_pitch_follows
import senada.resources.audiolab_pitch_locked
import senada.resources.audiolab_speed_label
import senada.resources.fx_bass_boost
import senada.resources.fx_loudness
import senada.resources.fx_reverb
import senada.resources.fx_skip_silence
import senada.resources.sleep_timer_title
import senada.resources.state_off
import senada.resources.state_on

private val TileShape = RoundedCornerShape(18.dp)
private val TileGap = 10.dp
private val IconBoxShape = RoundedCornerShape(10.dp)
private val IconBoxBackground = Color.White.copy(alpha = 0.10f)
private val ChevronColor = Color.White.copy(alpha = 0.45f)
private val MutedTextColor = Color.White.copy(alpha = 0.55f)
private val MiniTrackWidth = 32.dp
private val MiniTrackHeight = 20.dp
private val MiniThumbSize = 16.dp
private val MiniThumbPadding = 2.dp
private val MiniThumbTravel = MiniTrackWidth - MiniThumbSize - MiniThumbPadding * 2
private const val TILE_DISABLED_ALPHA = 0.38f
private const val TILE_LARGE_FONT_SCALE = 1.5f
private const val SWITCH_TRANSITION_MS = 150

internal enum class FxTileEffect { BassBoost, Reverb, Loudness, SkipSilence }

internal data class FxTileRow(val effect: FxTileEffect, val checked: Boolean, val enabled: Boolean)

internal fun fxTileRows(
    effects: AudioEffects,
    effectsAvailable: Boolean,
    skipSilenceSupported: Boolean,
): List<FxTileRow> = buildList {
    add(FxTileRow(FxTileEffect.BassBoost, checked = effects.bassBoost.enabled, enabled = effectsAvailable))
    add(FxTileRow(FxTileEffect.Reverb, checked = effects.reverb.enabled, enabled = effectsAvailable))
    add(FxTileRow(FxTileEffect.Loudness, checked = effects.loudnessMatch, enabled = true))
    if (skipSilenceSupported) {
        add(FxTileRow(FxTileEffect.SkipSilence, checked = effects.skipSilence, enabled = effectsAvailable))
    }
}

internal fun toggleFxTileEffect(effects: AudioEffects, effect: FxTileEffect, on: Boolean): AudioEffects = when (effect) {
    FxTileEffect.BassBoost -> effects.copy(bassBoost = effects.bassBoost.copy(enabled = on))
    FxTileEffect.Reverb -> effects.copy(reverb = effects.reverb.copy(enabled = on))
    FxTileEffect.Loudness -> effects.copy(loudnessMatch = on)
    FxTileEffect.SkipSilence -> effects.copy(skipSilence = on)
}

private val AudioLabWifiIcon: ImageVector = ImageVector.Builder(
    name = "AudioLabWifi",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    for (d in listOf("M2 9a15 15 0 0 1 20 0", "M5.5 12.5a10 10 0 0 1 13 0", "M9 16a5 5 0 0 1 6 0")) {
        addPath(
            pathData = addPathNodes(d),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    addPath(
        pathData = addPathNodes("M12 18.5a1 1 0 1 0 0 2a1 1 0 1 0 0-2Z"),
        fill = SolidColor(Color.Black),
    )
}.build()

@Composable
internal fun AudioLabTiles(deps: AudioLabRouteDeps) {
    val largeFont = LocalDensity.current.fontScale >= TILE_LARGE_FONT_SCALE
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TileGap)) {
        if (largeFont) {
            SoundFxTile(deps = deps, modifier = Modifier.fillMaxWidth())
            SpeedTile(deps = deps, modifier = Modifier.fillMaxWidth())
            SleepTimerTile(deps = deps, modifier = Modifier.fillMaxWidth())
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(TileGap),
            ) {
                SoundFxTile(deps = deps, modifier = Modifier.weight(1f).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(TileGap),
                ) {
                    SpeedTile(deps = deps, modifier = Modifier.weight(1f).fillMaxWidth())
                    SleepTimerTile(deps = deps, modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        AudioQualityTile(deps = deps)
    }
}

@Composable
private fun SoundFxTile(deps: AudioLabRouteDeps, modifier: Modifier = Modifier) {
    val rows = remember(deps.effects, deps.effectsAvailable) {
        fxTileRows(deps.effects, deps.effectsAvailable, supportsSkipSilence)
    }
    SettingsGlassSurface(shape = TileShape, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { deps.onOpenSoundFx(false) }
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonoLabel(appString(Res.string.audiolab_fx_label), modifier = Modifier.weight(1f))
                Icon(
                    imageVector = SenadaIcons.ProfileChevron,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = ChevronColor,
                )
            }
            for (row in rows) {
                val controller = if (row.effect == FxTileEffect.Loudness) deps.loudness else deps.fullEffects
                FxTileSwitchRow(
                    label = fxTileEffectLabel(row.effect),
                    checked = row.checked,
                    enabled = row.enabled && controller != null,
                    onToggle = { on -> controller?.update { toggleFxTileEffect(it, row.effect, on) } },
                )
            }
        }
    }
}

@Composable
private fun fxTileEffectLabel(effect: FxTileEffect): String = when (effect) {
    FxTileEffect.BassBoost -> appString(Res.string.fx_bass_boost)
    FxTileEffect.Reverb -> appString(Res.string.fx_reverb)
    FxTileEffect.Loudness -> appString(Res.string.fx_loudness)
    FxTileEffect.SkipSilence -> appString(Res.string.fx_skip_silence)
}

@Composable
private fun FxTileSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val stateLabel = appString(if (checked) Res.string.state_on else Res.string.state_off)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
            .semantics {
                stateDescription = stateLabel
                if (!enabled) disabled()
            }
            .graphicsLayer { alpha = if (enabled) 1f else TILE_DISABLED_ALPHA }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniEffectSwitch(checked = checked)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 15.sp,
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MiniEffectSwitch(checked: Boolean) {
    val look = LocalSenadaLook.current
    val colors = senadaSwitchColors(checked)
    val trackColor by animateColorAsState(colors.track, look.tweenOrSnap(SWITCH_TRANSITION_MS), label = "MiniSwitchTrack")
    val thumbColor by animateColorAsState(colors.thumb, look.tweenOrSnap(SWITCH_TRANSITION_MS), label = "MiniSwitchThumb")
    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = look.tweenOrSnap(SWITCH_TRANSITION_MS),
        label = "MiniSwitchPos",
    )
    Box(
        modifier = Modifier
            .size(MiniTrackWidth, MiniTrackHeight)
            .background(trackColor, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset((MiniThumbPadding + MiniThumbTravel * fraction).roundToPx(), 0) }
                .size(MiniThumbSize)
                .background(thumbColor, CircleShape),
        )
    }
}

@Composable
private fun SpeedTile(deps: AudioLabRouteDeps, modifier: Modifier = Modifier) {
    val language = LocalAppLanguage.current
    val enabled = deps.effectsAvailable && deps.fullEffects != null
    val pitchText = appString(
        if (deps.effects.pitchLock) Res.string.audiolab_pitch_locked else Res.string.audiolab_pitch_follows,
    )
    SettingsGlassSurface(
        shape = TileShape,
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else TILE_DISABLED_ALPHA },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .heightIn(min = 96.dp)
                .clickable(enabled = enabled, role = Role.Button) { deps.onOpenSoundFx(true) }
                .semantics { if (!enabled) disabled() }
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            MonoLabel(appString(Res.string.audiolab_speed_label))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatSpeed(deps.effects.speed, language),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.03).em,
                    ),
                    color = Color.White,
                )
                Text(
                    text = pitchText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = MutedTextColor,
                )
            }
        }
    }
}

@Composable
private fun SleepTimerTile(deps: AudioLabRouteDeps, modifier: Modifier = Modifier) {
    val language = LocalAppLanguage.current
    var menuOpen by remember { mutableStateOf(false) }
    val status = sleepTimerStatus(deps.sleepTimerState, language)
    Box(modifier = modifier) {
        SettingsGlassSurface(shape = TileShape, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .heightIn(min = 96.dp)
                    .clickable(role = Role.Button) { menuOpen = true }
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                MonoLabel(appString(Res.string.sleep_timer_title))
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 22.sp,
                    ),
                    color = Color.White,
                )
            }
        }
        SleepTimerMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            state = deps.sleepTimerState,
            canStopAfterTrack = deps.canStopAfterTrack,
            playback = deps.playback,
        )
    }
}

@Composable
private fun AudioQualityTile(deps: AudioLabRouteDeps) {
    val language = LocalAppLanguage.current
    val status = audioQualityStatus(deps.saveMobileData, language)
    SettingsGlassSurface(shape = TileShape, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button) { deps.onOpenRoute(ProfileRoute.Playback) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(30.dp).background(IconBoxBackground, IconBoxShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AudioLabWifiIcon, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = appString(Res.string.audiolab_audio_quality_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        letterSpacing = 0.em,
                    ),
                    color = Color.White,
                )
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = MutedTextColor,
                )
            }
            Icon(
                imageVector = SenadaIcons.ProfileChevron,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = ChevronColor,
            )
        }
    }
}
