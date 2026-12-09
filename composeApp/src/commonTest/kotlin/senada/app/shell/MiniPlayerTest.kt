package senada.app.shell

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import senada.model.Track
import senada.playback.PlaybackState
import senada.playback.Queue
import senada.playback.SampleAudioSelection
import senada.playback.SampleAudioSource
import senada.playback.SampleAudioState
import senada.playback.SampleAudioStatus

class MiniPlayerTest {
    private val song = Track("yt:track:a", "Lagu", listOf("Artis"), source = "ytmusic")

    @Test
    fun hiddenWithEmptyQueueAndNothingSelected() {
        assertFalse(showsMiniPlayer(PlaybackState()))
    }

    @Test
    fun shownWhenQueueHasSongsButNothingIsSelected() {
        assertTrue(showsMiniPlayer(PlaybackState(queue = Queue().append(song))))
    }

    @Test
    fun shownForTheSampleButtons() {
        val sample = SampleAudioSelection("Selepas Hujan", SampleAudioSource.Local, "file:///contoh.m4a")
        assertTrue(showsMiniPlayer(PlaybackState(audio = SampleAudioState(sample, SampleAudioStatus.Playing))))
    }

    @Test
    fun profileSubpagesHideNavBarButKeepMiniPlayerWhenSongSelected() {
        val subpageWithSong = bottomOverlayVisibility(
            imeVisible = false,
            profileDetail = true,
            miniPlayerVisible = true,
        )
        assertFalse(subpageWithSong.showNavBar)
        assertTrue(subpageWithSong.showMiniPlayer)
        assertTrue(subpageWithSong.visible)

        val subpageWithoutSong = bottomOverlayVisibility(
            imeVisible = false,
            profileDetail = true,
            miniPlayerVisible = false,
        )
        assertFalse(subpageWithoutSong.showNavBar)
        assertFalse(subpageWithoutSong.showMiniPlayer)
        assertFalse(subpageWithoutSong.visible)

        val mainTabWithSong = bottomOverlayVisibility(
            imeVisible = false,
            profileDetail = false,
            miniPlayerVisible = true,
        )
        assertTrue(mainTabWithSong.showNavBar)
        assertTrue(mainTabWithSong.showMiniPlayer)

        val keyboardOpen = bottomOverlayVisibility(
            imeVisible = true,
            profileDetail = false,
            miniPlayerVisible = true,
        )
        assertFalse(keyboardOpen.visible)
    }

    @Test
    fun fullyVisibleItemIsOne() {
        assertEquals(1f, itemVisibleFraction(itemOffset = 0, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
        assertEquals(1f, itemVisibleFraction(itemOffset = 100, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
    }

    @Test
    fun halfVisibleItemIsHalf() {
        assertEquals(0.5f, itemVisibleFraction(itemOffset = -200, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
        assertEquals(0.5f, itemVisibleFraction(itemOffset = 800, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
    }

    @Test
    fun itemAboveViewportIsZero() {
        assertEquals(0f, itemVisibleFraction(itemOffset = -400, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
        assertEquals(0f, itemVisibleFraction(itemOffset = -500, itemSize = 400, viewportStart = 0, viewportEnd = 1000), 0.001f)
        assertEquals(0f, itemVisibleFraction(itemOffset = 0, itemSize = 0, viewportStart = 0, viewportEnd = 1000), 0.001f)
    }

    @Test
    fun hiddenOnHomeAboveThreshold() {
        assertFalse(miniPlayerShown(hasQueue = true, onHomeRoot = true, lanjutkanVisibleFraction = 0.31f))
        assertFalse(miniPlayerShown(hasQueue = true, onHomeRoot = true, lanjutkanVisibleFraction = 1f))
    }

    @Test
    fun shownAtThreshold() {
        assertTrue(miniPlayerShown(hasQueue = true, onHomeRoot = true, lanjutkanVisibleFraction = 0.30f))
        assertTrue(miniPlayerShown(hasQueue = true, onHomeRoot = true, lanjutkanVisibleFraction = 0f))
    }

    @Test
    fun shownOffHome() {
        assertTrue(miniPlayerShown(hasQueue = true, onHomeRoot = false, lanjutkanVisibleFraction = 1f))
    }

    @Test
    fun hiddenWithoutQueue() {
        assertFalse(miniPlayerShown(hasQueue = false, onHomeRoot = false, lanjutkanVisibleFraction = 0f))
        assertFalse(miniPlayerShown(hasQueue = false, onHomeRoot = true, lanjutkanVisibleFraction = 0f))
    }

    @Test
    fun shownOnHomeWhenWelcomeShowsWithSampleSelection() {
        assertTrue(
            miniPlayerShown(
                hasQueue = true,
                onHomeRoot = true,
                lanjutkanVisibleFraction = 1f,
                hasLanjutkanResume = false,
            ),
        )
    }
}
