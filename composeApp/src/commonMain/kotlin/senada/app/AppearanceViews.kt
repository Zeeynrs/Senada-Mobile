package senada.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import senada.app.nowplaying.FullViewThemeSheet
import senada.app.settings.SettingsChoiceRow
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsNavRow
import senada.app.settings.SettingsPreview
import senada.app.settings.SettingsSliderRow
import senada.app.settings.SettingsSwitchRow
import senada.app.theme.LocalSenadaLook
import senada.app.theme.listCoverRadiusDp
import senada.catalog.youtube.resizeGoogleArtwork
import senada.model.Track
import senada.resources.Res
import senada.resources.app_name
import senada.resources.appearance_animation_speed_title
import senada.resources.appearance_animation_system_controlled
import senada.resources.appearance_cover_corner_label
import senada.resources.appearance_cover_radius_value
import senada.resources.appearance_full_view_theme_title
import senada.resources.appearance_glass_subtitle
import senada.resources.appearance_glass_title
import senada.resources.appearance_player_backdrop_subtitle
import senada.resources.appearance_player_backdrop_title
import senada.resources.appearance_player_effects_heading
import senada.resources.preview_cover_a11y
import senada.resources.preview_cover_caption
import senada.resources.preview_sample_song
import senada.resources.settings_group_covers
import senada.resources.state_locked_by_system

private const val CoverPreviewTransitionMs = 120
private const val LARGE_FONT_SCALE = 1.5f
private val HeroCoverSize = 92.dp
private val RowCoverSize = 30.dp
private val RowArtistColor = Color.White.copy(alpha = 0.55f)
private val AnimationSpeedOrder = listOf(
    AnimationSpeed.Off,
    AnimationSpeed.Slow,
    AnimationSpeed.Normal,
    AnimationSpeed.Fast,
)

/** Mengubah jarak geser horizontal menjadi sudut sampul kelipatan 2 dp dalam rentang 0–28 dp. */
internal fun dragCoverRadius(
    startRadius: Int,
    deltaPx: Float,
    dragSpanPx: Float,
): Int {
    if (dragSpanPx <= 0f) return clampCoverRadius(startRadius)
    val span = MAX_COVER_RADIUS_DP - MIN_COVER_RADIUS_DP
    val raw = startRadius + (deltaPx / dragSpanPx) * span
    val stepped = (raw / COVER_RADIUS_STEP_DP).roundToInt() * COVER_RADIUS_STEP_DP
    return clampCoverRadius(stepped)
}

/** Menggeser sudut sampul sebanyak [deltaSteps] langkah 2 dp, di-clamp pada 0–28 dp. */
internal fun stepCoverRadiusBy(currentRadius: Int, deltaSteps: Int): Int =
    clampCoverRadius(currentRadius + deltaSteps * COVER_RADIUS_STEP_DP)

internal fun coverPreviewTracks(history: List<Track>): List<Track> =
    history.distinctBy { it.id }.take(3)

/** Pengaturan sudut sampul, pemutar, dan efek visual. */
@Composable
internal fun AppearanceSection(
    preferences: AppearancePreferences,
    history: List<Track> = emptyList(),
) {
    val settings = preferences.settings ?: Appearance()
    val ready = preferences.settings != null
    var showThemeSheet by remember { mutableStateOf(false) }
    val previewTracks = remember(history) { coverPreviewTracks(history) }

    Column(modifier = Modifier.fillMaxWidth()) {
        CoverPreview(coverRadius = settings.coverRadius, tracks = previewTracks)
        AppearanceCoverGroup(
            radiusDp = settings.coverRadius,
            enabled = ready,
            onRadiusChange = preferences::setCoverRadius,
        )
        AppearanceEffectsGroup(
            settings = settings,
            enabled = ready,
            preferences = preferences,
            onOpenThemeSheet = { if (ready) showThemeSheet = true },
        )
    }

    if (showThemeSheet) {
        FullViewThemeSheet(
            selected = settings.fullViewTheme,
            onSelect = preferences::selectFullViewTheme,
            onDismiss = { showThemeSheet = false },
        )
    }
}

@Composable
internal fun CoverPreview(coverRadius: Int, tracks: List<Track>) {
    val look = LocalSenadaLook.current
    val clamped = clampCoverRadius(coverRadius)
    val heroRadius by animateDpAsState(
        targetValue = clamped.dp,
        animationSpec = look.tweenOrSnap(CoverPreviewTransitionMs),
        label = "CoverPreviewHeroRadius",
    )
    val rowRadius by animateDpAsState(
        targetValue = listCoverRadiusDp(clamped).dp,
        animationSpec = look.tweenOrSnap(CoverPreviewTransitionMs),
        label = "CoverPreviewRowRadius",
    )
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    SettingsPreview(
        caption = appString(Res.string.preview_cover_caption, clamped),
        summary = appString(Res.string.preview_cover_a11y, clamped),
    ) {
        if (largeFont) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CoverPreviewHero(tracks.getOrNull(0), heroRadius)
                CoverPreviewList(tracks, rowRadius)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                CoverPreviewHero(tracks.getOrNull(0), heroRadius)
                CoverPreviewList(tracks, rowRadius, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CoverPreviewHero(track: Track?, radius: Dp) {
    val shape = RoundedCornerShape(radius)
    CoverPreviewArtwork(
        artworkUrl = track?.artworkUrl,
        size = HeroCoverSize,
        resizePx = 240,
        shape = shape,
        fallbackColors = listOf(Color(0xFF5A5E68), Color(0xFF23262C)),
        modifier = Modifier.shadow(elevation = 10.dp, shape = shape, ambientColor = Color.Black, spotColor = Color.Black),
    )
}

@Composable
private fun CoverPreviewList(tracks: List<Track>, radius: Dp, modifier: Modifier = Modifier) {
    val sampleTitle = appString(Res.string.preview_sample_song)
    val sampleArtist = appString(Res.string.app_name)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverPreviewTrackRow(
            track = tracks.getOrNull(1),
            fallbackTitle = sampleTitle,
            fallbackArtist = sampleArtist,
            radius = radius,
            fallbackColors = listOf(Color(0xFF4B4F59), Color(0xFF1F2127)),
        )
        CoverPreviewTrackRow(
            track = tracks.getOrNull(2),
            fallbackTitle = sampleTitle,
            fallbackArtist = sampleArtist,
            radius = radius,
            fallbackColors = listOf(Color(0xFF3E424B), Color(0xFF191B20)),
        )
    }
}

@Composable
private fun CoverPreviewTrackRow(
    track: Track?,
    fallbackTitle: String,
    fallbackArtist: String,
    radius: Dp,
    fallbackColors: List<Color>,
) {
    val title = track?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
    val artist = track?.artists?.filter { it.isNotBlank() }?.joinToString()?.takeIf { it.isNotEmpty() } ?: fallbackArtist
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverPreviewArtwork(
            artworkUrl = track?.artworkUrl,
            size = RowCoverSize,
            resizePx = 120,
            shape = RoundedCornerShape(radius),
            fallbackColors = fallbackColors,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = RowArtistColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CoverPreviewArtwork(
    artworkUrl: String?,
    size: Dp,
    resizePx: Int,
    shape: RoundedCornerShape,
    fallbackColors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val gradient = remember(fallbackColors) { Brush.linearGradient(fallbackColors) }
    Box(modifier = modifier.size(size).clip(shape).background(gradient)) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = remember(artworkUrl, resizePx) { resizeGoogleArtwork(artworkUrl, resizePx) },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun AppearanceCoverGroup(
    radiusDp: Int,
    enabled: Boolean,
    onRadiusChange: (Int) -> Unit,
) {
    SettingsGroup(label = appString(Res.string.settings_group_covers)) {
        SettingsSliderRow(
            title = appString(Res.string.appearance_cover_corner_label).replace('\n', ' '),
            valueLabel = appString(Res.string.appearance_cover_radius_value, radiusDp),
            value = radiusDp.toFloat(),
            valueRange = MIN_COVER_RADIUS_DP.toFloat()..MAX_COVER_RADIUS_DP.toFloat(),
            step = COVER_RADIUS_STEP_DP.toFloat(),
            enabled = enabled,
            onChange = { raw ->
                val next = raw.roundToInt()
                if (next != radiusDp) onRadiusChange(next)
            },
        )
    }
}

@Composable
private fun AppearanceEffectsGroup(
    settings: Appearance,
    enabled: Boolean,
    preferences: AppearancePreferences,
    onOpenThemeSheet: () -> Unit,
) {
    val look = LocalSenadaLook.current
    val language = LocalAppLanguage.current
    val effectiveSpeed = if (look.systemReduceMotion) AnimationSpeed.Off else settings.animation
    SettingsGroup(label = appString(Res.string.appearance_player_effects_heading)) {
        SettingsSwitchRow(
            title = appString(Res.string.appearance_player_backdrop_title),
            description = appString(Res.string.appearance_player_backdrop_subtitle),
            checked = settings.playerBackdropFromCover,
            enabled = enabled,
            onChange = preferences::setPlayerBackdropFromCover,
        )
        SettingsSwitchRow(
            title = appString(Res.string.appearance_glass_title),
            description = appString(Res.string.appearance_glass_subtitle),
            checked = !settings.glass,
            enabled = enabled,
            onChange = { preferences.setGlass(!it) },
        )
        SettingsChoiceRow(
            title = appString(Res.string.appearance_animation_speed_title),
            description = if (look.systemReduceMotion) appString(Res.string.appearance_animation_system_controlled) else null,
            options = AnimationSpeedOrder,
            selected = effectiveSpeed,
            label = { it.label(language) },
            onSelect = preferences::selectAnimationSpeed,
            enabled = enabled,
            locked = { look.systemReduceMotion },
            lockedDescription = appString(Res.string.state_locked_by_system),
        )
        SettingsNavRow(
            title = appString(Res.string.appearance_full_view_theme_title),
            value = settings.fullViewTheme.label(language),
            onClick = onOpenThemeSheet,
        )
    }
}
