package senada.playback

import io.ktor.http.URLParserException
import io.ktor.http.Url

/** Parameter googlevideo yang menentukan isi byte satu encoding; tanda tangan dan masa berlaku tidak termasuk. */
private val ENCODING_PARAMETERS = listOf("itag", "clen", "lmt", "xtags")

/**
 * Kunci cache untuk stream YouTube Music. Alamatnya ditandatangani ulang dan kedaluwarsa, tetapi encoding yang
 * sama (format, ukuran, waktu encode, varian dub/DRC) selalu berisi byte yang sama. Null bila tanpa `itag`.
 */
internal fun streamCacheKey(trackId: String, url: String): String? {
    val parameters = try {
        Url(url).parameters
    } catch (_: URLParserException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (parameters["itag"].isNullOrBlank()) return null
    val encoding = ENCODING_PARAMETERS.mapNotNull { name -> parameters[name]?.takeIf { it.isNotBlank() } }
    return (listOf(trackId) + encoding).joinToString("#")
}
