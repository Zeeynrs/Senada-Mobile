package senada.catalog

/** Metadata lagu dari sumber lain sebelum dicocokkan ke YouTube Music. */
internal data class ExternalTrack(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String = "",
    val durationMs: Long? = null,
)

/** Isi playlist dari sumber lain. [complete] menandai apakah semua halaman bisa dibaca. */
internal data class ExternalPlaylist(
    val id: String,
    val name: String,
    val tracks: List<ExternalTrack>,
    val complete: Boolean = true,
)
