package senada.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import senada.lyrics.sources.LyricsCandidate
import senada.lyrics.sources.LyricsSource
import senada.model.Track

class LyricsSourceChoiceTest {
    private val track = Track("yt:track:a", "Jendela & Awan", listOf("Rintik"), 91_700, source = "ytmusic")
    private val lrclibSynced = """{"trackName":"Jendela & Awan","artistName":"Rintik","duration":91.7,""" +
        """"syncedLyrics":"[00:01.00]Baris LRCLIB\n[00:04.00]Kedua"}"""

    private class FakeSource(override val id: String, private val result: () -> List<LyricsCandidate>) : LyricsSource {
        var calls = 0
        override suspend fun search(track: Track): List<LyricsCandidate> {
            calls++
            return result()
        }
    }

    private fun wordCandidate(sourceId: String, durationMs: Long, firstWord: String) = LyricsCandidate(
        sourceId = sourceId,
        lines = listOf(
            LyricLine(1_000L, "$firstWord turun", listOf(LyricWord(1_000L, 300L, firstWord), LyricWord(1_300L, 300L, "turun"))),
            LyricLine(4_000L, "lagi", listOf(LyricWord(4_000L, 300L, "lagi"))),
        ),
        wordSynced = true,
        title = track.title,
        artist = track.artists.first(),
        durationMs = durationMs,
    )

    private fun repository(lrclib: String?, vararg sources: LyricsSource) = LyricsRepository(
        HttpClient(MockEngine { request ->
            when {
                lrclib == null -> respond("", HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath == "/api/get" -> respond(lrclib)
                else -> respond("[]")
            }
        }),
        wordSources = sources.toList(),
    )

    private fun LyricsDocument.firstText() = (this as LyricsDocument.Synced).lines.first().text

    @Test
    fun pinnedSourceReplacesTheAutomaticChoice() = runTest {
        val better = FakeSource("betterlyrics") { listOf(wordCandidate("betterlyrics", 92_000L, "Otomatis")) }
        val plus = FakeSource("lyricsplus") { listOf(wordCandidate("lyricsplus", 91_000L, "Pilihan")) }
        val repo = repository("null", better, plus)

        assertEquals("Otomatis turun", repo.get(track).firstText())
        assertEquals("Pilihan turun", repo.get(track, "lyricsplus").firstText())
        assertEquals("Otomatis turun", repo.get(track).firstText())
        // Switching back and forth reuses the first search.
        assertEquals(1, better.calls)
        assertEquals("Baris LRCLIB", repository(lrclibSynced, better).get(track, LRCLIB_SOURCE_ID).firstText())
    }

    @Test
    fun pinnedSourceWithoutLyricsFallsBackToAutomatic() = runTest {
        val better = FakeSource("betterlyrics") { listOf(wordCandidate("betterlyrics", 92_000L, "Otomatis")) }
        val empty = FakeSource("kugou") { emptyList() }

        assertEquals("Otomatis turun", repository("null", better, empty).get(track, "kugou").firstText())
        assertEquals("Otomatis turun", repository("null", better).get(track, LRCLIB_SOURCE_ID).firstText())
    }

    @Test
    fun choicesListEverySourceWithLyricsAndTheAutomaticPick() = runTest {
        val better = FakeSource("betterlyrics") { listOf(wordCandidate("betterlyrics", 92_000L, "Otomatis")) }
        val netease = FakeSource("netease") { listOf(wordCandidate("netease", 91_500L, "Baris").copy(wordSynced = false)) }
        val wrongSong = FakeSource("qqmusic") { listOf(wordCandidate("qqmusic", 140_000L, "Salah")) }
        val repo = repository(lrclibSynced, better, netease, wrongSong)

        val choices = repo.sourceChoices(track)

        assertEquals(
            listOf(
                LyricsSourceOption("betterlyrics", LyricsTiming.Word),
                LyricsSourceOption("netease", LyricsTiming.Line),
                LyricsSourceOption(LRCLIB_SOURCE_ID, LyricsTiming.Line),
            ),
            choices.options,
        )
        assertEquals("betterlyrics", choices.automaticSourceId)
        assertEquals(listOf("betterlyrics", "netease", "qqmusic", LRCLIB_SOURCE_ID), choices.searchedSourceIds)
        assertEquals("Otomatis turun", repo.get(track).firstText())
        assertEquals(1, better.calls)
    }

    @Test
    fun choicesSurviveAnLrclibOutage() = runTest {
        val better = FakeSource("betterlyrics") { listOf(wordCandidate("betterlyrics", 92_000L, "Otomatis")) }

        val choices = repository(lrclib = null, better).sourceChoices(track)

        assertEquals(listOf(LyricsSourceOption("betterlyrics", LyricsTiming.Word)), choices.options)
        assertEquals("betterlyrics", choices.automaticSourceId)
    }

    @Test
    fun automaticLabelNamesTheProviderThatWonEvenWhenTwoReturnTheSameLines() = runTest {
        val netease = FakeSource("netease") { listOf(wordCandidate("netease", 95_000L, "Sama").copy(wordSynced = false)) }
        val kugou = FakeSource("kugou") { listOf(wordCandidate("kugou", 91_700L, "Sama").copy(wordSynced = false)) }

        // KuGou's duration fits better, so it wins although NetEase comes first with identical lines.
        assertEquals("kugou", repository("null", netease, kugou).sourceChoices(track).automaticSourceId)
    }

    @Test
    fun clearingAPinBeforeRestoreWinsOverTheStoredPin() = runTest {
        var persisted: String? = """{"version":1,"sources":{"yt:track:a":"netease"}}"""
        val controller = LyricsSourceController(LyricsSourceStore({ persisted }, { persisted = it }))
        controller.select("yt:track:a", null)
        controller.restore()

        assertNull(controller.sourceFor("yt:track:a"))
        assertEquals(emptyMap(), LyricsSourceStore({ persisted }, {}).loadAll())
    }

    @Test
    fun storeKeepsOnlyKnownSourcesAndSurvivesARestart() = runTest {
        var persisted: String? = null
        val controller = LyricsSourceController(LyricsSourceStore({ persisted }, { persisted = it }))
        controller.restore()
        controller.select("yt:track:a", "netease")
        controller.select("yt:track:b", "lyricsplus")
        controller.select("yt:track:b", null)
        controller.select("yt:track:c", "bukan-sumber")

        val restarted = LyricsSourceController(LyricsSourceStore({ persisted }, { persisted = it }))
        restarted.restore()

        assertEquals(mapOf("yt:track:a" to "netease"), restarted.state.value)
        assertEquals("netease", restarted.sourceFor("yt:track:a"))
        assertNull(restarted.sourceFor("yt:track:b"))
        assertEquals(emptyMap(), LyricsSourceStore({ "{rusak" }, {}).loadAll())
    }
}
