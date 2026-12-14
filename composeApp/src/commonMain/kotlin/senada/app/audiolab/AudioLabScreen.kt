package senada.app.audiolab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import senada.app.AppStrings
import senada.app.appString
import senada.app.detail.glassFocusOverlay
import senada.app.glass.GlassSwitch
import senada.app.minTouchTarget
import senada.app.settings.SettingsGlassSurface
import senada.app.settings.settingsItem
import senada.app.settings.truncateTitle
import senada.app.shell.AudioLabRouteDeps
import senada.app.shell.ProfileRoute
import senada.app.theme.MonoLabel
import senada.catalog.youtube.resizeGoogleArtwork
import senada.model.Track
import senada.resources.Res
import senada.resources.audiolab_eq_label
import senada.resources.audiolab_now_playing_a11y
import senada.resources.audiolab_title

private val AudioLabCurveHeight = 150.dp
private val NowPlayingPillShape = RoundedCornerShape(50)
private val NowPlayingPillHeight = 44.dp
private val NowPlayingCoverSize = 26.dp
private const val NOW_PLAYING_MAX_CHARS = 12
private const val LARGE_FONT_SCALE = 1.5f

internal fun LazyListScope.audioLabScreen(deps: AudioLabRouteDeps) {
    val controlsEnabled = deps.effectsAvailable && deps.fullEffects != null
    val eq = deps.effects.equalizer

    audioLabPageHeader(
        key = "audiolab-header",
        title = AppStrings.get(Res.string.audiolab_title),
        previousLabel = deps.previousLabel,
        onBack = deps.onBack,
        topTrailing = deps.currentTrack?.let { track ->
            { AudioLabNowPlayingPill(track = track, onClick = deps.onOpenNowPlaying) }
        },
        titleTrailing = {
            AudioLabEqualizerToggle(
                checked = eq.enabled,
                enabled = controlsEnabled,
                onCheckedChange = { enabled ->
                    deps.fullEffects?.update { it.copy(equalizer = it.equalizer.copy(enabled = enabled)) }
                },
            )
        },
    )
    if (!deps.effectsAvailable) {
        settingsItem(key = "audiolab-unavailable") { AudioLabUnavailableNotice() }
    }
    settingsItem(key = "audiolab-curve") {
        EqualizerCurve(
            gains = eq.gains,
            equalizerOn = eq.enabled,
            enabled = controlsEnabled,
            height = AudioLabCurveHeight,
            onBandChange = { index, gain -> deps.fullEffects?.update { updateBandGain(it, index, gain) } },
            modifier = Modifier.bleedHorizontal(),
        )
    }
    settingsItem(key = "audiolab-presets") {
        EqualizerPresetChips(
            effects = deps.effects,
            enabled = controlsEnabled,
            onSelect = { preset -> deps.fullEffects?.update { selectPreset(it, preset) } },
            scrollable = true,
            onDeleteCustom = null,
            onMore = { deps.onOpenRoute(ProfileRoute.Equalizer) },
        )
    }
    settingsItem(key = "audiolab-tiles") {
        AudioLabTiles(deps = deps)
    }
}

@Composable
private fun AudioLabEqualizerToggle(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val eqLabel = appString(Res.string.audiolab_eq_label)
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    if (largeFont) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MonoLabel(eqLabel)
            GlassSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = eqLabel },
            )
        }
    } else {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            MonoLabel(eqLabel)
            GlassSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = eqLabel },
            )
        }
    }
}

@Composable
private fun AudioLabNowPlayingPill(track: Track, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val description = appString(Res.string.audiolab_now_playing_a11y, track.title)
    val label = remember(track.title) { truncateTitle(track.title, NOW_PLAYING_MAX_CHARS) }
    val fallbackBrush = remember { Brush.linearGradient(listOf(Color(0xFF525660), Color(0xFF272A30))) }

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
                contentDescription = description
            },
        contentAlignment = Alignment.CenterEnd,
    ) {
        SettingsGlassSurface(
            shape = NowPlayingPillShape,
            modifier = Modifier.heightIn(min = NowPlayingPillHeight),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = NowPlayingPillHeight)
                    .glassFocusOverlay(focused, NowPlayingPillShape)
                    .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(NowPlayingCoverSize).clip(CircleShape).background(fallbackBrush)) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(track.artworkUrl) { resizeGoogleArtwork(track.artworkUrl, 120) },
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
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
