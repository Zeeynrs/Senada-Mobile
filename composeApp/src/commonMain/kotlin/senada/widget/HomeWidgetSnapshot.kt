package senada.widget

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal const val WIDGET_SNAPSHOT_VERSION = 1

/** Teks widget dalam bahasa aplikasi, karena bahasa aplikasi bisa berbeda dari bahasa sistem. */
internal data class WidgetLabels(
    val nothingPlaying: String,
    val openApp: String,
    val dailyMixes: String,
    val noDailyMixes: String,
    val play: String,
    val pause: String,
    val next: String,
    val previous: String,
)

internal data class WidgetNowPlaying(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val isPlaying: Boolean,
    val canPrevious: Boolean,
    val canNext: Boolean,
) {
    val url: String get() = NOW_PLAYING_LINK
}

internal data class WidgetDailyMix(
    val number: Int,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
) {
    val url: String get() = dailyMixLink(number)
}

/**
 * Isi semua widget layar utama. Android menyimpannya sebagai JSON di preferensi, iOS menitipkannya
 * ke App Group untuk ekstensi widget; bentuk JSON-nya sama di kedua platform.
 */
internal data class HomeWidgetSnapshot(
    val labels: WidgetLabels,
    val nowPlaying: WidgetNowPlaying?,
    val dailyMixes: List<WidgetDailyMix>,
) {
    fun toJson(): String = buildJsonObject {
        put("version", WIDGET_SNAPSHOT_VERSION)
        put("labels", labels.toJson())
        put("nowPlaying", nowPlaying?.toJson() ?: JsonNull)
        put("dailyMixes", buildJsonArray { dailyMixes.forEach { add(it.toJson()) } })
    }.toString()

    companion object {
        /** Mengembalikan null untuk JSON rusak atau versi yang tidak dikenal. */
        fun fromJson(text: String): HomeWidgetSnapshot? = runCatching {
            val root = Json.parseToJsonElement(text).jsonObject
            if (root["version"]?.jsonPrimitive?.intOrNull != WIDGET_SNAPSHOT_VERSION) return null
            HomeWidgetSnapshot(
                labels = root.getValue("labels").jsonObject.toLabels(),
                nowPlaying = (root["nowPlaying"] as? JsonObject)?.toNowPlaying(),
                dailyMixes = root["dailyMixes"]?.jsonArray?.map { it.jsonObject.toDailyMix() }.orEmpty(),
            )
        }.getOrNull()
    }
}

private fun WidgetLabels.toJson() = buildJsonObject {
    put("nothingPlaying", nothingPlaying)
    put("openApp", openApp)
    put("dailyMixes", dailyMixes)
    put("noDailyMixes", noDailyMixes)
    put("play", play)
    put("pause", pause)
    put("next", next)
    put("previous", previous)
}

private fun WidgetNowPlaying.toJson() = buildJsonObject {
    put("title", title)
    put("artist", artist)
    put("artworkUrl", artworkUrl)
    put("isPlaying", isPlaying)
    put("canPrevious", canPrevious)
    put("canNext", canNext)
    put("url", url)
}

private fun WidgetDailyMix.toJson() = buildJsonObject {
    put("number", number)
    put("title", title)
    put("subtitle", subtitle)
    put("artworkUrl", artworkUrl)
    put("url", url)
}

private fun JsonObject.toLabels() = WidgetLabels(
    nothingPlaying = text("nothingPlaying"),
    openApp = text("openApp"),
    dailyMixes = text("dailyMixes"),
    noDailyMixes = text("noDailyMixes"),
    play = text("play"),
    pause = text("pause"),
    next = text("next"),
    previous = text("previous"),
)

private fun JsonObject.toNowPlaying() = WidgetNowPlaying(
    title = text("title"),
    artist = text("artist"),
    artworkUrl = optionalText("artworkUrl"),
    isPlaying = flag("isPlaying"),
    canPrevious = flag("canPrevious"),
    canNext = flag("canNext"),
)

private fun JsonObject.toDailyMix() = WidgetDailyMix(
    number = requireNotNull(getValue("number").jsonPrimitive.intOrNull),
    title = text("title"),
    subtitle = text("subtitle"),
    artworkUrl = optionalText("artworkUrl"),
)

private fun JsonObject.text(key: String): String = requireNotNull(optionalText(key))

private fun JsonObject.optionalText(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

private fun JsonObject.flag(key: String): Boolean = (get(key) as? JsonPrimitive)?.booleanOrNull ?: false
