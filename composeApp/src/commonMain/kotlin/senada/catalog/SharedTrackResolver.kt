package senada.catalog

import senada.catalog.youtube.CandidateSearcher
import senada.model.Track

/** Membuka lagu YouTube lewat ID, atau mencocokkan metadata lagu dari layanan lain. */
internal class SharedTrackResolver(
    private val youTubeTrack: suspend (String) -> Track?,
    private val externalTrack: suspend (TrackLink.External) -> ExternalTrack?,
    private val searcher: CandidateSearcher,
) {
    suspend fun resolve(link: TrackLink): Track? = when (link) {
        is TrackLink.YouTube -> youTubeTrack(link.videoId)
        is TrackLink.External -> externalTrack(link)?.let { matchExternalTrack(it, searcher) }
    }
}
