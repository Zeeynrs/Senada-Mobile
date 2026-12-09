package senada.lyrics

internal const val LINE_ONLY_VOCAL_ESTIMATE_MS = 6_000L

internal fun vocalEndMs(document: LyricsDocument, offsetMs: Int): Long? {
    val synced = document as? LyricsDocument.Synced ?: return null
    val line = synced.lines.lastOrNull { it.text.isNotBlank() } ?: return null
    val background = line.background
    val end = listOfNotNull(
        line.words.lastOrNull()?.endMs,
        line.endMs,
        background?.words?.lastOrNull()?.endMs,
        background?.endMs,
    ).maxOrNull() ?: (line.startMs + LINE_ONLY_VOCAL_ESTIMATE_MS)
    return end - offsetMs
}
