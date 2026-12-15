package senada.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.UiText
import senada.catalog.CatalogException
import senada.catalog.ExternalPlaylist
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink
import senada.catalog.PlaylistLinkParseResult
import senada.catalog.external.AppleMusicPlaylistReader
import senada.catalog.external.DeezerPlaylistReader
import senada.catalog.external.PUBLIC_PLAYLIST_LIMIT
import senada.catalog.external.SongListOrder
import senada.catalog.external.parseSongList
import senada.catalog.matchExternalTrack
import senada.catalog.parsePlaylistLink
import senada.catalog.spotify.SpotifyPlaylistSource
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.YouTubeMusicPlaylist
import senada.catalog.youtube.YouTubeMusicPlaylists
import senada.catalog.youtube.YouTubePlaylistSource
import senada.model.Track
import senada.resources.Res
import senada.resources.error_playlist_no_matches
import senada.resources.playlist_import_partial_spotify
import senada.resources.playlist_import_partial_yt
import senada.resources.playlist_import_reading_apple
import senada.resources.playlist_import_reading_deezer
import senada.resources.playlist_import_reading_spotify
import senada.resources.playlist_import_reading_text
import senada.resources.playlist_import_reading_yt
import senada.resources.playlist_import_skip_search_failed
import senada.resources.playlist_import_skip_unmatched
import senada.resources.playlist_import_skip_yt_unavailable
import senada.resources.playlist_public_partial
import senada.resources.playlist_sync_empty
import senada.resources.playlist_sync_missing
import senada.resources.playlist_sync_partial
import senada.resources.playlist_text_default_name
import senada.resources.playlist_text_partial

/** Tahapan proses impor playlist untuk ditampilkan di dialog progres. */
internal sealed interface PlaylistImportProgress {
    data class Reading(val uiText: UiText) : PlaylistImportProgress {
        constructor(statusText: String) : this(UiText.Raw(statusText))

        fun statusText(language: AppLanguage = AppStrings.currentLanguage): String = uiText.resolve(language)

        val statusText: String get() = statusText()
    }
    /** [retrying] menandai putaran kedua untuk lagu yang belum cocok; [total] lalu berisi jumlah lagu itu. */
    data class Matching(
        val playlistName: String,
        val completed: Int,
        val total: Int,
        val retrying: Boolean = false,
    ) : PlaylistImportProgress
    data object Saving : PlaylistImportProgress
}

/** Lagu dari sumber asal yang tidak dimasukkan ke playlist karena tidak cocok atau tidak tersedia. */
internal data class SkippedImportTrack(
    val title: String,
    val artists: List<String>,
    val uiReason: UiText,
) {
    constructor(title: String, artists: List<String>, reason: String) : this(title, artists, UiText.Raw(reason))

    fun reason(language: AppLanguage = AppStrings.currentLanguage): String = uiReason.resolve(language)

    val reason: String get() = reason()

    val displayLabel: String
        get() = listOfNotNull(
            title.takeIf { it.isNotBlank() },
            artists.filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotEmpty() },
        ).joinToString(" — ")
}

/** Ringkasan akhir setelah playlist berhasil dibuat atau diperbarui di library lokal. */
internal data class PlaylistImportSummary(
    val playlistId: String,
    val playlistName: String,
    val addedCount: Int,
    val skippedTracks: List<SkippedImportTrack>,
    val partialNoteText: UiText? = null,
    val updated: Boolean = false,
) {
    constructor(
        playlistId: String,
        playlistName: String,
        addedCount: Int,
        skippedTracks: List<SkippedImportTrack>,
        partialNote: String? = null,
        updated: Boolean = false,
    ) : this(playlistId, playlistName, addedCount, skippedTracks, partialNote?.let { UiText.Raw(it) }, updated)

    fun partialNote(language: AppLanguage = AppStrings.currentLanguage): String? = partialNoteText?.resolve(language)

    val partialNote: String? get() = partialNote()
}

/** Semua lagu dari sumber asal gagal dicocokkan ke YouTube Music. */
internal class NoMatchedTracksException(
    val playlistName: String,
    val skippedTracks: List<SkippedImportTrack>,
) : PlaylistImportException(
    UiText.Resource(Res.string.error_playlist_no_matches, playlistName),
)

/** Ringkasan playlist lokal yang baru disimpan. */
internal data class SavedLocalPlaylist(
    val id: String,
    val name: String,
    val trackCount: Int,
)

/** Menyimpan playlist ke library lokal dengan akhiran `(2)`, `(3)`, dst. bila nama sudah dipakai. */
internal suspend fun savePlaylistWithUniqueName(
    library: LibraryRepository,
    rawName: String,
    tracks: List<Track>,
    source: String? = null,
    sourceUris: Collection<String> = emptyList(),
): SavedLocalPlaylist {
    val existingLowerNames = library.playlists.first()
        .map { it.name.trim().lowercase() }
        .toSet()
    val uniqueName = uniquePlaylistName(rawName, existingLowerNames)
    val playlistId = if (!source.isNullOrBlank()) {
        library.createImportedPlaylist(uniqueName, tracks, source, sourceUris)
    } else {
        library.createPlaylist(uniqueName, tracks)
    }
    return SavedLocalPlaylist(id = playlistId, name = uniqueName, trackCount = tracks.size)
}

/**
 * Mengimpor playlist publik atau daftar lagu menjadi playlist lokal Senada.
 * Lagu dari sumber lain dicocokkan ke YouTube Music dengan konkurensi terbatas.
 */
internal class PlaylistImporter(
    private val library: LibraryRepository,
    private val youTubePlaylists: YouTubePlaylistSource,
    private val spotifyPlaylists: SpotifyPlaylistSource,
    private val appleMusicPlaylists: AppleMusicPlaylistReader,
    private val deezerPlaylists: DeezerPlaylistReader,
    private val candidateSearcher: CandidateSearcher,
    private val matchConcurrency: Int = DEFAULT_MATCH_CONCURRENCY,
) {
    init {
        require(matchConcurrency >= 1) { "matchConcurrency harus minimal 1" }
    }

    suspend fun import(
        link: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit = {},
    ): PlaylistImportSummary {
        val resolved = resolveLink(link)
        val key = resolved.sourceKey()
        if (key != null) {
            val existing = library.importedPlaylists().firstOrNull { sourceKeyOf(it.source) == key }
            if (existing != null) {
                return updatePlaylist(existing.id, resolved, onProgress)
            }
        }
        return importNew(resolved, onProgress)
    }

    suspend fun sync(
        playlistId: String,
        onProgress: (PlaylistImportProgress) -> Unit = {},
    ): PlaylistImportSummary {
        val storedSource = library.importedPlaylists().firstOrNull { it.id == playlistId }?.source
            ?: throw missingPlaylist()
        val parsed = (parsePlaylistLink(storedSource) as? PlaylistLinkParseResult.Valid)?.link
            ?: throw missingPlaylist()
        val resolved = resolveLink(parsed)
        return updatePlaylist(playlistId, resolved, onProgress)
    }

    suspend fun importSongs(
        text: String,
        order: SongListOrder,
        onProgress: (PlaylistImportProgress) -> Unit = {},
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_reading_text)))
        val tracks = withContext(Dispatchers.Default) { parseSongList(text, order) }
        val playlist = ExternalPlaylist(
            id = "text",
            name = AppStrings.get(Res.string.playlist_text_default_name),
            tracks = tracks.take(PUBLIC_PLAYLIST_LIMIT),
            complete = tracks.size <= PUBLIC_PLAYLIST_LIMIT,
        )
        val partialNote = if (playlist.complete) null else
            UiText.Resource(Res.string.playlist_text_partial, playlist.tracks.size)
        return matchAndSave(playlist, partialNote, sourceLink = null, onProgress = onProgress)
    }

    private suspend fun resolveLink(link: PlaylistLink): PlaylistLink =
        if (link is PlaylistLink.DeezerShort) deezerPlaylists.resolve(link) else link

    private suspend fun importNew(
        link: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): PlaylistImportSummary = when (link) {
        is PlaylistLink.YouTubeMusic -> importYouTubePlaylist(link, onProgress) { youTubePlaylists.fetchPlaylist(link.playlistId) }
        is PlaylistLink.YouTubeAlbum -> importYouTubePlaylist(link, onProgress) { youTubePlaylists.fetchAlbum(link.browseId) }
        is PlaylistLink.Spotify -> importSpotifyPlaylist(link, onProgress) { spotifyPlaylists.fetchPlaylist(link.playlistId) }
        is PlaylistLink.SpotifyAlbum -> importSpotifyPlaylist(link, onProgress) { spotifyPlaylists.fetchAlbum(link.albumId) }
        is PlaylistLink.AppleMusic -> importPublicPlaylist(
            "Apple Music", Res.string.playlist_import_reading_apple, link, onProgress,
        ) { appleMusicPlaylists.fetchPlaylist(link) }
        is PlaylistLink.DeezerLink -> importPublicPlaylist(
            "Deezer", Res.string.playlist_import_reading_deezer, link, onProgress,
        ) { deezerPlaylists.fetchPlaylist(link) }
    }

    private suspend fun updatePlaylist(
        playlistId: String,
        link: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): PlaylistImportSummary {
        val memory = library.sourceMemory(playlistId) ?: throw missingPlaylist()
        return when (link) {
            is PlaylistLink.YouTubeMusic -> updateYouTubePlaylist(playlistId, memory, onProgress) {
                youTubePlaylists.fetchPlaylist(link.playlistId)
            }
            is PlaylistLink.YouTubeAlbum -> updateYouTubePlaylist(playlistId, memory, onProgress) {
                youTubePlaylists.fetchAlbum(link.browseId)
            }
            is PlaylistLink.Spotify -> updateExternalPlaylist(
                playlistId, memory, link, Res.string.playlist_import_reading_spotify, onProgress,
            ) { spotifyPlaylists.fetchPlaylist(link.playlistId) }
            is PlaylistLink.SpotifyAlbum -> updateExternalPlaylist(
                playlistId, memory, link, Res.string.playlist_import_reading_spotify, onProgress,
            ) { spotifyPlaylists.fetchAlbum(link.albumId) }
            is PlaylistLink.AppleMusic -> updateExternalPlaylist(
                playlistId, memory, link, Res.string.playlist_import_reading_apple, onProgress,
            ) { appleMusicPlaylists.fetchPlaylist(link) }
            is PlaylistLink.DeezerLink -> updateExternalPlaylist(
                playlistId, memory, link, Res.string.playlist_import_reading_deezer, onProgress,
            ) { deezerPlaylists.fetchPlaylist(link) }
        }
    }

    private suspend fun updateYouTubePlaylist(
        playlistId: String,
        memory: SourceMemory,
        onProgress: (PlaylistImportProgress) -> Unit,
        fetch: suspend () -> YouTubeMusicPlaylist,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_reading_yt)))
        val playlist = fetch()
        if (playlist.tracks.isEmpty()) throw emptySource()
        val uniqueTracks = playlist.tracks.distinctBy { it.id }
        val unseen = mutableListOf<Track>()
        val alreadySeen = mutableListOf<String>()
        for (track in uniqueTracks) {
            if (track.id in memory.seenUris || track.id in memory.trackIds) {
                alreadySeen += track.id
            } else {
                unseen += track
            }
        }
        onProgress(PlaylistImportProgress.Saving)
        val added = library.addSourceTracks(
            playlistId = playlistId,
            tracks = unseen,
            seenUris = alreadySeen + unseen.map { it.id },
        ) ?: throw missingPlaylist()
        return PlaylistImportSummary(
            playlistId = playlistId,
            playlistName = memory.playlistName,
            addedCount = added.size,
            skippedTracks = emptyList(),
            partialNoteText = if (playlist.truncated) UiText.Resource(Res.string.playlist_sync_partial) else null,
            updated = true,
        )
    }

    private suspend fun updateExternalPlaylist(
        playlistId: String,
        memory: SourceMemory,
        link: PlaylistLink,
        reading: StringResource,
        onProgress: (PlaylistImportProgress) -> Unit,
        fetch: suspend () -> ExternalPlaylist,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(reading)))
        val playlist = fetch()
        if (playlist.tracks.isEmpty()) throw emptySource()
        val byUri = LinkedHashMap<String, ExternalTrack>()
        for (track in playlist.tracks) {
            val uri = track.sourceUri(link)
            if (uri !in byUri) byUri[uri] = track
        }
        val unseen = mutableListOf<ExternalTrack>()
        val alreadySeen = mutableListOf<String>()
        for ((uri, track) in byUri) {
            if (uri in memory.seenUris || uri in memory.trackIds) {
                alreadySeen += uri
            } else {
                unseen += track
            }
        }
        val matchedTracks = mutableListOf<Track>()
        val matchedUris = mutableListOf<String>()
        val skipped = mutableListOf<SkippedImportTrack>()
        if (unseen.isNotEmpty()) {
            val attempts = matchTracks(memory.playlistName, unseen, onProgress)
            for (attempt in attempts) {
                when (attempt) {
                    is MatchAttempt.Matched -> {
                        matchedTracks += attempt.track
                        matchedUris += attempt.source.sourceUri(link)
                    }
                    is MatchAttempt.Unmatched -> skipped += SkippedImportTrack(
                        title = attempt.source.title,
                        artists = attempt.source.artists,
                        uiReason = UiText.Resource(Res.string.playlist_import_skip_unmatched),
                    )
                    is MatchAttempt.Failed -> skipped += SkippedImportTrack(
                        title = attempt.source.title,
                        artists = attempt.source.artists,
                        uiReason = UiText.Resource(Res.string.playlist_import_skip_search_failed),
                    )
                }
            }
        }
        onProgress(PlaylistImportProgress.Saving)
        val added = library.addSourceTracks(
            playlistId = playlistId,
            tracks = matchedTracks,
            seenUris = alreadySeen + matchedUris,
        ) ?: throw missingPlaylist()
        return PlaylistImportSummary(
            playlistId = playlistId,
            playlistName = memory.playlistName,
            addedCount = added.size,
            skippedTracks = skipped,
            partialNoteText = if (!playlist.complete) UiText.Resource(Res.string.playlist_sync_partial) else null,
            updated = true,
        )
    }

    private suspend fun importYouTubePlaylist(
        sourceLink: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit,
        fetch: suspend () -> YouTubeMusicPlaylist,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_reading_yt)))
        val playlist = fetch()
        val skipped = playlist.skippedTitles.map { title ->
            SkippedImportTrack(
                title = title,
                artists = emptyList(),
                uiReason = UiText.Resource(Res.string.playlist_import_skip_yt_unavailable),
            )
        }
        val partialNote = if (playlist.truncated) {
            UiText.Resource(Res.string.playlist_import_partial_yt, YouTubeMusicPlaylists.DEFAULT_PLAYLIST_LIMIT)
        } else {
            null
        }
        return saveImportedPlaylist(
            rawName = playlist.name,
            tracks = playlist.tracks,
            skipped = skipped,
            partialNoteText = partialNote,
            source = sourceLink.sourceLink(),
            sourceUris = playlist.tracks.map { it.id },
            onProgress = onProgress,
        )
    }

    private suspend fun importSpotifyPlaylist(
        sourceLink: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit,
        fetch: suspend () -> ExternalPlaylist,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_reading_spotify)))
        val playlist = fetch()
        val partialNote = if (playlist.complete) null else
            UiText.Resource(Res.string.playlist_import_partial_spotify, playlist.tracks.size)
        return matchAndSave(playlist, partialNote, sourceLink, onProgress)
    }

    private suspend fun importPublicPlaylist(
        serviceName: String,
        reading: StringResource,
        sourceLink: PlaylistLink,
        onProgress: (PlaylistImportProgress) -> Unit,
        fetch: suspend () -> ExternalPlaylist,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Reading(UiText.Resource(reading)))
        val playlist = fetch()
        val partialNote = if (playlist.complete) null else
            UiText.Resource(Res.string.playlist_public_partial, playlist.tracks.size, serviceName)
        return matchAndSave(playlist, partialNote, sourceLink, onProgress)
    }

    private suspend fun matchAndSave(
        playlist: ExternalPlaylist,
        partialNoteText: UiText?,
        sourceLink: PlaylistLink?,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): PlaylistImportSummary {
        val attempts = matchTracks(playlist.name, playlist.tracks, onProgress)

        val matchedTracks = mutableListOf<Track>()
        val matchedUris = mutableListOf<String>()
        val skipped = mutableListOf<SkippedImportTrack>()
        var firstError: CatalogException? = null

        for (attempt in attempts) {
            when (attempt) {
                is MatchAttempt.Matched -> {
                    matchedTracks += attempt.track
                    if (sourceLink != null) matchedUris += attempt.source.sourceUri(sourceLink)
                }
                is MatchAttempt.Unmatched -> skipped += SkippedImportTrack(
                    title = attempt.source.title,
                    artists = attempt.source.artists,
                    uiReason = UiText.Resource(Res.string.playlist_import_skip_unmatched),
                )
                is MatchAttempt.Failed -> {
                    if (firstError == null) firstError = attempt.error
                    skipped += SkippedImportTrack(
                        title = attempt.source.title,
                        artists = attempt.source.artists,
                        uiReason = UiText.Resource(Res.string.playlist_import_skip_search_failed),
                    )
                }
            }
        }

        if (matchedTracks.isEmpty()) {
            if (firstError != null) {
                throw PlaylistImportException(firstError.uiText, firstError)
            }
            throw NoMatchedTracksException(playlist.name, skipped)
        }

        return saveImportedPlaylist(
            rawName = playlist.name,
            tracks = matchedTracks,
            skipped = skipped,
            partialNoteText = partialNoteText,
            source = sourceLink?.sourceLink(),
            sourceUris = matchedUris,
            onProgress = onProgress,
        )
    }

    private suspend fun matchTracks(
        playlistName: String,
        tracks: List<ExternalTrack>,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): List<MatchAttempt> {
        val total = tracks.size
        onProgress(PlaylistImportProgress.Matching(playlistName, 0, total))

        val semaphore = Semaphore(matchConcurrency)
        val progressLock = Mutex()
        var completed = 0

        val firstPass = coroutineScope {
            tracks.map { sourceTrack ->
                async {
                    semaphore.withPermit {
                        val attempt = matchOne(sourceTrack)
                        progressLock.withLock {
                            completed++
                            onProgress(PlaylistImportProgress.Matching(playlistName, completed, total))
                        }
                        attempt
                    }
                }
            }.awaitAll()
        }
        return retryMisses(playlistName, firstPass, onProgress)
    }

    private suspend fun saveImportedPlaylist(
        rawName: String,
        tracks: List<Track>,
        skipped: List<SkippedImportTrack>,
        partialNoteText: UiText?,
        source: String?,
        sourceUris: Collection<String>,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): PlaylistImportSummary {
        onProgress(PlaylistImportProgress.Saving)
        val saved = savePlaylistWithUniqueName(library, rawName, tracks, source = source, sourceUris = sourceUris)
        return PlaylistImportSummary(
            playlistId = saved.id,
            playlistName = saved.name,
            addedCount = saved.trackCount,
            skippedTracks = skipped,
            partialNoteText = partialNoteText,
        )
    }

    private suspend fun matchOne(sourceTrack: ExternalTrack): MatchAttempt = try {
        val matched = matchExternalTrack(sourceTrack, candidateSearcher)
        if (matched != null) MatchAttempt.Matched(sourceTrack, matched) else MatchAttempt.Unmatched(sourceTrack)
    } catch (e: CancellationException) {
        throw e
    } catch (e: CatalogException) {
        MatchAttempt.Failed(sourceTrack, e)
    }

    private fun missingPlaylist() = PlaylistImportException(UiText.Resource(Res.string.playlist_sync_missing))

    private fun emptySource() = PlaylistImportException(UiText.Resource(Res.string.playlist_sync_empty))

    /**
     * Saat banyak pencarian berjalan bersamaan, YouTube Music kadang gagal menjawab atau menjawab kosong
     * untuk satu gelombang sekaligus. Lagu yang gagal dicari atau belum cocok dicoba sekali lagi,
     * satu per satu, setelah jeda singkat.
     */
    private suspend fun retryMisses(
        playlistName: String,
        attempts: List<MatchAttempt>,
        onProgress: (PlaylistImportProgress) -> Unit,
    ): List<MatchAttempt> {
        val retryTotal = attempts.count { it !is MatchAttempt.Matched }
        if (retryTotal == 0) return attempts
        onProgress(PlaylistImportProgress.Matching(playlistName, 0, retryTotal, retrying = true))
        val rateLimited = attempts.any { it is MatchAttempt.Failed && it.error.kind == CatalogException.Kind.RateLimited }
        delay(if (rateLimited) RATE_LIMITED_RETRY_DELAY_MS else RETRY_DELAY_MS)
        var retried = 0
        return attempts.map { attempt ->
            val source = when (attempt) {
                is MatchAttempt.Matched -> return@map attempt
                is MatchAttempt.Unmatched -> attempt.source
                is MatchAttempt.Failed -> attempt.source
            }
            matchOne(source).also {
                retried++
                onProgress(PlaylistImportProgress.Matching(playlistName, retried, retryTotal, retrying = true))
            }
        }
    }

    private sealed interface MatchAttempt {
        data class Matched(val source: ExternalTrack, val track: Track) : MatchAttempt
        data class Unmatched(val source: ExternalTrack) : MatchAttempt
        data class Failed(val source: ExternalTrack, val error: CatalogException) : MatchAttempt
    }

    companion object {
        const val DEFAULT_MATCH_CONCURRENCY = 4
        private const val RETRY_DELAY_MS = 1_500L
        private const val RATE_LIMITED_RETRY_DELAY_MS = 5_000L
    }
}

/** Menghasilkan nama unik dengan akhiran `(2)`, `(3)`, dst. bila nama playlist sudah dipakai. */
internal fun uniquePlaylistName(rawName: String, existingLowerNames: Set<String>): String {
    val base = rawName.trim().ifEmpty { "Playlist impor" }
    if (base.lowercase() !in existingLowerNames) return base
    var suffix = 2
    while ("$base ($suffix)".lowercase() in existingLowerNames) {
        suffix++
    }
    return "$base ($suffix)"
}
