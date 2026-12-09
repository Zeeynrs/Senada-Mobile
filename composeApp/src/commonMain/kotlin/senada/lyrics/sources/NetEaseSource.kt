// Portions adapted from Mochy Music (https://github.com/realidkroo/Mochy-Music, commit 3071023), GPL-3.0.
package senada.lyrics.sources

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import senada.catalog.ExternalTrack
import senada.lyrics.LrcParser
import senada.lyrics.LyricLine
import senada.lyrics.LyricSearchHit
import senada.lyrics.LyricWord
import senada.lyrics.lyricSearchExcerpt
import senada.lyrics.lyricSearchQuery
import senada.lyrics.lyricSearchSongKey
import senada.lyrics.parseLrcTranslations
import senada.lyrics.withTimestampTranslations
import senada.model.Track

/**
 * NetEase Cloud Music lyrics source.
 *
 * Searches songs via `music.163.com/api/search/get` and fetches lyrics via
 * `music.163.com/api/song/lyric`, preferring word-timed YRC over line-timed LRC.
 */
internal class NetEaseSource(private val http: HttpClient) : LyricsSource {
    override val id: String = "netease"

    suspend fun searchByLyrics(input: String): List<LyricSearchHit> {
        val fragment = lyricSearchQuery(input) ?: return emptyList()
        return searchEntries(fragment, LYRICS_SEARCH_TYPE).mapNotNull { element ->
            val obj = element.asJsonObjectOrNull() ?: return@mapNotNull null
            val song = obj.toSong() ?: return@mapNotNull null
            if (song.name.isBlank() || song.artists.isEmpty()) return@mapNotNull null
            val lyrics = obj.obj("lyrics")?.str("txt") ?: obj.arr("lyrics")?.mapNotNull {
                (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
            }?.joinToString("\n") ?: return@mapNotNull null
            val excerpt = lyricSearchExcerpt(fragment, lyrics) ?: return@mapNotNull null
            LyricSearchHit(
                song = ExternalTrack("netease:${song.id}", song.name, song.artists, durationMs = song.durationMs),
                excerpt = excerpt,
            )
        }.distinctBy { lyricSearchSongKey(it.song) }
    }

    override suspend fun search(track: Track): List<LyricsCandidate> {
        if (track.title.isBlank()) return emptyList()
        val songs = searchSongs(track)
        if (songs.isEmpty()) return emptyList()

        val ranked = rankCnSearchHits(
            track,
            songs.map { song ->
                CnSearchHit(
                    titles = listOf(song.name) + song.aliases,
                    artists = song.artists,
                    durationMs = song.durationMs,
                    ref = song,
                )
            },
        )
        if (ranked.isEmpty()) return emptyList()

        val candidates = mutableListOf<LyricsCandidate>()
        for (hit in ranked.take(CN_MAX_LYRIC_FETCH_ATTEMPTS)) {
            val song = hit.ref
            val lines = fetchSongLyrics(song.id) ?: continue
            val candidate = LyricsCandidate(
                sourceId = id,
                lines = lines,
                wordSynced = hasWordSync(lines),
                title = song.name.ifBlank { null },
                artist = song.artists.joinToString(", ").ifBlank { null },
                durationMs = song.durationMs,
            )
            candidates += candidate
            if (candidate.wordSynced) break
        }
        return candidates.sortedByDescending { it.wordSynced }
    }

    private suspend fun searchSongs(track: Track): List<NetEaseSong> {
        val query = buildString {
            append(track.title.trim())
            val artist = track.artists.firstOrNull()?.trim().orEmpty()
            if (artist.isNotEmpty()) {
                append(' ')
                append(artist)
            }
        }
        return searchEntries(query, SONG_SEARCH_TYPE).mapNotNull { it.asJsonObjectOrNull()?.toSong() }
    }

    private suspend fun searchEntries(query: String, type: Int): JsonArray {
        val body = withCnSourceRequest(id) {
            val response = http.get(SEARCH_URL) {
                applyCnSourceDefaults(http)
                parameter("s", query)
                parameter("type", type)
                parameter("limit", SEARCH_LIMIT)
            }
            if (response.status == HttpStatusCode.NotFound) return@withCnSourceRequest null
            if (!response.status.isSuccess()) {
                throw LyricsSourceException(id, "NetEase search failed with HTTP ${response.status.value}")
            }
            response.bodyAsText()
        } ?: return JsonArray(emptyList())

        val root = parseCnJsonObject(id, body)
        val code = root.intVal("code")
        if (code != null && code != 200 && code != 404) {
            throw LyricsSourceException(id, "NetEase search returned error code $code")
        }
        return root.obj("result")?.arr("songs") ?: JsonArray(emptyList())
    }

    private fun JsonObject.toSong(): NetEaseSong? {
        val songId = longVal("id") ?: return null
        val artists = arr("artists").orEmpty().mapNotNull { artist ->
            artist.asJsonObjectOrNull()?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        }
        val aliases = arr("alias").orEmpty().mapNotNull { alias ->
            (alias as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.trim()?.takeIf { it.isNotEmpty() }
        }
        return NetEaseSong(songId, str("name").orEmpty().trim(), artists, aliases, longVal("duration")?.takeIf { it > 0L })
    }

    private suspend fun fetchSongLyrics(songId: Long): List<LyricLine>? {
        val body = withCnSourceRequest(id) {
            val response = http.get(LYRIC_URL) {
                applyCnSourceDefaults(http)
                parameter("id", songId)
                parameter("lv", 1)
                parameter("yv", 1)
                parameter("tv", 1)
                parameter("ytv", 1)
            }
            if (response.status == HttpStatusCode.NotFound) return@withCnSourceRequest null
            if (!response.status.isSuccess()) {
                throw LyricsSourceException(id, "NetEase lyric fetch failed with HTTP ${response.status.value}")
            }
            response.bodyAsText()
        } ?: return null

        val root = parseCnJsonObject(id, body)
        val code = root.intVal("code")
        if (code != null && code != 200 && code != 404) {
            throw LyricsSourceException(id, "NetEase lyric fetch returned error code $code")
        }

        val lrc = root.obj("lrc")?.str("lyric")
        val tlyric = root.obj("tlyric")?.str("lyric")
        val lrcLines = lrc?.let(LrcParser::parse)
            .orEmpty().withoutCnCredits().withCnDuetAgents()
            .withNetEaseTranslations(lrc, tlyric)
        val yrc = root.obj("yrc")?.str("lyric")
        val yrcLines = yrc?.let(::parseYrc).orEmpty().withoutCnCredits()
        if (yrcLines.hasSungLyrics()) {
            val translated = yrcLines.withNetEaseTranslations(yrc, root.obj("ytlrc")?.str("lyric"))
            return if (lrcLines.isEmpty()) translated.withNetEaseTranslations(yrc, tlyric)
            else alignLrcTranslations(translated, lrcLines)
        }
        return lrcLines.takeIf { it.hasSungLyrics() }
    }

    private fun List<LyricLine>.withNetEaseTranslations(original: String?, translated: String?): List<LyricLine> {
        if (translated.isNullOrBlank() || isEmpty()) return this
        val originalOffset = original?.let(LrcParser::declaredOffsetMs)
        val translatedOffset = LrcParser.declaredOffsetMs(translated)
        val alternate = if ((originalOffset == null) != (translatedOffset == null)) {
            // A missing tag can mean both files share the original file's offset.
            parseLrcTranslations(translated, offsetMs = originalOffset ?: 0L)
        } else {
            emptyMap()
        }
        return withTimestampTranslations(parseLrcTranslations(translated), fallbackByTimestamp = alternate)
    }

    private fun alignLrcTranslations(
        yrc: List<LyricLine>,
        lrc: List<LyricLine>,
    ): List<LyricLine> {
        val translatedLrc = lrc.filter { it.translation != null }
        if (translatedLrc.isEmpty()) return yrc
        // Only carry over a line-timed translation when the original lyrics also agree.
        val byText = translatedLrc.groupBy { it.text }
        val result = yrc.toMutableList()
        for ((text, lines) in yrc.withIndex().groupBy { it.value.text }) {
            val translations = byText[text]?.mapNotNull { line ->
                line.translation?.let { line.startMs to it }
            }?.toMap() ?: continue
            lines.map { it.value }.withTimestampTranslations(translations).forEachIndexed { index, line ->
                result[lines[index].index] = line
            }
        }
        return result
    }

    private data class NetEaseSong(
        val id: Long,
        val name: String,
        val artists: List<String>,
        val aliases: List<String>,
        val durationMs: Long?,
    )

    internal companion object {
        private const val SEARCH_URL = "https://music.163.com/api/search/get"
        private const val LYRIC_URL = "https://music.163.com/api/song/lyric"
        private const val SEARCH_LIMIT = 10
        private const val SONG_SEARCH_TYPE = 1
        private const val LYRICS_SEARCH_TYPE = 1006

        private val YRC_LINE_REGEX = Regex("""^\[(\d+),(\d+)](.*)$""")
        private val YRC_WORD_REGEX = Regex("""\((\d+),(\d+),-?\d+\)(.*?)(?=\(\d+,\d+,-?\d+\)|$)""")

        /**
         * Parses NetEase's YRC word-timed format:
         * `[lineStartMs,lineDurationMs](wordStartMs,wordDurationMs,0)word ...`
         */
        internal fun parseYrc(yrc: String): List<LyricLine> {
            val offsetMs = parseOffsetTagMs(yrc)
            return yrc.lineSequence().mapNotNull { raw ->
                val match = YRC_LINE_REGEX.matchEntire(raw.trim()) ?: return@mapNotNull null
                val rawLineStart = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val lineDuration = match.groupValues[2].toLongOrNull() ?: 0L
                val body = match.groupValues[3]
                val lineStart = applyLyricOffset(rawLineStart, offsetMs)

                val words = YRC_WORD_REGEX.findAll(body).mapNotNull { wordMatch ->
                    val rawWordStart = wordMatch.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                    val wordDuration = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                    val wordText = wordMatch.groupValues[3]
                    LyricWord(
                        startMs = applyLyricOffset(rawWordStart, offsetMs),
                        durationMs = wordDuration.coerceAtLeast(0L),
                        text = wordText,
                    )
                }.toList()

                buildTimedLyricLine(
                    startMs = lineStart,
                    durationMs = lineDuration,
                    rawWords = words,
                    fallbackText = if (words.isEmpty()) body else "",
                )
            }.sortedBy { it.startMs }.toList()
        }
    }
}
