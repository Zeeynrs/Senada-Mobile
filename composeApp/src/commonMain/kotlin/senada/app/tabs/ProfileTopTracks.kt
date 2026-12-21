package senada.app.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import senada.app.appPlural
import senada.app.appString
import senada.app.glass.GlassPanel
import senada.app.glass.LocalLiquidState
import senada.app.glass.glassIconShadow
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.library.ListeningTrack
import senada.liquid.liquefiable
import senada.liquid.rememberLiquidState
import senada.model.Track
import senada.resources.Res
import senada.resources.action_see_all
import senada.resources.profile_play_count
import senada.resources.profile_top_track_a11y
import senada.resources.stats_top_tracks

private const val FOLLOWER_ARTWORK_PX = 144
private const val CHAMPION_SHADE_ALPHA = 0.88f
private val ChampionShape = RoundedCornerShape(24.dp)
private val ChampionNumberSize = 84.dp
private val ChampionNumberHeight = 62.dp
private val PosterTextShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), blurRadius = 12f)

/** Lagu teratas: nomor 1 sebagai poster, nomor berikutnya sebagai baris berperingkat. */
@Composable
internal fun ProfileTopTracks(
    tracks: List<ListeningTrack>,
    onPlay: (Track) -> Unit,
    onSeeAll: () -> Unit,
) {
    val ranking = profileRanking(tracks) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileShelfHeader(
            title = appString(Res.string.stats_top_tracks),
            actionLabel = appString(Res.string.action_see_all),
            onAction = onSeeAll,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val posterSize = championPosterSize(maxWidth, hasFollowers = ranking.followers.isNotEmpty())
            if (lanjutkanWide(maxWidth)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChampionPoster(ranking.champion, posterSize, onPlay)
                    FollowerRows(ranking.followers, onPlay, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChampionPoster(ranking.champion, posterSize, onPlay)
                    FollowerRows(ranking.followers, onPlay)
                }
            }
        }
    }
}

@Composable
private fun ChampionPoster(ranked: RankedTrack, size: DpSize, onPlay: (Track) -> Unit) {
    val track = ranked.item.track
    // Halaman Profil adalah sumber kaca dock, jadi poster memakai sumber kacanya sendiri.
    val liquidState = if (LocalSenadaLook.current.glass) rememberLiquidState() else null
    val label = rankedTrackDescription(ranked)
    Box(
        modifier = Modifier
            .size(size)
            .clip(ChampionShape)
            .clickable(role = Role.Button) { onPlay(track) }
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Box(Modifier.matchParentSize().then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)) {
            HomeCover(
                modifier = Modifier.fillMaxSize(),
                icon = SenadaIcons.MusicNote,
                artworkUrl = track.artworkUrl,
                imageSize = SHARED_COVER_ARTWORK_PX,
                iconSize = 56.dp,
            )
            PosterShade(topAlpha = 0f, bottomAlpha = CHAMPION_SHADE_ALPHA)
        }
        CompositionLocalProvider(LocalLiquidState provides liquidState) { ChampionDetails(ranked) }
    }
}

@Composable
private fun BoxScope.ChampionDetails(ranked: RankedTrack) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .posterTextScrim()
            .padding(start = 16.dp, end = 14.dp, bottom = 14.dp)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        // Kaki angka sejajar dengan baris artis, bukan dengan tepi bawah blok teks.
        ChampionNumber(ranked.rank, Modifier.alignBy(LastBaseline))
        Column(Modifier.weight(1f).alignBy(LastBaseline)) {
            Text(
                text = ranked.item.track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    shadow = PosterTextShadow,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ChampionSubtitle(ranked)
        }
        GlassPanel(shape = CircleShape, modifier = Modifier.size(46.dp)) {
            Icon(
                imageVector = SenadaIcons.Play,
                contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(20.dp).glassIconShadow(SenadaIcons.Play),
            )
        }
    }
}

@Composable
private fun ChampionSubtitle(ranked: RankedTrack) {
    val track = ranked.item.track
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp)
    val color = Color.White.copy(alpha = 0.8f)
    Row {
        Text(
            text = lanjutkanSubtitle(track, null),
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(championPlaysText(track, playsText(ranked)), style = style, color = color, maxLines = 1)
    }
}

/** Angka peringkat berukuran dp tetap, agar tidak mendesak judul saat ukuran huruf sistem diperbesar. */
@Composable
private fun ChampionNumber(rank: Int, modifier: Modifier) {
    val (fontSize, lineHeight) = with(LocalDensity.current) { ChampionNumberSize.toSp() to ChampionNumberHeight.toSp() }
    Text(
        text = rank.toString(),
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = fontSize,
            lineHeight = lineHeight,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.04).em,
            shadow = PosterTextShadow,
        ),
        color = Color.White,
        softWrap = false,
        overflow = TextOverflow.Visible,
        modifier = modifier,
    )
}

@Composable
private fun FollowerRows(followers: List<RankedTrack>, onPlay: (Track) -> Unit, modifier: Modifier = Modifier) {
    if (followers.isEmpty()) return
    Column(modifier) {
        for (ranked in followers) FollowerRow(ranked, onClick = { onPlay(ranked.item.track) })
    }
}

@Composable
private fun FollowerRow(ranked: RankedTrack, onClick: () -> Unit) {
    val label = rankedTrackDescription(ranked)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FollowerRank(ranked.rank)
            HomeCover(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)),
                icon = SenadaIcons.MusicNote,
                artworkUrl = ranked.item.track.artworkUrl,
                imageSize = FOLLOWER_ARTWORK_PX,
                iconSize = 18.dp,
            )
            FollowerNames(ranked.item.track, Modifier.weight(1f))
            Text(
                text = playsText(ranked),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FollowerRank(rank: Int) {
    Text(
        text = rank.toString(),
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.widthIn(min = 20.dp),
    )
}

@Composable
private fun FollowerNames(track: Track, modifier: Modifier) {
    val artists = lanjutkanSubtitle(track, null)
    Column(modifier) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (artists.isNotEmpty()) {
            Text(
                text = artists,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun playsText(ranked: RankedTrack): String =
    appPlural(Res.plurals.profile_play_count, ranked.item.plays, ranked.item.plays)

@Composable
private fun rankedTrackDescription(ranked: RankedTrack): String {
    val track = ranked.item.track
    return appString(Res.string.profile_top_track_a11y, ranked.rank, track.title) +
        ", " + topTrackSubtitle(track, playsText(ranked))
}
