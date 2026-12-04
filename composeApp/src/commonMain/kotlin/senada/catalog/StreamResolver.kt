package senada.catalog

import senada.model.Track

data class ResolvedAudio(
    val location: String,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtEpochMs: Long? = null,
    val mimeType: String? = null,
    /** Kenyaringan relatif terhadap acuan -14 LUFS; positif berarti lebih keras. */
    val loudnessDb: Double? = null,
    /** Kunci tetap untuk cache audio: alamat stream berganti, isi formatnya tidak. */
    val cacheKey: String? = null,
    /** Ukuran file audio dalam byte, bila diketahui. */
    val contentLength: Long? = null,
)

interface StreamResolver {
    suspend fun resolve(track: Track, saveData: Boolean = false): ResolvedAudio
}
