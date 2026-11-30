package senada.offline

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import okio.FileSystem

class OfflineFetchTest {
    private val files = FileSystem.SYSTEM
    private val target = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-fetch-${Random.nextLong()}.m4a"
    private val audio = ByteArray(10) { (it + 1).toByte() }
    private val ranges = mutableListOf<String?>()

    @AfterTest
    fun cleanUp() = files.delete(target, mustExist = false)

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData) =
        HttpClient(MockEngine { request ->
            ranges += request.headers[HttpHeaders.Range]
            handler(request)
        }) { install(HttpTimeout) }

    private suspend fun HttpClient.closing(block: suspend (HttpClient) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }

    /** Server yang menghormati Range seperti googlevideo. */
    private fun MockRequestHandleScope.partial(request: HttpRequestData, body: ByteArray = audio, startShift: Long = 0) =
        run {
            val (start, end) = request.headers[HttpHeaders.Range]!!.removePrefix("bytes=").split('-').map(String::toLong)
            val last = minOf(end, body.size - 1L)
            respond(
                body.copyOfRange(start.toInt(), last.toInt() + 1), HttpStatusCode.PartialContent,
                headersOf(
                    HttpHeaders.ContentType to listOf("audio/mp4"),
                    HttpHeaders.ContentRange to listOf("bytes ${start + startShift}-$last/${body.size}"),
                ),
            )
        }

    @Test
    fun audioIsFetchedInRangesAndJoinedInOrder() = runTest {
        val progress = mutableListOf<Int?>()
        client { partial(it) }.closing { http ->
            fetchOfflineFile(http, "https://example.invalid/audio", target, chunkBytes = 4) { progress += it }
        }

        assertContentEquals(audio, files.read(target) { readByteArray() })
        assertEquals(listOf<String?>("bytes=0-3", "bytes=4-7", "bytes=8-11"), ranges)
        assertEquals(100, progress.last())
        assertEquals(progress.distinct(), progress)
    }

    @Test
    fun serversThatIgnoreRangeStillDeliverTheWholeFile() = runTest {
        client {
            respond(
                audio, HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType to listOf("audio/mp4"), HttpHeaders.ContentLength to listOf("10")),
            )
        }.closing { http -> fetchOfflineFile(http, "https://example.invalid/audio", target, chunkBytes = 4) }

        assertContentEquals(audio, files.read(target) { readByteArray() })
        assertEquals(listOf<String?>("bytes=0-3"), ranges)
    }

    @Test
    fun aRangeFromTheWrongOffsetFailsTheDownload() = runTest {
        client { partial(it, startShift = if (ranges.size > 1) 1 else 0) }.closing { http ->
            assertFailsWith<IllegalStateException> {
                fetchOfflineFile(http, "https://example.invalid/audio", target, chunkBytes = 4)
            }
        }
    }

    @Test
    fun aShortRangeOrAnErrorStatusFailsTheDownload() = runTest {
        client { request ->
            if (ranges.size == 1) {
                partial(request)
            } else {
                respond(
                    audio.copyOfRange(4, 6), HttpStatusCode.PartialContent,
                    headersOf(
                        HttpHeaders.ContentType to listOf("audio/mp4"),
                        HttpHeaders.ContentRange to listOf("bytes 4-7/10"),
                    ),
                )
            }
        }.closing { http ->
            assertFailsWith<IllegalStateException> {
                fetchOfflineFile(http, "https://example.invalid/audio", target, chunkBytes = 4)
            }
        }

        ranges.clear()
        client { respond("", HttpStatusCode.Forbidden) }.closing { http ->
            assertFailsWith<IllegalStateException> {
                fetchOfflineFile(http, "https://example.invalid/audio", target, chunkBytes = 4)
            }
        }
    }

    @Test
    fun coversAreFetchedWholeWithoutRange() = runTest {
        client {
            respond(
                audio, HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType to listOf("image/jpeg"), HttpHeaders.ContentLength to listOf("10")),
            )
        }.closing { http -> fetchOfflineFile(http, "https://example.invalid/cover.jpg", target, cover = true) }

        assertContentEquals(audio, files.read(target) { readByteArray() })
        assertEquals(listOf<String?>(null), ranges)
    }

    @Test
    fun contentRangeHeadersAreParsedStrictly() {
        assertEquals(ContentRange(0, 2_097_151, 4_582_449), parseContentRange("bytes 0-2097151/4582449"))
        assertNull(parseContentRange("bytes 0-10/*"))
        assertNull(parseContentRange("bytes 5-4/10"))
        assertNull(parseContentRange("bytes 0-10/10"))
        assertNull(parseContentRange(null))
    }
}
