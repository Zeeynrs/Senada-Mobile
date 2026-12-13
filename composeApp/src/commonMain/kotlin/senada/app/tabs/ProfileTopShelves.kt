package senada.app.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.shell.ProfileAvatar
import senada.catalog.ArtistResolveResult
import senada.catalog.youtube.resizeGoogleArtwork
import senada.library.ListeningArtist
import senada.library.ListeningTrack
import senada.model.Track
import senada.resources.Res
import senada.resources.a11y_open_artist_named
import senada.resources.action_see_all
import senada.resources.profile_top_track_a11y
import senada.resources.stats_top_artists
import senada.resources.stats_top_tracks

private const val ARTIST_PHOTO_PX = 144

internal data class ProfileArtistItem(
    val artist: ListeningArtist,
    val found: ArtistResolveResult.Found?,
)

@Composable
internal fun ProfileTopTracks(
    tracks: List<ListeningTrack>,
    onPlay: (Track) -> Unit,
    onSeeAll: () -> Unit,
) {
    if (tracks.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileShelfHeader(
            title = appString(Res.string.stats_top_tracks),
            actionLabel = appString(Res.string.action_see_all),
            onAction = onSeeAll,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tracks.forEachIndexed { index, item ->
                ProfileTrackRecord(
                    rank = index + 1,
                    track = item.track,
                    onClick = { onPlay(item.track) },
                )
            }
        }
    }
}

@Composable
internal fun ProfileTopArtists(
    artists: List<ProfileArtistItem>,
    onOpen: (ProfileArtistItem) -> Unit,
) {
    if (artists.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileShelfHeader(title = appString(Res.string.stats_top_artists))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (item in artists) {
                ProfileArtistCircle(item = item, onClick = { onOpen(item) })
            }
        }
    }
}

@Composable
private fun ProfileShelfHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .minTouchTarget()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ProfileTrackRecord(
    rank: Int,
    track: Track,
    onClick: () -> Unit,
) {
    val accent = rememberProfileArtworkAccent(track.artworkUrl)
    val a11yLabel = appString(Res.string.profile_top_track_a11y, rank, track.title)
    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = a11yLabel },
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .graphicsLayer {}
                .drawCachedVinylDisc(accent = accent),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "$rank · ${track.title}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        )
    }
}

@Composable
private fun ProfileArtistCircle(
    item: ProfileArtistItem,
    onClick: () -> Unit,
) {
    val artworkUrl = item.found?.artworkUrl
    val photoModel = remember(artworkUrl) {
        artworkUrl?.takeIf(String::isNotBlank)?.let { resizeGoogleArtwork(it, ARTIST_PHOTO_PX) }
    }
    val a11yLabel = appString(Res.string.a11y_open_artist_named, item.artist.name)
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = a11yLabel },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileAvatar(
            name = item.artist.name,
            size = 56.dp,
            borderWidth = 0.dp,
            photoModel = photoModel,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.artist.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        )
    }
}
