package senada.share

import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import okio.Path
import senada.model.Track

class CardAudioTest {
    private val files = FileSystem.SYSTEM
    private val tempDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-card-audio-${Random.nextLong()}"
    private val youTubeTrack = Track(id = "yt-1", title = "Lagu", artists = listOf("Artis"), source = "youtube")
    private val localTrack = Track(id = "local:lagu.m4a", title = "Lagu", artists = listOf("Artis"), source = "local")
    private val downloads = mutableListOf<Path>()

    @AfterTest
    fun cleanUp() = files.deleteRecursively(tempDir, mustExist = false)

    private fun cardAudio(
        offline: String? = null,
        local: String? = null,
        download: (Path) -> Unit = { target -> files.write(target) { writeUtf8("audio") } },
    ) = CardAudio(
        offlineUri = { offline },
        localUri = { local },
        download = { _, target ->
            downloads += target
            download(target)
        },
        tempDir = tempDir,
    )

    @Test
    fun prefersOfflineFile() = runTest {
        val result = cardAudio(offline = "file:///offline/yt-1.m4a").locate(youTubeTrack)

        assertEquals(CardAudioResult.Ready("file:///offline/yt-1.m4a", temporary = null), result)
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun usesImportedFileForLocalTracks() = runTest {
        val result = cardAudio(local = "file:///imported/lagu.m4a").locate(localTrack)

        assertEquals(CardAudioResult.Ready("file:///imported/lagu.m4a", temporary = null), result)
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun downloadsToTempWhenNotOffline() = runTest {
        val result = cardAudio().locate(youTubeTrack)

        val ready = assertIs<CardAudioResult.Ready>(result)
        val temporary = ready.temporary!!
        assertEquals(tempDir, temporary.parent)
        assertTrue(temporary.name.endsWith(".m4a"))
        assertEquals(listOf(temporary), downloads)
        assertEquals("audio", files.read(temporary) { readUtf8() })
        assertEquals(fileUriOf(temporary), ready.fileUri)
        assertTrue(ready.fileUri.startsWith("file://"))
    }

    /** Review Focus #4: lagu YouTube belum diunduh saat offline → tanpa suara, bukan error buntu. */
    @Test
    fun downloadFailureIsUnavailable() = runTest {
        val result = cardAudio(download = { target ->
            files.write(target) { writeUtf8("sebagian") }
            throw IOException("offline")
        }).locate(youTubeTrack)

        assertEquals(CardAudioResult.Unavailable, result)
        assertEquals(1, downloads.size)
        assertFalse(files.exists(downloads.single()))
    }
}
