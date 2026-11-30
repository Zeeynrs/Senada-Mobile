package senada.offline

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.utils.io.readAvailable
import okio.BufferedSink
import okio.FileSystem
import okio.Path

/**
 * Mengunduh [url] ke [target]. Audio diambil per potongan [chunkBytes] dengan header Range: server
 * YouTube membatasi unduhan satu permintaan utuh sampai sekitar kecepatan putar, sedangkan potongan
 * kecil dikirim penuh. Server yang mengabaikan Range tetap didukung lewat respons 200 utuh.
 */
internal suspend fun fetchOfflineFile(
    http: HttpClient,
    url: String,
    target: Path,
    headers: Map<String, String> = emptyMap(),
    cover: Boolean = false,
    chunkBytes: Long = AUDIO_CHUNK_BYTES,
    progress: (Int?) -> Unit = {},
) {
    check(Url(url).protocol == URLProtocol.HTTPS)
    require(chunkBytes > 0)
    val reporter = ProgressReporter(progress)
    FileSystem.SYSTEM.write(target) {
        if (cover) {
            fetchCover(http, url, headers, sink = this)
        } else {
            fetchInChunks(http, url, headers, chunkBytes, sink = this, reporter = reporter)
        }
    }
}

private suspend fun fetchInChunks(
    http: HttpClient,
    url: String,
    headers: Map<String, String>,
    chunkBytes: Long,
    sink: BufferedSink,
    reporter: ProgressReporter,
) {
    var offset = 0L
    var total: Long? = null
    while (total == null || offset < total) {
        val requestedEnd = offset + chunkBytes - 1
        val chunk = http.prepareGet(url) {
            headers.forEach { (key, value) -> header(key, value) }
            header(HttpHeaders.Range, "bytes=$offset-$requestedEnd")
            // Respons 200 utuh dari server tanpa Range bisa lama, jadi batasnya sama dengan unduhan utuh.
            timeout { requestTimeoutMillis = AUDIO_TIMEOUT_MS }
        }.execute { response ->
            when (response.status) {
                HttpStatusCode.PartialContent -> readPartial(response, offset, total, sink, reporter)
                // Server tanpa dukungan Range mengirim seluruh file sekaligus.
                HttpStatusCode.OK -> {
                    check(offset == 0L)
                    val received = readWhole(response, cover = false, sink = sink, reporter = reporter)
                    Chunk(received = received, total = received)
                }
                else -> error("HTTP ${response.status.value} for audio range $offset-$requestedEnd")
            }
        }
        offset += chunk.received
        total = chunk.total
    }
    check(offset > 0L && offset == total)
}

private suspend fun readPartial(
    response: HttpResponse,
    offset: Long,
    knownTotal: Long?,
    sink: BufferedSink,
    reporter: ProgressReporter,
): Chunk {
    val range = parseContentRange(response.headers[HttpHeaders.ContentRange])
        ?: error("Missing or invalid Content-Range")
    check(range.start == offset && (knownTotal == null || range.total == knownTotal))
    if (offset == 0L) checkMime(response, cover = false)
    val expected = range.endInclusive - range.start + 1
    val received = copyBody(response, sink, maxBytes = expected) { read ->
        reporter.report(offset + read, range.total)
    }
    check(received == expected)
    return Chunk(received = received, total = range.total)
}

private suspend fun fetchCover(http: HttpClient, url: String, headers: Map<String, String>, sink: BufferedSink) {
    http.prepareGet(url) {
        headers.forEach { (key, value) -> header(key, value) }
        timeout { requestTimeoutMillis = COVER_TIMEOUT_MS }
    }.execute { response ->
        check(response.status == HttpStatusCode.OK)
        readWhole(response, cover = true, sink = sink, reporter = null)
    }
}

/** Membaca respons 200 utuh dengan batas ukuran dan panjang yang harus cocok dengan Content-Length. */
private suspend fun readWhole(
    response: HttpResponse,
    cover: Boolean,
    sink: BufferedSink,
    reporter: ProgressReporter?,
): Long {
    checkMime(response, cover)
    val limit = if (cover) MAX_COVER_BYTES else Long.MAX_VALUE
    val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()?.takeIf { it > 0L }
    check(length == null || length <= limit)
    val received = copyBody(response, sink, maxBytes = length ?: limit) { read -> reporter?.report(read, length) }
    check(received > 0L && (length == null || received == length))
    return received
}

private fun checkMime(response: HttpResponse, cover: Boolean) {
    val mime = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()?.lowercase()
    check(if (cover) mime?.startsWith("image/") == true else mime == null || mime in AUDIO_MIME_TYPES)
}

/** Menyalin badan respons ke [sink]; gagal bila server mengirim lebih dari [maxBytes]. */
private suspend fun copyBody(
    response: HttpResponse,
    sink: BufferedSink,
    maxBytes: Long,
    onRead: (Long) -> Unit,
): Long {
    val channel = response.bodyAsChannel()
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var received = 0L
    while (true) {
        val count = channel.readAvailable(buffer, 0, buffer.size)
        if (count == -1) break
        received += count
        check(received <= maxBytes)
        sink.write(buffer, 0, count)
        onRead(received)
    }
    return received
}

internal data class ContentRange(val start: Long, val endInclusive: Long, val total: Long)

/** Mengurai `bytes <awal>-<akhir>/<total>`; total yang tidak diketahui (`*`) tidak didukung. */
internal fun parseContentRange(value: String?): ContentRange? {
    val match = CONTENT_RANGE.matchEntire(value?.trim() ?: return null) ?: return null
    val (start, end, total) = match.destructured
    val range = ContentRange(
        start.toLongOrNull() ?: return null,
        end.toLongOrNull() ?: return null,
        total.toLongOrNull() ?: return null,
    )
    return range.takeIf { it.start <= it.endInclusive && it.endInclusive < it.total }
}

private class Chunk(val received: Long, val total: Long)

/** Melaporkan persen hanya saat nilainya berubah. */
private class ProgressReporter(private val progress: (Int?) -> Unit) {
    private var last: Int? = null
    private var reported = false

    fun report(received: Long, total: Long?) {
        val percent = total?.takeIf { it > 0 }?.let { ((received * 100) / it).toInt().coerceIn(0, 100) }
        if (reported && percent == last) return
        reported = true
        last = percent
        progress(percent)
    }
}

/** Potongan 2 MiB: diterima penuh oleh server YouTube, dan lagu biasa selesai dalam 2–3 permintaan. */
internal const val AUDIO_CHUNK_BYTES = 2L * 1024 * 1024
private const val MAX_COVER_BYTES = 8L * 1024 * 1024
private const val COVER_TIMEOUT_MS = 15_000L
private const val AUDIO_TIMEOUT_MS = 900_000L
private const val COPY_BUFFER_BYTES = 64 * 1024
private val AUDIO_MIME_TYPES = setOf("audio/mp4", "application/octet-stream")
private val CONTENT_RANGE = Regex("""bytes (\d+)-(\d+)/(\d+)""")
