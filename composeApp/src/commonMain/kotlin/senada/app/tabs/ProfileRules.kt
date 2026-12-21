package senada.app.tabs

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import senada.catalog.ArtistResolveResult
import senada.catalog.canOpenArtist
import senada.library.ListeningArtist
import senada.library.ListeningSummary
import senada.library.ListeningTrack
import senada.model.Track

internal const val PROFILE_TOP_TRACKS = 5
internal const val PROFILE_TOP_ARTISTS = 8
private const val CHAMPION_POSTER_HEIGHT_RATIO = 2f / 3f

internal data class RankedTrack(val rank: Int, val item: ListeningTrack)

/** Lagu nomor 1 untuk poster, dan sisanya untuk baris di bawahnya. */
internal data class ProfileRanking(val champion: RankedTrack, val followers: List<RankedTrack>)

internal fun profileTopTracks(summary: ListeningSummary?): List<ListeningTrack> =
    summary?.topTracks?.take(PROFILE_TOP_TRACKS).orEmpty()

internal fun profileRanking(tracks: List<ListeningTrack>): ProfileRanking? {
    val ranked = tracks.mapIndexed { index, item -> RankedTrack(rank = index + 1, item = item) }
    val champion = ranked.firstOrNull() ?: return null
    return ProfileRanking(champion, ranked.drop(1))
}

/**
 * Lebar poster sama dengan poster Beranda (dibatasi 420 dp di layar lebar), tingginya dua pertiga.
 * Bila ada baris di sampingnya, poster paling lebar separuh konten agar judul baris tetap terbaca.
 */
internal fun championPosterSize(contentWidth: Dp, hasFollowers: Boolean): DpSize {
    val side = posterArtworkSide(contentWidth)
    val width = if (hasFollowers && lanjutkanWide(contentWidth)) minOf(side, contentWidth / 2) else side
    return DpSize(width, width * CHAMPION_POSTER_HEIGHT_RATIO)
}

internal fun topTrackSubtitle(track: Track, playsText: String): String = lanjutkanSubtitle(track, playsText)

/** Jumlah putaran di poster, terpisah dari nama artis agar elipsis hanya memotong nama artis. */
internal fun championPlaysText(track: Track, playsText: String): String =
    if (lanjutkanSubtitle(track, null).isEmpty()) playsText else " \u00B7 $playsText"

internal fun profileTopArtists(summary: ListeningSummary?): List<ListeningArtist> =
    summary?.topArtists?.take(PROFILE_TOP_ARTISTS).orEmpty()

internal fun profileCardEmpty(summary: ListeningSummary?): Boolean =
    summary != null && summary.listenedMs == 0L && summary.plays == 0

internal fun hoursAndMinutes(listenedMs: Long): Pair<Long, Long> {
    val totalMinutes = listenedMs.coerceAtLeast(0L) / 60_000L
    return (totalMinutes / 60L) to (totalMinutes % 60L)
}

internal fun artistsToResolve(
    artists: List<ListeningArtist>,
    known: (ListeningArtist) -> ArtistResolveResult.Found?,
    saveData: Boolean,
    visible: Boolean,
): List<ListeningArtist> {
    if (saveData || !visible) return emptyList()
    return artists.take(PROFILE_TOP_ARTISTS).filter { artist ->
        canOpenArtist(artist.track) && known(artist)?.artworkUrl.isNullOrBlank()
    }
}
