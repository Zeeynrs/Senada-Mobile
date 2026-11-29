// Portions adapted from Mochy Music (https://github.com/realidkroo/Mochy-Music, commit 3071023), GPL-3.0.
package senada.lyrics.sources

import io.ktor.client.HttpClient
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import senada.lyrics.LrcParser
import senada.lyrics.parseLrcTranslations
import senada.lyrics.withTimestampTranslations
import senada.model.Track

internal class SimpMusicSource(private val http: HttpClient) : LyricsSource {
    override val id = "simpmusic"

    override suspend fun search(track: Track): List<LyricsCandidate> = coroutineScope {
        val videoId = track.youtubeVideoId()?.takeIf(VIDEO_ID::matches) ?: return@coroutineScope emptyList()
        val durationMs = track.durationMs?.takeIf { it > 0L }
        val translation = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(TRANSLATION_BUDGET_MS) { fetchTranslation(videoId) }.orEmpty()
        }
        val candidates = http.getLyricsJson(id, "$API/$videoId") { response ->
            if (response.lyricsString("type") != "success" && !response.lyricsFlag("success")) {
                return@getLyricsJson emptyList()
            }
            response.lyricsArray("data")
                .filter { it.lyricsString("videoId").isNullOrBlank() || it.lyricsString("videoId") == videoId }
                .mapNotNull(::parseCandidate)
                .filter { durationMs == null || it.durationMs == null || abs(it.durationMs - durationMs) <= 10_000L }
                .sortedWith(
                    compareBy<LyricsCandidate> {
                        if (durationMs != null && it.durationMs != null) abs(it.durationMs - durationMs)
                        else if (durationMs == null) 0L else Long.MAX_VALUE
                    }.thenByDescending { it.wordSynced },
                )
        }.orEmpty()
        if (candidates.isEmpty()) {
            translation.cancel()
            return@coroutineScope candidates
        }
        val byTimestamp = translation.await()
        if (byTimestamp.isEmpty()) candidates
        else candidates.map { it.copy(lines = it.lines.withTimestampTranslations(byTimestamp)) }
    }

    private suspend fun fetchTranslation(videoId: String): Map<Long, String>? =
        try {
            http.getLyricsJson(id, "$API/translated/$videoId") { response ->
                response.lyricsArray("data").firstNotNullOfOrNull { item ->
                    val entryVideoId = item.lyricsString("videoId")
                    if (!entryVideoId.isNullOrBlank() && entryVideoId != videoId) return@firstNotNullOfOrNull null
                    parseLrcTranslations(item.lyricsString("translatedLyric")).takeIf { it.isNotEmpty() }
                }
            }
        } catch (_: LyricsSourceException) {
            null
        }

    private fun parseCandidate(entry: JsonObject): LyricsCandidate? {
        val lines = sequenceOf("richSyncLyrics", "syncedLyrics")
            .mapNotNull(entry::lyricsString)
            .map(LrcParser::parse)
            .firstOrNull { parsed -> parsed.any { it.text.isNotBlank() || it.background != null } }
            ?: return null
        return LyricsCandidate(
            sourceId = id,
            lines = lines,
            wordSynced = lines.hasWordTiming(),
            title = entry.lyricsString("songTitle"),
            artist = entry.lyricsString("artistName"),
            durationMs = entry.lyricsDouble("durationSeconds")?.lyricsDurationMs(),
        )
    }

    private companion object {
        const val API = "https://api-lyrics.simpmusic.org/v1"
        const val TRANSLATION_BUDGET_MS = 300L
        val VIDEO_ID = Regex("[A-Za-z0-9_-]+")
    }
}
