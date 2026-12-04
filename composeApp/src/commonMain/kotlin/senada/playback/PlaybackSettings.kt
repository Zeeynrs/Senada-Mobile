package senada.playback

import kotlin.math.pow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Pilihan kecepatan putar yang ditawarkan di layar. */
internal val playbackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Pilihan durasi crossfade dalam detik; 0 berarti lagu berganti tanpa pudar. */
internal val crossfadeChoices = listOf(0, 2, 4, 6, 8, 12)

internal data class PlaybackSettings(
    /** Saat antrean habis, tambahkan lagu serupa dari radio YouTube Music. */
    val autoplay: Boolean = true,
    /** Lewati otomatis lagu yang tidak tersedia, paling banyak [MAX_AUTO_SKIPS] kali berturut-turut. */
    val skipUnavailable: Boolean = true,
    /** Samakan kenyaringan lagu memakai data kenyaringan dari YouTube Music. */
    val normalizeVolume: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val speed: Float = 1f,
    val skipSilence: Boolean = false,
) {
    val crossfadeMs get() = crossfadeSeconds * 1_000L
}

/** Tersimpan sebagai satu objek JSON berversi; nilai yang rusak kembali ke bawaan. */
internal class PlaybackSettingsStore(private val read: () -> String?, private val write: (String) -> Unit) {
    fun load(): PlaybackSettings {
        val defaults = PlaybackSettings()
        return try {
            val value = Json.parseToJsonElement(read() ?: return defaults).jsonObject
            if (value["version"] != JsonPrimitive(1)) return defaults
            fun flag(key: String, fallback: Boolean) =
                (value[key] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull ?: fallback
            PlaybackSettings(
                autoplay = flag("autoplay", defaults.autoplay),
                skipUnavailable = flag("skipUnavailable", defaults.skipUnavailable),
                normalizeVolume = flag("normalizeVolume", defaults.normalizeVolume),
                crossfadeSeconds = (value["crossfadeSeconds"] as? JsonPrimitive)?.intOrNull
                    ?.takeIf { it in crossfadeChoices } ?: defaults.crossfadeSeconds,
                speed = (value["speed"] as? JsonPrimitive)?.floatOrNull
                    ?.takeIf { it in playbackSpeeds } ?: defaults.speed,
                skipSilence = flag("skipSilence", defaults.skipSilence),
            )
        } catch (_: Exception) {
            defaults
        }
    }

    fun save(settings: PlaybackSettings) = write(buildJsonObject {
        put("version", 1)
        put("autoplay", settings.autoplay)
        put("skipUnavailable", settings.skipUnavailable)
        put("normalizeVolume", settings.normalizeVolume)
        put("crossfadeSeconds", settings.crossfadeSeconds)
        put("speed", settings.speed)
        put("skipSilence", settings.skipSilence)
    }.toString())
}

/**
 * Pengali volume dari kenyaringan lagu relatif terhadap acuan YouTube ([loudnessDb] positif berarti
 * lebih keras). Lagu keras diredam; lagu pelan tidak dikeraskan agar tidak pecah.
 */
internal fun gainForLoudness(loudnessDb: Double?): Float {
    if (loudnessDb == null || !loudnessDb.isFinite() || loudnessDb <= 0) return 1f
    return 10.0.pow(-loudnessDb.coerceAtMost(MAX_ATTENUATION_DB) / 20).toFloat()
}

private const val MAX_ATTENUATION_DB = 18.0
internal const val MAX_AUTO_SKIPS = 3
