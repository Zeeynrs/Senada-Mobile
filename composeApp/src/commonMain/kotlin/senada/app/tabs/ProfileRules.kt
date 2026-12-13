package senada.app.tabs

import senada.catalog.ArtistResolveResult
import senada.catalog.canOpenArtist
import senada.library.ListeningArtist
import senada.library.ListeningSummary
import senada.library.ListeningTrack

internal const val PROFILE_TOP_TRACKS = 5
internal const val PROFILE_TOP_ARTISTS = 8

internal fun profileTopTracks(summary: ListeningSummary?): List<ListeningTrack> =
    summary?.topTracks?.take(PROFILE_TOP_TRACKS).orEmpty()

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

internal fun shouldFetchProfileAccent(
    artworkUrl: String?,
    alreadyCached: Boolean,
    saveData: Boolean,
): Boolean = !saveData && !artworkUrl.isNullOrBlank() && !alreadyCached
