package senada.catalog.dailymix

import coil3.PlatformContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.model.Track

internal data class DailyMixSnapshot(
    val attemptDate: LocalDate? = null,
    val radioCalls: Int = 0,
    val mixes: List<DailyMix> = emptyList(),
)

/** Menyimpan jatah radio dan mix terakhir dalam satu nilai JSON. */
internal class DailyMixStore(private val read: () -> String?, private val write: (String) -> Unit) {
    fun load(): DailyMixSnapshot {
        val root = runCatching { read()?.let { Json.parseToJsonElement(it).jsonObject } }.getOrNull()
            ?: return DailyMixSnapshot()
        val attemptDate = runCatching { root.string("attemptDate")?.let(LocalDate::parse) }.getOrNull()
        val calls = (root["radioCalls"] as? JsonPrimitive)?.intOrNull?.coerceIn(0, MAX_DAILY_MIXES) ?: 0
        val mixes = runCatching {
            root.getValue("mixes").jsonArray.map { it.jsonObject.toDailyMix() }.also(::validateMixes)
        }.getOrDefault(emptyList())
        return DailyMixSnapshot(attemptDate, calls, mixes)
    }

    fun save(snapshot: DailyMixSnapshot) = write(
        buildJsonObject {
            put("attemptDate", snapshot.attemptDate?.toString())
            put("radioCalls", snapshot.radioCalls)
            put("mixes", buildJsonArray { snapshot.mixes.forEach { add(it.toJson()) } })
        }.toString(),
    )
}

internal expect fun dailyMixStore(context: PlatformContext): DailyMixStore

/** Menyimpan snapshot halaman agar rute tetap membuka mix yang sama setelah pemulihan. */
internal fun DailyMix.encode(): String = toJson().toString()

internal fun decodeDailyMix(value: String): DailyMix? = runCatching {
    Json.parseToJsonElement(value).jsonObject.toDailyMix()
}.getOrNull()

private fun DailyMix.toJson() = buildJsonObject {
    put("date", date.toString())
    put("titleNumber", titleNumber)
    put("artists", buildJsonArray { artists.forEach { add(JsonPrimitive(it)) } })
    put("artwork", artworkUrl)
    put("tracks", buildJsonArray { tracks.forEach { add(it.toJson()) } })
}

private fun Track.toJson() = buildJsonObject {
    put("id", id)
    put("title", title)
    put("artists", buildJsonArray { artists.forEach { add(JsonPrimitive(it)) } })
    put("duration", durationMs)
    put("artwork", artworkUrl)
}

private fun JsonObject.toDailyMix(): DailyMix {
    val mix = DailyMix(
        date = LocalDate.parse(requireNotNull(string("date"))),
        titleNumber = requireNotNull(getValue("titleNumber").jsonPrimitive.intOrNull),
        artists = strings("artists"),
        artworkUrl = string("artwork"),
        tracks = getValue("tracks").jsonArray.map { it.jsonObject.toTrack() },
    )
    require(mix.titleNumber in 1..MAX_DAILY_MIXES && mix.artists.isNotEmpty())
    require(mix.tracks.size in 2..DAILY_MIX_TRACK_LIMIT && mix.tracks.all(Track::isDailyMixTrack))
    require(mix.tracks.distinctBy(Track::id).size == mix.tracks.size)
    return mix
}

private fun JsonObject.toTrack() = Track(
    id = requireNotNull(string("id")),
    title = requireNotNull(string("title")),
    artists = strings("artists"),
    durationMs = get("duration")?.jsonPrimitive?.longOrNull,
    artworkUrl = string("artwork"),
    source = YOUTUBE_MUSIC_SOURCE,
)

private fun validateMixes(mixes: List<DailyMix>) {
    require(mixes.size <= MAX_DAILY_MIXES && mixes.all { it.date == mixes.first().date })
    require(mixes.map(DailyMix::titleNumber) == (1..mixes.size).toList())
    val tracks = mixes.flatMap(DailyMix::tracks)
    require(tracks.distinctBy(Track::id).size == tracks.size)
}

private fun JsonObject.string(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull

private fun JsonObject.strings(key: String): List<String> =
    getValue(key).jsonArray.map { requireNotNull(it.jsonPrimitive.contentOrNull) }
