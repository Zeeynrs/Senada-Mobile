package senada.catalog.youtube

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import senada.catalog.CatalogException
import senada.catalog.CatalogException.Kind
import senada.catalog.ResolvedAudio
import senada.catalog.StreamResolver
import senada.epochMillis
import senada.model.Track

/** Alamat audio AAC/MP4 langsung; URL terikat ke IP ponsel dan berlaku beberapa jam. */
internal class YouTubeMusicResolver(
    private val innertube: InnertubeClient,
    private val now: () -> Long = ::epochMillis,
) : StreamResolver {
    override suspend fun resolve(track: Track, saveData: Boolean): ResolvedAudio {
        val videoId = videoIdOf(track) ?: throw CatalogException(Kind.Unavailable, "Not a YouTube track: ${track.id}")
        val audio = parsePlayer(innertube.player(videoId), now(), saveData)
        return audio.copy(cacheKey = audio.cacheKey?.let { "yt:$videoId:$it" })
    }
}

internal fun parsePlayer(response: JsonObject, nowMs: Long, saveData: Boolean = false): ResolvedAudio {
    val status = response.string("playabilityStatus", "status")
    if (status != "OK") {
        val reason = response.string("playabilityStatus", "reason").orEmpty()
        // YouTube meminta "konfirmasi bukan bot" saat membatasi jaringan; semua lagu akan gagal sama.
        val kind = if (BOT_CHECK.containsMatchIn(reason)) Kind.RateLimited else Kind.Unavailable
        throw CatalogException(kind, "Playability $status: $reason")
    }

    val formats = response.array("streamingData", "adaptiveFormats").filter {
        !it.string("url").isNullOrBlank() && it.string("mimeType")?.substringBefore(';') == "audio/mp4"
    }
    val preferredItag = if (saveData) LOW_BITRATE_AAC_ITAG else AAC_ITAG
    val format = formats.firstOrNull { it.at("itag")?.toString() == preferredItag }
        ?: formats.firstOrNull { it.at("itag")?.toString() == AAC_ITAG }
        ?: formats.firstOrNull()
        ?: throw CatalogException(Kind.Unavailable, "No AAC audio stream")

    val expiresInSeconds = response.string("streamingData", "expiresInSeconds")?.toLongOrNull()
    return ResolvedAudio(
        location = format.string("url")!!,
        mimeType = "audio/mp4",
        expiresAtEpochMs = expiresInSeconds?.let { nowMs + it * 1_000 },
        loudnessDb = loudnessOf(response, format),
        cacheKey = format.at("itag")?.let { (it as? JsonPrimitive)?.content },
        contentLength = format.string("contentLength")?.toLongOrNull(),
    )
}

/**
 * Kenyaringan lagu relatif terhadap acuan YouTube (-14 LUFS). Balasan lama memberi `loudnessDb`
 * langsung; balasan baru memberi kenyaringan absolut per format.
 */
private fun loudnessOf(response: JsonObject, format: JsonElement): Double? {
    (response.at("playerConfig", "audioConfig", "loudnessDb") as? JsonPrimitive)?.doubleOrNull?.let { return it }
    val absolute = (format.at("trackAbsoluteLoudnessLkfs") as? JsonPrimitive)?.doubleOrNull ?: return null
    return absolute - REFERENCE_LOUDNESS_LKFS
}

private const val REFERENCE_LOUDNESS_LKFS = -14.0

/** AAC-LC ±128 kbps dalam MP4, didukung Media3 dan AVPlayer. */
private const val AAC_ITAG = "140"
private const val LOW_BITRATE_AAC_ITAG = "139"
private val BOT_CHECK = Regex("not a bot", RegexOption.IGNORE_CASE)
