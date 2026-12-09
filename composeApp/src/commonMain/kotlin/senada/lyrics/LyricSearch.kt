package senada.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import senada.catalog.ExternalTrack
import senada.catalog.foldText
import senada.model.Track

internal data class LyricSearchHit(val song: ExternalTrack, val excerpt: String, val playableTrack: Track? = null)

/** The catalog can find songs by lyric phrases too. Validate its results before showing them. */
internal suspend fun searchLyricMatches(
    fragment: String,
    searchIndex: suspend (String) -> List<LyricSearchHit>,
    searchCatalog: suspend (String) -> List<Track>,
    loadLyrics: suspend (Track) -> LyricsDocument,
): List<LyricSearchHit> {
    val indexed = lyricSearchAttempt {
        withTimeoutOrNull(6_500) { searchIndex(fragment) } ?: error("Lyrics index timed out")
    }
    indexed.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

    val candidates = withTimeoutOrNull(3_500) { searchCatalog(fragment).take(4) }
        ?: error("Catalog search timed out")
    val checks = coroutineScope {
        candidates.map { track ->
            async {
                lyricSearchAttempt {
                    val document = withTimeoutOrNull(5_000) { loadLyrics(track) }
                        ?: error("Candidate lyrics timed out")
                    val text = when (document) {
                        is LyricsDocument.Synced -> document.lines.joinToString("\n") { it.text }
                        is LyricsDocument.Plain -> document.lines.joinToString("\n")
                        else -> return@lyricSearchAttempt null
                    }
                    val excerpt = lyricSearchExcerpt(fragment, text) ?: return@lyricSearchAttempt null
                    val song = ExternalTrack(track.id, track.title, track.artists, durationMs = track.durationMs)
                    LyricSearchHit(song, excerpt, playableTrack = track)
                }
            }
        }.awaitAll()
    }
    val hits = checks.mapNotNull { it.getOrNull() }.distinctBy { lyricSearchSongKey(it.song) }
    if (hits.isNotEmpty()) return hits
    checks.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
    return indexed.getOrThrow()
}

private inline fun <T> lyricSearchAttempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    Result.failure(error)
}

internal fun lyricSearchQuery(input: String): String? {
    val fragment = input.trim().trim('"', '\u201c', '\u201d').take(240).trim()
    val normalized = normalizeLyricFragment(fragment)
    return fragment.takeIf {
        (normalized.length >= 5 && ' ' in normalized) || normalized.count(::isUnspacedLyricCharacter) >= 3
    }
}

/** Find a phrase in its original wording, including matches across consecutive lyric lines. */
internal fun lyricSearchExcerpt(query: String, text: String): String? {
    val fragment = normalizeLyricFragment(query)
    if (fragment.isEmpty()) return null
    val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val normalized = lines.map(::normalizeLyricFragment)
    val unspaced = fragment.any(::isUnspacedLyricCharacter) && ' ' !in fragment
    val phrase = " $fragment "

    for (lineCount in 1..minOf(3, lines.size)) {
        for (start in 0..lines.size - lineCount) {
            val end = start + lineCount
            val window = normalized.subList(start, end).joinToString(" ")
            val matches = if (unspaced) fragment in window.replace(" ", "") else phrase in " $window "
            if (matches) return lines.subList(start, end).joinToString(" ")
        }
    }
    return null
}

internal fun lyricSearchSongKey(song: ExternalTrack): Pair<String, String> =
    normalizeLyricFragment(song.title) to normalizeLyricFragment(song.artists.firstOrNull().orEmpty())

private fun normalizeLyricFragment(text: String): String = buildString {
    for (char in foldText(text)) {
        when {
            char.isLetterOrDigit() -> append(char)
            char == '\'' || char == '\u2019' -> Unit
            isNotEmpty() && last() != ' ' -> append(' ')
        }
    }
}.trimEnd()

private fun isUnspacedLyricCharacter(char: Char): Boolean =
    char in '\u3040'..'\u30ff' || char in '\u3400'..'\u9fff' || char in '\u0e00'..'\u0e7f'
