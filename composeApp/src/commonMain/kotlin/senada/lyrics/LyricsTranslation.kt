package senada.lyrics

import kotlin.math.abs

internal fun lyricTranslation(original: String, fromSource: String?): String? =
    fromSource?.trim()?.takeIf { it.isNotEmpty() && it != original.trim() && original.isNotBlank() }

internal fun LyricLine.translationFor(language: String): String? =
    translationsByLanguage[language] ?: translation

internal fun List<LyricLine>.withTimestampTranslations(
    byTimestamp: Map<Long, String>,
    toleranceMs: Long = 500L,
    fallbackByTimestamp: Map<Long, String> = emptyMap(),
): List<LyricLine> {
    val primary = timestampMatches(byTimestamp, toleranceMs)
    val fallback = timestampMatches(fallbackByTimestamp, toleranceMs)
    val useFallback = fallback.size > primary.size ||
        (fallback.size == primary.size && fallback.sumOf { it.distance } < primary.sumOf { it.distance })
    val matches = if (useFallback) fallback else primary
    if (matches.isEmpty()) return this

    val translations = if (useFallback) fallbackByTimestamp else byTimestamp
    val result = toMutableList()
    for (match in matches) {
        val line = result[match.lineIndex]
        if (line.translation != null) continue
        val text = lyricTranslation(line.text, translations[match.timestamp]) ?: continue
        result[match.lineIndex] = line.copy(translation = text)
    }
    return result
}

private data class TranslationMatch(val lineIndex: Int, val timestamp: Long, val distance: Long)

private fun List<LyricLine>.timestampMatches(
    byTimestamp: Map<Long, String>,
    toleranceMs: Long,
): List<TranslationMatch> {
    if (byTimestamp.isEmpty()) return emptyList()
    val timestamps = byTimestamp.keys.sorted()
    val nearby = buildList {
        this@timestampMatches.forEachIndexed { index, line ->
            if (line.text.isBlank()) return@forEachIndexed
            val first = timestamps.binarySearch(line.startMs - toleranceMs)
            var candidate = if (first >= 0) first else -first - 1
            while (candidate < timestamps.size) {
                val timestamp = timestamps[candidate++]
                val distance = abs(timestamp - line.startMs)
                if (distance > toleranceMs) break
                add(TranslationMatch(index, timestamp, distance))
            }
        }
    }
    val usedLines = mutableSetOf<Int>()
    val usedTimestamps = mutableSetOf<Long>()
    return buildList {
        for (match in nearby.sortedBy { it.distance }) {
            if (match.lineIndex in usedLines || !usedTimestamps.add(match.timestamp)) continue
            usedLines.add(match.lineIndex)
            add(match)
        }
    }
}

internal fun parseLrcTranslations(lrc: String?, offsetMs: Long? = null): Map<Long, String> = buildMap {
    if (lrc == null) return@buildMap
    for (line in LrcParser.parseTranslation(lrc, offsetMs)) {
        if (line.text.isNotBlank() && line.startMs !in this) put(line.startMs, line.text)
    }
}
