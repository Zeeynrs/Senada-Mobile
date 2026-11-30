package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import senada.catalog.SPOTIFY_SHORT_HOSTS
import senada.catalog.SharedMusicLink
import senada.catalog.classifyMusicLink
import senada.catalog.parseMusicWebUrl

/** Mengikuti tautan pendek hanya di dalam layanan asal, lalu menggolongkan tujuan akhirnya. */
internal suspend fun resolveMusicShortLink(http: HttpClient, input: String): SharedMusicLink? {
    var current = (classifyMusicLink(input) as? SharedMusicLink.Short)?.url ?: return null
    val initialHost = parseMusicWebUrl(current)?.host ?: return null
    val spotify = initialHost in SPOTIFY_SHORT_HOSTS
    val hosts = if (spotify) SPOTIFY_HOSTS else DEEZER_HOSTS
    // HEAD membuat Spotify mengembalikan redirect HTTP yang kadang diganti halaman web pada GET.
    val requestMethod = if (spotify) HttpMethod.Head else HttpMethod.Get

    return http.config { followRedirects = false }.use { redirectHttp ->
        val requests = PublicPlaylistRequests(redirectHttp, if (spotify) "Spotify" else "Deezer")
        repeat(MAX_REDIRECTS) {
            val response = requests.fetchRedirect(current, requestMethod)
            if (response.status.value == 429) throw requests.rateLimited()
            if (response.status.value !in REDIRECT_CODES) return@use null
            val location = response.headers[HttpHeaders.Location] ?: return@use null
            val currentHost = parseMusicWebUrl(current)?.host ?: return@use null
            val target = when {
                location.startsWith("//") -> "https:$location"
                location.startsWith("/") -> "https://$currentHost$location"
                else -> location
            }
            val redirect = parseMusicWebUrl(target)?.takeIf {
                it.protocol == URLProtocol.HTTPS && it.host in hosts
            } ?: return@use null
            // Tautan Deezer /s/ bisa menuju halaman perantara dengan URL asli di parameter dest.
            val destination = if (redirect.host == "link.deezer.com" && redirect.encodedPath == "/") {
                val url = redirect.parameters["dest"]?.let(::parseMusicWebUrl)
                url?.takeIf { it.protocol == URLProtocol.HTTPS && it.host in hosts } ?: return@use null
            } else redirect
            when (val link = classifyMusicLink(destination.toString())) {
                is SharedMusicLink.Short -> current = link.url
                else -> return@use link
            }
        }
        null
    }
}

private val SPOTIFY_HOSTS = SPOTIFY_SHORT_HOSTS + "open.spotify.com"
private val DEEZER_HOSTS = setOf("link.deezer.com", "deezer.page.link", "www.deezer.com", "deezer.com")
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
private const val MAX_REDIRECTS = 5
