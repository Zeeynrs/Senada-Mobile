@file:OptIn(kotlin.time.ExperimentalTime::class)

package senada.app.tabs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.LocalPlatformContext
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import senada.app.ArtworkAccentCache
import senada.app.LocalAppLanguage
import senada.app.LocalDataSaverActive
import senada.app.UserProfile
import senada.app.appPlural
import senada.app.appString
import senada.app.fetchArtworkAccent
import senada.app.minTouchTarget
import senada.app.shell.ProfileAvatar
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.library.ListenPeriod
import senada.library.ListeningSummary
import senada.resources.Res
import senada.resources.a11y_hours
import senada.resources.a11y_minutes
import senada.resources.artist_count
import senada.resources.profile_card_a11y_empty
import senada.resources.profile_card_a11y_loading
import senada.resources.profile_card_a11y_summary
import senada.resources.profile_card_empty_invite
import senada.resources.profile_card_open_stats_a11y
import senada.resources.profile_card_stats_line
import senada.resources.profile_card_time_a11y
import senada.resources.profile_edit_name_photo_a11y
import senada.resources.profile_greeting_anonymous
import senada.resources.profile_listening_since
import senada.resources.profile_period_all
import senada.resources.profile_period_month
import senada.resources.profile_period_week
import senada.resources.profile_period_year
import senada.resources.profile_play_count
import senada.resources.profile_unit_hour_short
import senada.resources.profile_unit_minute_short
import senada.resources.state_not_selected
import senada.resources.state_selected

private const val PROFILE_ACCENT_ARTWORK_PX = 96
private const val SEGMENT_ANIM_MS = 150
private val CardCornerShape = RoundedCornerShape(24.dp)
private val CardTopColor = Color(0xFF26282D)
private val CardBottomColor = Color(0xFF141518)
private val CardBorderColor = Color.White.copy(alpha = 0.08f)
private val CardGradient = Brush.linearGradient(colors = listOf(CardTopColor, CardBottomColor))
private val SegmentTrackColor = Color.White.copy(alpha = 0.08f)
private val SegmentActiveContent = Color(0xFF0B0C0E)
private val SkeletonBarHeights = floatArrayOf(0.32f, 0.56f, 0.40f, 0.78f, 0.36f, 0.90f, 0.62f, 0.45f, 0.70f, 0.28f)
private val profileAccentCache = ArtworkAccentCache()

@Composable
internal fun rememberProfileArtworkAccent(artworkUrl: String?): Color? {
    val context = LocalPlatformContext.current
    val saveData = LocalDataSaverActive.current
    val url = artworkUrl?.takeIf(String::isNotBlank)
    var loaded by remember(url) { mutableStateOf(url?.let(profileAccentCache::peek)) }
    if (shouldFetchProfileAccent(url, url != null && profileAccentCache.contains(url), saveData)) {
        val targetUrl = requireNotNull(url)
        LaunchedEffect(targetUrl, context) {
            loaded = profileAccentCache.get(targetUrl) {
                fetchArtworkAccent(context, resizeGoogleArtwork(targetUrl, PROFILE_ACCENT_ARTWORK_PX))
            }
        }
    }
    return loaded
}

@Composable
internal fun ProfileIdentityCard(
    profile: UserProfile,
    photo: Any?,
    listeningSince: Long,
    summary: ListeningSummary?,
    period: ListenPeriod,
    onPeriod: (ListenPeriod) -> Unit,
    onEdit: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayName = profile.name.ifEmpty { appString(Res.string.profile_greeting_anonymous) }
    val topArtwork = profileTopTracks(summary).firstOrNull()?.track?.artworkUrl
    val discAccent = rememberProfileArtworkAccent(topArtwork)
    val cardSummary = profileCardSummaryText(displayName, period, summary)
    val openStatsLabel = appString(Res.string.profile_card_open_stats_a11y)

    Surface(
        shape = CardCornerShape,
        color = CardBottomColor,
        border = BorderStroke(1.dp, CardBorderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardCornerShape)
                .background(CardGradient)
                .clickable(role = Role.Button, onClickLabel = openStatsLabel, onClick = onOpenStats)
                .semantics { contentDescription = cardSummary },
        ) {
            ProfileCardBackdropDisc(discAccent, Modifier.align(Alignment.TopEnd))
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                ProfileCardHeader(displayName, profile.name, photo, listeningSince, onEdit)
                Spacer(Modifier.height(10.dp))
                ProfilePeriodSwitch(period, onPeriod)
                Spacer(Modifier.height(6.dp))
                ProfileCardMetrics(summary, period)
            }
        }
    }
}

@Composable
private fun ProfileCardBackdropDisc(accent: Color?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .offset(x = 64.dp, y = (-36).dp)
            .size(204.dp)
            .graphicsLayer { alpha = 0.55f }
            .drawCachedVinylDisc(accent = accent),
    )
}

@Composable
private fun ProfileCardHeader(
    displayName: String,
    rawName: String,
    photo: Any?,
    listeningSince: Long,
    onEdit: () -> Unit,
) {
    val language = LocalAppLanguage.current
    val date = remember(listeningSince) {
        Instant.fromEpochMilliseconds(listeningSince).toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
    val sinceText = appString(Res.string.profile_listening_since, chartDate(date, daily = true, language), date.year)
    val editLabel = appString(Res.string.profile_edit_name_photo_a11y)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = editLabel, onClick = onEdit)
            .minTouchTarget()
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(rawName, size = 52.dp, borderWidth = 2.dp, borderColor = Color.White.copy(alpha = 0.9f), photoModel = photo)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sinceText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfilePeriodSwitch(period: ListenPeriod, onPeriod: (ListenPeriod) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .drawBehind {
                val inset = 6.dp.toPx()
                val trackHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                drawRoundRect(
                    color = SegmentTrackColor,
                    topLeft = Offset(0f, inset),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                )
            }
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (option in ListenPeriod.entries) {
            ProfilePeriodSegment(
                label = profilePeriodLabel(option),
                selected = option == period,
                onClick = { onPeriod(option) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ProfilePeriodSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalSenadaLook.current
    val interactionSource = remember { MutableInteractionSource() }
    val pillColor by animateColorAsState(if (selected) Color.White else Color.Transparent, look.tweenOrSnap(SEGMENT_ANIM_MS))
    val textColor by animateColorAsState(
        if (selected) SegmentActiveContent else Color.White.copy(alpha = 0.65f),
        look.tweenOrSnap(SEGMENT_ANIM_MS),
    )
    val stateText = appString(if (selected) Res.string.state_selected else Res.string.state_not_selected)
    val pillShape = RoundedCornerShape(13.dp)

    Box(
        modifier = modifier
            .minTouchTarget()
            .selectable(selected = selected, interactionSource = interactionSource, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { stateDescription = stateText }
            .padding(vertical = 9.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 30.dp)
                .clip(pillShape)
                .background(pillColor)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfileCardMetrics(summary: ListeningSummary?, period: ListenPeriod) {
    Column(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        when {
            summary == null -> ProfileCardSkeleton()
            profileCardEmpty(summary) -> {
                ProfileBigDuration(hours = 0L, minutes = 0L)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = appString(Res.string.profile_card_empty_invite),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            else -> {
                val (hours, minutes) = hoursAndMinutes(summary.listenedMs)
                val playsText = appPlural(Res.plurals.profile_play_count, summary.plays, summary.plays)
                val artistsText = appPlural(Res.plurals.artist_count, summary.distinctArtists, summary.distinctArtists)
                ProfileBigDuration(hours = hours, minutes = minutes)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = appString(Res.string.profile_card_stats_line, playsText, artistsText),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))
                ListeningChart(summary, period, compact = true)
            }
        }
    }
}

@Composable
private fun ProfileBigDuration(hours: Long, minutes: Long) {
    val hourUnit = appString(Res.string.profile_unit_hour_short)
    val minuteUnit = appString(Res.string.profile_unit_minute_short)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        ProfileDurationPart(hours, hourUnit)
        ProfileDurationPart(minutes, minuteUnit)
    }
}

@Composable
private fun ProfileDurationPart(value: Long, unit: String) {
    val unitStyle = SpanStyle(
        color = Color.White.copy(alpha = 0.60f),
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
    )
    Text(
        text = buildAnnotatedString {
            append(value.toString())
            withStyle(unitStyle) { append("\u2009$unit") }
        },
        style = MaterialTheme.typography.displayMedium.copy(
            fontSize = 40.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1.5).sp,
            fontFeatureSettings = "tnum",
        ),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ProfileCardSkeleton() {
    val blockColor = Color.White.copy(alpha = 0.08f)
    val barColor = Color.White.copy(alpha = 0.06f)
    Box(Modifier.width(164.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(blockColor))
    Spacer(Modifier.height(6.dp))
    Box(Modifier.width(128.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(barColor))
    Spacer(Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth().height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (fraction in SkeletonBarHeights) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp * fraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun profilePeriodLabel(period: ListenPeriod): String = when (period) {
    ListenPeriod.Week -> appString(Res.string.profile_period_week)
    ListenPeriod.Month -> appString(Res.string.profile_period_month)
    ListenPeriod.Year -> appString(Res.string.profile_period_year)
    ListenPeriod.All -> appString(Res.string.profile_period_all)
}

@Composable
private fun profileCardSummaryText(
    displayName: String,
    period: ListenPeriod,
    summary: ListeningSummary?,
): String {
    val periodLabel = profilePeriodLabel(period)
    if (summary == null) {
        return appString(Res.string.profile_card_a11y_loading, displayName, periodLabel)
    }
    val (hours, minutes) = hoursAndMinutes(summary.listenedMs)
    val timeText = appString(
        Res.string.profile_card_time_a11y,
        appPlural(Res.plurals.a11y_hours, hours.toInt(), hours.toInt()),
        appPlural(Res.plurals.a11y_minutes, minutes.toInt(), minutes.toInt()),
    )
    if (profileCardEmpty(summary)) {
        return appString(
            Res.string.profile_card_a11y_empty,
            displayName,
            periodLabel,
            timeText,
            appString(Res.string.profile_card_empty_invite),
        )
    }
    val playsText = appPlural(Res.plurals.profile_play_count, summary.plays, summary.plays)
    val artistsText = appPlural(Res.plurals.artist_count, summary.distinctArtists, summary.distinctArtists)
    return appString(Res.string.profile_card_a11y_summary, displayName, periodLabel, timeText, playsText, artistsText)
}
