package senada.lyrics

internal fun lyricTranslation(original: String, fromSource: String?): String? =
    fromSource?.trim()?.takeIf { it.isNotEmpty() && it != original.trim() && original.isNotBlank() }

internal fun List<LyricLine>.withTimestampTranslations(
    byTimestamp: Map<Long, String>,
    timestampPrecisionMs: Long = 1L,
): List<LyricLine> {
    if (byTimestamp.isEmpty()) return this
    return map { line ->
        val timestamp = line.startMs
        val translation = lyricTranslation(
            line.text,
            byTimestamp[timestamp] ?: byTimestamp[timestamp - timestamp % timestampPrecisionMs],
        )
        if (line.translation != null || translation == null) line else line.copy(translation = translation)
    }
}

internal fun parseLrcTranslations(lrc: String?): Map<Long, String> =
    lrc?.let(LrcParser::parseTranslation).orEmpty()
        .filter { it.text.isNotBlank() }
        .associate { it.startMs to it.text }
