package senada.playback

import io.ktor.http.URLParserException
import io.ktor.http.Url

/**
 * Kunci cache untuk stream YouTube Music. Alamatnya ditandatangani ulang dan kedaluwarsa, tetapi lagu dan
 * format (`itag`) yang sama selalu berisi byte yang sama, jadi keduanya menjadi kunci. Null bila tanpa `itag`.
 */
internal fun streamCacheKey(trackId: String, url: String): String? {
    val itag = try {
        Url(url).parameters["itag"]
    } catch (_: URLParserException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
    return itag?.takeIf { it.isNotBlank() }?.let { "$trackId#$it" }
}
