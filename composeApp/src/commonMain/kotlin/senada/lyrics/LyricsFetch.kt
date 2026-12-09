package senada.lyrics

import senada.model.Track

/**
 * A saved download wins for the automatic choice. A pinned source is fetched online, falling back to the
 * download when the network fails.
 */
internal suspend fun fetchTrackLyrics(
    track: Track,
    fetch: suspend (Track, String?) -> LyricsDocument,
    offlineLyrics: (suspend (Track) -> LyricsDocument?)?,
    sourceId: String?,
): LyricsDocument {
    if (sourceId == null) return offlineLyrics?.invoke(track) ?: fetch(track, null)
    return try {
        fetch(track, sourceId)
    } catch (error: LyricsException) {
        offlineLyrics?.invoke(track) ?: throw error
    }
}
