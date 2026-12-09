package senada.app

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import senada.catalog.ArtistIdIndex
import senada.catalog.ArtistResolver
import senada.catalog.CatalogBrowser
import senada.catalog.HomeCatalog
import senada.catalog.SharedTrackResolver
import senada.catalog.StreamResolver
import senada.catalog.TrackLink
import senada.catalog.external.AppleMusicPlaylistReader
import senada.catalog.external.DeezerPlaylistReader
import senada.catalog.spotify.SpotifyPlaylistReader
import senada.catalog.youtube.CandidateSearcher
import senada.catalog.youtube.DiscoverSource
import senada.catalog.youtube.InnertubeCandidateSearcher
import senada.catalog.youtube.InnertubeClient
import senada.catalog.youtube.YouTubeMusicCatalog
import senada.catalog.youtube.YouTubeMusicDiscoverSource
import senada.catalog.youtube.YouTubeMusicHome
import senada.catalog.youtube.YouTubeMusicPlaylists
import senada.catalog.youtube.YouTubeMusicResolver
import senada.catalog.youtube.YouTubePlaylistSource
import senada.library.LibraryRepository
import senada.library.PlaylistImporter
import senada.lyrics.LyricsRepository
import senada.lyrics.searchLyricMatches
import senada.lyrics.sources.NetEaseSource
import senada.lyrics.sources.defaultLyricsSources

/** Sumber katalog dan audio bersama untuk seluruh proses, termasuk pemutaran di latar belakang. */
internal object SenadaSources {
    /** Dipakai bersama juga untuk gambar sampul. */
    val http by lazy {
        // Engine dipilih dari dependency platform: OkHttp di Android, NSURLSession di iOS.
        HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
            }
        }
    }
    private val innertube by lazy { InnertubeClient(http) }
    val artistIds = ArtistIdIndex()
    private val catalog by lazy { YouTubeMusicCatalog(innertube, artistIds) }

    val youTubeMusic: CatalogBrowser get() = catalog
    val artistResolver by lazy { ArtistResolver(youTubeMusic, artistIds) }
    val discover: DiscoverSource by lazy { YouTubeMusicDiscoverSource(innertube) }
    val homeCatalog: HomeCatalog by lazy { YouTubeMusicHome(innertube) }
    val youTubePlaylists: YouTubePlaylistSource by lazy { YouTubeMusicPlaylists(innertube) }
    val spotifyPlaylists by lazy { SpotifyPlaylistReader(http) }
    private val appleMusicPlaylists by lazy { AppleMusicPlaylistReader(http) }
    private val deezerPlaylists by lazy { DeezerPlaylistReader(http) }
    val candidateSearcher: CandidateSearcher by lazy { InnertubeCandidateSearcher(innertube) }
    val sharedTrackResolver by lazy {
        SharedTrackResolver(catalog::track, { link ->
            when (link) {
                is TrackLink.Spotify -> spotifyPlaylists.fetchTrack(link.id)
                is TrackLink.AppleMusic -> appleMusicPlaylists.fetchTrack(link)
                is TrackLink.Deezer -> deezerPlaylists.fetchTrack(link.id)
            }
        }, candidateSearcher)
    }
    val streams: StreamResolver by lazy { YouTubeMusicResolver(innertube) }
    val lyrics by lazy { LyricsRepository(http, wordSources = defaultLyricsSources(http)) }
    private val lyricSearchIndex by lazy { NetEaseSource(http) }

    suspend fun findByLyrics(fragment: String) = searchLyricMatches(
        fragment,
        searchIndex = lyricSearchIndex::searchByLyrics,
        searchCatalog = { youTubeMusic.search(it).items },
        loadLyrics = lyrics::getForLyricSearch,
    )

    fun playlistImporter(library: LibraryRepository) = PlaylistImporter(
        library = library,
        youTubePlaylists = youTubePlaylists,
        spotifyPlaylists = spotifyPlaylists,
        appleMusicPlaylists = appleMusicPlaylists,
        deezerPlaylists = deezerPlaylists,
        candidateSearcher = candidateSearcher,
    )
}
