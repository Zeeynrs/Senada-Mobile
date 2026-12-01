package senada.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class HomeWidgetSnapshotTest {
    private val labels = WidgetLabels(
        nothingPlaying = "Belum ada lagu diputar",
        openApp = "Buka Senada",
        dailyMixes = "Mix harian",
        noDailyMixes = "Putar beberapa lagu",
        play = "Putar",
        pause = "Jeda",
        next = "Berikutnya",
        previous = "Sebelumnya",
    )
    private val snapshot = HomeWidgetSnapshot(
        labels = labels,
        nowPlaying = WidgetNowPlaying(
            title = "Lemon",
            artist = "Kenshi Yonezu",
            artworkUrl = "https://example.com/lemon.jpg",
            isPlaying = true,
            canPrevious = true,
            canNext = false,
        ),
        dailyMixes = listOf(
            WidgetDailyMix(1, "Mix Harian 1", "Hindia, Nadin Amizah dan lainnya", null),
            WidgetDailyMix(2, "Mix Harian 2", "Tulus", "file:///covers/2.jpg"),
        ),
    )

    @Test
    fun snapshotSurvivesARoundTrip() {
        assertEquals(snapshot, HomeWidgetSnapshot.fromJson(snapshot.toJson()))
        val empty = snapshot.copy(nowPlaying = null, dailyMixes = emptyList())
        assertEquals(empty, HomeWidgetSnapshot.fromJson(empty.toJson()))
    }

    /** Ekstensi widget iOS membaca kunci-kunci ini; mengubahnya harus disengaja. */
    @Test
    fun jsonUsesTheSharedContract() {
        val root = Json.parseToJsonElement(snapshot.toJson()).jsonObject
        assertEquals("1", root.getValue("version").jsonPrimitive.content)
        assertEquals("Jeda", root.getValue("labels").jsonObject.getValue("pause").jsonPrimitive.content)
        val nowPlaying = root.getValue("nowPlaying").jsonObject
        assertEquals("senada://now-playing", nowPlaying.getValue("url").jsonPrimitive.content)
        assertEquals("true", nowPlaying.getValue("isPlaying").jsonPrimitive.content)
        val mixes = root.getValue("dailyMixes").jsonArray
        assertEquals("senada://daily-mix/2", mixes[1].jsonObject.getValue("url").jsonPrimitive.content)
        assertEquals(JsonNull, mixes[0].jsonObject.getValue("artworkUrl"))

        val nothing = Json.parseToJsonElement(snapshot.copy(nowPlaying = null).toJson()).jsonObject
        assertEquals(JsonNull, nothing.getValue("nowPlaying"))
    }

    @Test
    fun unreadableSnapshotsAreRejected() {
        assertNull(HomeWidgetSnapshot.fromJson("not json"))
        assertNull(HomeWidgetSnapshot.fromJson(snapshot.toJson().replace("\"version\":1", "\"version\":2")))
        assertNull(HomeWidgetSnapshot.fromJson("""{"version":1}"""))
    }

    @Test
    fun unknownKeysAreIgnored() {
        val extended = snapshot.toJson().replaceFirst("{", """{"future":{"x":1},""")
        assertEquals(snapshot, HomeWidgetSnapshot.fromJson(extended))
    }
}
