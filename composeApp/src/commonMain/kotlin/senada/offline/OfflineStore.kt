package senada.offline

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.Path
import senada.catalog.ResolvedAudio
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.catalog.youtube.videoIdOf
import senada.epochMillis
import senada.lyrics.LyricLine
import senada.lyrics.LyricWord
import senada.lyrics.LyricsDocument
import senada.model.Track

internal data class OfflineSong(
    val track: Track,
    val audioUri: String,
    val coverUri: String?,
    val durationMs: Long?,
    val loudnessDb: Float?,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
)

private val videoKey = Regex("[A-Za-z0-9_-]{1,64}")

internal fun canDownloadOffline(track: Track): Boolean = offlineKey(track) != null

private fun offlineKey(track: Track): String? =
    videoIdOf(track)?.takeIf { track.source == YOUTUBE_MUSIC_SOURCE && videoKey.matches(it) }

internal class OfflineStore(
    private val root: Path,
    private val files: FileSystem,
    private val fileUri: (Path) -> String,
) {
    fun list(): List<OfflineSong> = files.listOrNull(root).orEmpty()
        .filter { videoKey.matches(it.name) }
        .mapNotNull { read(it)?.song }
        .sortedByDescending { it.downloadedAtMs }

    fun find(track: Track): OfflineSong? = offlineKey(track)?.let { read(root / it)?.song }

    fun lyrics(track: Track): LyricsDocument? = offlineKey(track)?.let { read(root / it)?.lyrics }

    fun remove(track: Track) {
        val dir = root / checkNotNull(offlineKey(track))
        files.delete(dir / MANIFEST)
        files.deleteRecursively(dir, mustExist = false)
    }

    suspend fun save(
        track: Track,
        audio: ResolvedAudio,
        writeAudio: suspend (Path) -> Unit,
        writeCover: suspend (Path) -> Unit = {},
        readLyrics: suspend () -> LyricsDocument? = { null },
    ) {
        val dir = root / checkNotNull(offlineKey(track))
        if (read(dir) != null) return
        files.deleteRecursively(dir, mustExist = false)
        files.createDirectories(dir)
        var committed = false
        try {
            val media = dir / AUDIO
            writeAudio(media)
            check(size(media) > 0L)
            val cover = dir / COVER
            val lyrics = coroutineScope {
                val document = async { readLyrics() }
                writeCover(cover)
                document.await()
            }
            currentCoroutineContext().ensureActive()
            val manifest = encode(track, audio, lyrics)
            val temporary = dir / "$MANIFEST.part"
            files.write(temporary) { writeUtf8(manifest.toString()) }
            files.atomicMove(temporary, dir / MANIFEST)
            committed = true
        } finally {
            if (!committed) runCatching { files.deleteRecursively(dir, mustExist = false) }
        }
    }

    private fun size(path: Path): Long = files.metadataOrNull(path)?.takeIf { it.isRegularFile }?.size ?: 0L

    private fun read(dir: Path): StoredSong? = try {
        val media = dir / AUDIO
        val sizeBytes = size(media)
        val json = if (sizeBytes > 0L && files.exists(dir / MANIFEST)) {
            Json.parseToJsonElement(files.read(dir / MANIFEST) { readUtf8() }) as? JsonObject
        } else null
        json?.let { manifest ->
            val track = Track(
                id = checkNotNull(manifest.string("id")),
                title = checkNotNull(manifest.string("title")),
                artists = manifest.strings("artists"),
                durationMs = manifest.primitive("trackDurationMs")?.longOrNull,
                artworkUrl = manifest.string("artworkUrl"),
                source = YOUTUBE_MUSIC_SOURCE,
            )
            require(offlineKey(track) == dir.name)
            val cover = dir / COVER
            StoredSong(
                OfflineSong(
                    track, fileUri(media), cover.takeIf { size(it) > 0L }?.let(fileUri),
                    manifest.primitive("audioDurationMs")?.longOrNull,
                    manifest.primitive("loudnessDb")?.floatOrNull?.takeIf(Float::isFinite),
                    sizeBytes + size(cover), manifest.primitive("downloadedAtMs")?.longOrNull ?: 0L,
                ),
                (manifest["lyrics"] as? JsonObject)?.decodeLyrics(),
            )
        }
    } catch (_: Exception) {
        null
    }

    private data class StoredSong(val song: OfflineSong, val lyrics: LyricsDocument?)

    private companion object {
        const val MANIFEST = "song.json"
        const val AUDIO = "audio.m4a"
        const val COVER = "cover.jpg"
    }
}

private fun encode(track: Track, audio: ResolvedAudio, lyrics: LyricsDocument?) = buildJsonObject {
    put("id", track.id)
    put("title", track.title)
    put("artists", buildJsonArray { track.artists.forEach { add(JsonPrimitive(it)) } })
    put("trackDurationMs", track.durationMs)
    put("artworkUrl", track.artworkUrl)
    put("audioDurationMs", audio.durationMs)
    put("loudnessDb", audio.loudnessDb?.takeIf(Float::isFinite))
    put("downloadedAtMs", epochMillis())
    lyrics?.let { put("lyrics", it.encodeLyrics()) }
}

private fun LyricsDocument.encodeLyrics() = buildJsonObject {
    when (this@encodeLyrics) {
        is LyricsDocument.Plain -> {
            put("type", "plain")
            put("lines", buildJsonArray { lines.forEach { add(JsonPrimitive(it)) } })
            if (romanizations.isNotEmpty()) {
                put("romanizations", buildJsonObject {
                    romanizations.forEach { (index, text) -> put(index.toString(), text) }
                })
            }
            if (translations.isNotEmpty()) {
                put("translations", buildJsonObject {
                    translations.forEach { (index, text) -> put(index.toString(), text) }
                })
            }
            if (translationsByLanguage.isNotEmpty()) {
                put("translationsByLanguage", buildJsonObject {
                    translationsByLanguage.forEach { (index, variants) ->
                        put(index.toString(), variants.encodeTranslations())
                    }
                })
            }
        }
        is LyricsDocument.Synced -> {
            put("type", "synced")
            put("lines", buildJsonArray {
                lines.forEach { line ->
                    add(buildJsonObject {
                        put("time", line.startMs)
                        put("text", line.text)
                        line.romanization?.let { put("romanization", it) }
                        line.translation?.let { put("translation", it) }
                        if (line.translationsByLanguage.isNotEmpty()) {
                            put("translationsByLanguage", line.translationsByLanguage.encodeTranslations())
                        }
                        line.endMs?.let { put("end", it) }
                        if (line.words.isNotEmpty()) {
                            put("words", buildJsonArray {
                                line.words.forEach { word ->
                                    add(buildJsonObject {
                                        put("t", word.startMs)
                                        put("d", word.durationMs)
                                        put("text", word.text)
                                    })
                                }
                            })
                        }
                    })
                }
            })
        }
        LyricsDocument.Instrumental -> put("type", "instrumental")
        LyricsDocument.Unavailable -> put("type", "unavailable")
    }
}

private fun JsonObject.decodeLyrics(): LyricsDocument? = when (string("type")) {
    "plain" -> {
        val lines = strings("lines")
        LyricsDocument.Plain(
            lines,
            romanizations = indexedStrings("romanizations", lines.indices),
            translations = indexedStrings("translations", lines.indices),
            translationsByLanguage = buildMap {
                val saved = this@decodeLyrics["translationsByLanguage"] as? JsonObject ?: return@buildMap
                for (index in lines.indices) {
                    val variants = saved.languageTranslations(index.toString())
                    if (variants.isNotEmpty()) put(index, variants)
                }
            },
        )
    }
    "synced" -> LyricsDocument.Synced((get("lines") as? JsonArray).orEmpty().mapNotNull { value ->
        val line = value as? JsonObject ?: return@mapNotNull null
        val time = line.primitive("time")?.longOrNull ?: return@mapNotNull null
        val words = (line["words"] as? JsonArray).orEmpty().mapNotNull { w ->
            val obj = w as? JsonObject ?: return@mapNotNull null
            val t = obj.primitive("t")?.longOrNull ?: return@mapNotNull null
            val d = obj.primitive("d")?.longOrNull ?: return@mapNotNull null
            val text = obj.string("text") ?: return@mapNotNull null
            LyricWord(t, d, text)
        }
        LyricLine(
            startMs = time,
            text = line.string("text").orEmpty(),
            words = words,
            endMs = line.primitive("end")?.longOrNull,
            romanization = line.string("romanization"),
            translation = line.string("translation"),
            translationsByLanguage = line.languageTranslations("translationsByLanguage"),
        )
    })
    "instrumental" -> LyricsDocument.Instrumental
    "unavailable" -> LyricsDocument.Unavailable
    else -> null
}

private fun Map<String, String>.encodeTranslations() = JsonObject(mapValues { JsonPrimitive(it.value) })

private fun JsonObject.languageTranslations(key: String): Map<String, String> = buildMap {
    val variants = this@languageTranslations[key] as? JsonObject ?: return@buildMap
    for (language in variants.keys) {
        variants.string(language)?.let { put(language, it) }
    }
}

private fun JsonObject.indexedStrings(key: String, indices: IntRange): Map<Int, String> = buildMap {
    val saved = this@indexedStrings[key] as? JsonObject ?: return@buildMap
    saved.forEach { (key, value) ->
        val index = key.toIntOrNull()
        if (index != null && index in indices && value is JsonPrimitive && value.isString) {
            put(index, value.content)
        }
    }
}

private fun JsonObject.primitive(key: String) = get(key) as? JsonPrimitive
private fun JsonObject.string(key: String) = primitive(key)?.takeIf { it.isString }?.contentOrNull
private fun JsonObject.strings(key: String) = (get(key) as? JsonArray).orEmpty().mapNotNull {
    (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull
}
