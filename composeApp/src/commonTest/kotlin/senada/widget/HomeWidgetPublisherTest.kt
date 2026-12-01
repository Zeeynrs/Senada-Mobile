package senada.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import senada.app.AppLanguage
import senada.catalog.dailymix.DailyMix
import senada.model.Track
import senada.playback.FakeAudioOutput
import senada.playback.PlaybackController
import senada.playback.SampleAudioSelection
import senada.playback.SampleAudioSource

@OptIn(ExperimentalCoroutinesApi::class)
class HomeWidgetPublisherTest {
    private val output = FakeAudioOutput().apply { durationMs = 60_000L }
    private val first = Track(
        "demo:track:hujan", "Selepas Hujan", listOf("Senada", "Nadin"),
        artworkUrl = "https://example.com/hujan.jpg", source = "demo",
    )
    private val second = Track("demo:track:pagi", "Sebelum Pagi", listOf("Senada"), source = "demo")
    private val language = MutableStateFlow(AppLanguage.Indonesian)
    private val mixes = MutableStateFlow(emptyList<DailyMix>())
    private val published = mutableListOf<HomeWidgetSnapshot>()

    private fun TestScope.start(): PlaybackController {
        val playback = PlaybackController(output, backgroundScope) { entry ->
            SampleAudioSelection(entry.track.title, SampleAudioSource.Local, "file:///${entry.id}.m4a", entry.id)
        }
        HomeWidgetPublisher(playback.state, mixes, language, { published += it }).start(backgroundScope)
        settle()
        return playback
    }

    private fun TestScope.settle() {
        runCurrent()
        advanceTimeBy(WIDGET_PUBLISH_DEBOUNCE_MS + 1)
        runCurrent()
    }

    private val latest get() = published.last()

    @Test
    fun publishesTheEmptyStateAndThenTheCurrentSong() = runTest {
        val playback = start()
        assertEquals(1, published.size)
        assertNull(latest.nowPlaying)
        assertEquals("Belum ada lagu diputar", latest.labels.nothingPlaying)

        playback.addAll(listOf(first, second))
        playback.resume()
        settle()

        val nowPlaying = assertNotNull(latest.nowPlaying)
        assertEquals("Selepas Hujan", nowPlaying.title)
        assertEquals("Senada, Nadin", nowPlaying.artist)
        assertEquals("https://example.com/hujan.jpg", nowPlaying.artworkUrl)
        assertTrue(nowPlaying.isPlaying)
        assertTrue(nowPlaying.canNext)
    }

    @Test
    fun positionTicksDoNotRepublish() = runTest {
        val playback = start()
        playback.addAll(listOf(first, second))
        playback.resume()
        settle()
        val count = published.size

        repeat(30) {
            output.positionMs += 100
            advanceTimeBy(100)
            runCurrent()
        }
        settle()

        assertEquals(count, published.size)
    }

    @Test
    fun pauseAndSkipRepublish() = runTest {
        val playback = start()
        playback.addAll(listOf(first, second))
        playback.resume()
        settle()

        playback.pause()
        settle()
        assertFalse(assertNotNull(latest.nowPlaying).isPlaying)

        playback.next()
        settle()
        val nowPlaying = assertNotNull(latest.nowPlaying)
        assertEquals("Sebelum Pagi", nowPlaying.title)
        assertFalse(nowPlaying.canNext)
    }

    @Test
    fun languageAndDailyMixesRepublish() = runTest {
        start()
        mixes.value = listOf(
            DailyMix(LocalDate(2026, 12, 1), 2, listOf("Tulus"), null, listOf(second)),
            DailyMix(LocalDate(2026, 12, 1), 1, listOf("Hindia", "Nadin", "Tulus", "Sal"), "https://x/1.jpg", listOf(first)),
        )
        settle()
        assertEquals(listOf(1, 2), latest.dailyMixes.map(WidgetDailyMix::number))
        assertEquals("Mix Harian 1", latest.dailyMixes[0].title)
        assertEquals("Hindia, Nadin, Tulus dan lainnya", latest.dailyMixes[0].subtitle)
        assertEquals("senada://daily-mix/1", latest.dailyMixes[0].url)

        language.value = AppLanguage.English
        settle()
        assertEquals("Daily Mix 1", latest.dailyMixes[0].title)
        assertEquals("Nothing playing yet", latest.labels.nothingPlaying)
    }

    @Test
    fun aBurstOfChangesIsPublishedOnce() = runTest {
        val playback = start()
        val count = published.size
        playback.addAll(listOf(first, second))
        playback.resume()
        runCurrent()
        playback.next()
        runCurrent()
        language.value = AppLanguage.English
        settle()

        assertEquals(count + 1, published.size)
        assertEquals("Sebelum Pagi", latest.nowPlaying?.title)
    }

    @Test
    fun widgetButtonsDriveTheController() = runTest {
        val playback = start()
        playback.addAll(listOf(first, second))
        playback.resume()
        runCurrent()

        playback.perform(WidgetCommand.Toggle)
        runCurrent()
        assertFalse(playback.state.value.audio.isActive)
        playback.perform(WidgetCommand.Toggle)
        runCurrent()
        assertTrue(playback.state.value.audio.isActive)
        playback.perform(WidgetCommand.Next)
        runCurrent()
        assertEquals("Sebelum Pagi", playback.state.value.currentEntry?.track?.title)
        assertEquals(WidgetCommand.Previous, WidgetCommand.parse("previous"))
        assertNull(WidgetCommand.parse("rewind"))
    }
}
