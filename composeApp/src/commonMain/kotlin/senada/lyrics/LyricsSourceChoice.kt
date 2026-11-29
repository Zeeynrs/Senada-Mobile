package senada.lyrics

import coil3.PlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal const val LRCLIB_SOURCE_ID = "lrclib"

/** Every provider id a user can pin, with its display name, in preference order. */
internal val LYRICS_SOURCE_NAMES: Map<String, String> = linkedMapOf(
    "betterlyrics" to "BetterLyrics",
    "lyricsplus" to "LyricsPlus",
    "simpmusic" to "SimpMusic",
    "netease" to "NetEase",
    "qqmusic" to "QQ Music",
    "kugou" to "KuGou",
    LRCLIB_SOURCE_ID to "LRCLIB",
)

internal fun lyricsSourceName(sourceId: String): String = LYRICS_SOURCE_NAMES[sourceId] ?: sourceId

internal enum class LyricsTiming { Word, Line, Text }

internal data class LyricsSourceOption(val sourceId: String, val timing: LyricsTiming)

internal data class LyricsSourceChoices(
    /** Providers with lyrics that fit the track, in preference order. */
    val options: List<LyricsSourceOption>,
    /** The provider the automatic choice uses, or null when none fits. */
    val automaticSourceId: String?,
    /** Every provider that was asked, including those without lyrics. */
    val searchedSourceIds: List<String>,
)

/** Persists the lyrics provider a user pinned per track (keyed by `Track.id`) as one versioned JSON payload. */
internal class LyricsSourceStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
) {
    fun loadAll(): Map<String, String> = try {
        val root = read()?.let { Json.parseToJsonElement(it).jsonObject }
        val entries = root?.takeIf { it["version"] == JsonPrimitive(VERSION) }?.get("sources") as? JsonObject
        entries.orEmpty().mapNotNull { (trackId, element) ->
            (element as? JsonPrimitive)?.takeIf { it.isString && trackId.isNotEmpty() }?.content
                ?.takeIf { it in LYRICS_SOURCE_NAMES }
                ?.let { trackId to it }
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }

    fun saveAll(sources: Map<String, String>) {
        val payload = buildJsonObject {
            put("version", VERSION)
            put("sources", buildJsonObject {
                for ((trackId, sourceId) in sources) {
                    if (trackId.isNotEmpty() && sourceId in LYRICS_SOURCE_NAMES) put(trackId, sourceId)
                }
            })
        }
        write(payload.toString())
    }

    private companion object {
        const val VERSION = 1
    }
}

/** The pinned provider per track. Downloads keep the automatic choice; a pin is fetched online on top of it. */
internal class LyricsSourceController(private val store: LyricsSourceStore) {
    private val sources = MutableStateFlow<Map<String, String>>(emptyMap())
    val state: StateFlow<Map<String, String>> = sources.asStateFlow()

    private val editedBeforeRestore = mutableSetOf<String>()
    private var restored = false

    suspend fun restore() {
        if (restored) return
        val loaded = withContext(Dispatchers.Default) { store.loadAll() }
        restored = true
        if (editedBeforeRestore.isEmpty()) {
            sources.value = loaded
            return
        }
        val pending = sources.value
        val merged = editedBeforeRestore.fold(loaded) { acc, trackId ->
            pending[trackId]?.let { acc + (trackId to it) } ?: (acc - trackId)
        }
        editedBeforeRestore.clear()
        sources.value = merged
        store.saveAll(merged)
    }

    fun sourceFor(trackId: String?): String? = trackId?.let { sources.value[it] }

    /** Pins [sourceId] for [trackId]; null (or an unknown id) goes back to the automatic choice. */
    fun select(trackId: String, sourceId: String?) {
        if (trackId.isEmpty()) return
        val pinned = sourceId?.takeIf { it in LYRICS_SOURCE_NAMES }
        val current = sources.value
        // Before restore the flow is still empty, so record every edit to win over the stored pin.
        if (restored && current[trackId] == pinned) return
        val next = if (pinned == null) current - trackId else current + (trackId to pinned)
        sources.value = next
        if (restored) store.saveAll(next) else editedBeforeRestore += trackId
    }
}

internal expect fun lyricsSourceStore(context: PlatformContext): LyricsSourceStore
