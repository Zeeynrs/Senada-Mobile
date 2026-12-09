package senada.playback

import coil3.PlatformContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Menyimpan ID lagu yang harus diputar sampai outro selesai. */
internal class OutroKeepStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
) {
    fun loadAll(): Set<String> = try {
        val root = read()?.let { Json.parseToJsonElement(it) as? JsonObject }
        val tracks = root?.takeIf { it["version"] == JsonPrimitive(VERSION) }?.get("tracks") as? JsonArray
        tracks.orEmpty().mapNotNullTo(mutableSetOf()) { element ->
            (element as? JsonPrimitive)?.takeIf { it.isString && it.content.isNotEmpty() }?.content
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        emptySet()
    }

    fun saveAll(trackIds: Set<String>) {
        val payload = buildJsonObject {
            put("version", VERSION)
            put("tracks", buildJsonArray {
                for (trackId in trackIds) {
                    if (trackId.isNotEmpty()) add(JsonPrimitive(trackId))
                }
            })
        }
        write(payload.toString())
    }

    private companion object {
        const val VERSION = 1
    }
}

internal class OutroKeepController(private val store: OutroKeepStore) {
    private val keptTracks = MutableStateFlow<Set<String>>(emptySet())
    val state: StateFlow<Set<String>> = keptTracks.asStateFlow()

    private val editedBeforeRestore = mutableSetOf<String>()
    private var restored = false

    suspend fun restore() {
        if (restored) return
        val loaded = withContext(Dispatchers.Default) { store.loadAll() }
        if (restored) return
        restored = true
        if (editedBeforeRestore.isEmpty()) {
            keptTracks.value = loaded
            return
        }

        val merged = (loaded - editedBeforeRestore) + keptTracks.value
        editedBeforeRestore.clear()
        keptTracks.value = merged
        store.saveAll(merged)
    }

    fun isKept(trackId: String?): Boolean = trackId != null && trackId in keptTracks.value

    fun setKept(trackId: String, kept: Boolean) {
        if (trackId.isEmpty()) return
        val current = keptTracks.value
        // Merekam penghapusan juga, meski penanda dari penyimpanan belum dimuat.
        if (restored && (trackId in current) == kept) return
        val next = if (kept) current + trackId else current - trackId
        keptTracks.value = next
        if (restored) store.saveAll(next) else editedBeforeRestore += trackId
    }
}

internal expect fun outroKeepStore(context: PlatformContext): OutroKeepStore
