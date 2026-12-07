package senada.share

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import okio.Path
import senada.model.Track

class LyricCardExporterTest {
    private val files = FileSystem.SYSTEM
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "senada-card-exporter-${Random.nextLong()}"
    private val outDir = root / "out"
    private val audioDir = root / "audio"
    private val track = Track(id = "yt-1", title = "Lagu", artists = listOf("Artis"), source = "youtube")
    private val spec = LyricCardSpec(
        title = "Lagu",
        artists = "Artis",
        artworkUrl = null,
        before = null,
        lines = listOf(CardLine("Halo dunia", timing = null, startMs = 10_500, endMs = 11_500)),
        after = null,
        clipStartMs = 10_000,
        clipEndMs = 12_000,
        videoAvailable = true,
    )

    private val captures = mutableListOf<Long>()
    private val encoders = mutableListOf<FakeEncoder>()
    private val downloads = mutableListOf<Path>()

    @AfterTest
    fun cleanUp() = files.deleteRecursively(root, mustExist = false)

    private fun cardAudio(
        offline: String? = null,
        download: (Path) -> Unit = { target -> files.write(target) { writeUtf8("audio") } },
    ) = CardAudio(
        offlineUri = { offline },
        localUri = { null },
        download = { _, target ->
            downloads += target
            download(target)
        },
        tempDir = audioDir,
    )

    private fun exporter(
        audio: CardAudio = cardAudio(),
        frames: FrameSource = FrameSource { timeMs ->
            captures += timeMs
            FakeImageBitmap()
        },
        encoder: () -> VideoEncoder? = { FakeEncoder().also(encoders::add) },
    ) = LyricCardExporter(
        frames = frames,
        encoder = encoder,
        audio = audio,
        outDir = outDir,
        encodePng = { PNG_BYTES },
    )

    private fun outFiles(): List<Path> = files.listOrNull(outDir).orEmpty()

    @Test
    fun videoCapturesOneFramePerThirtiethSecond() = runTest {
        val result = exporter().video(spec, track, withSound = false, offsetMs = 0, progress = {})

        val done = assertIs<ExportResult.Done>(result)
        assertEquals("video/mp4", done.mimeType)
        assertFalse(done.audioMissing)
        assertTrue(files.exists(done.file))
        assertTrue(done.file.name.startsWith("senada-lyrics-") && done.file.name.endsWith(".mp4"))

        val encoder = encoders.single()
        assertEquals(StartCall(done.file, 1080, 1920, CARD_FPS, audio = null), encoder.starts.single())
        assertEquals(60, encoder.presentationUs.size)
        assertEquals(60, captures.size)
        assertEquals(spec.clipStartMs, captures.first())
        captures.forEachIndexed { index, timeMs -> assertEquals(spec.clipStartMs + index * 1000L / 30, timeMs) }
        assertEquals(33_333L, encoder.presentationUs[1] - encoder.presentationUs[0])
        encoder.presentationUs.forEachIndexed { index, us -> assertEquals(index * 1_000_000L / 30, us) }
        assertTrue(encoder.finished)
        assertFalse(encoder.cancelled)
    }

    @Test
    fun videoWithSoundPassesAudioRange() = runTest {
        val audio = cardAudio(offline = "file:///offline/yt-1.m4a")

        val result = exporter(audio).video(spec, track, withSound = true, offsetMs = 300, progress = {})

        val done = assertIs<ExportResult.Done>(result)
        assertFalse(done.audioMissing)
        val range = spec.audioRange(300)
        assertEquals(
            AudioClip("file:///offline/yt-1.m4a", range.first, range.last),
            encoders.single().starts.single().audio,
        )
        assertTrue(downloads.isEmpty())
    }

    /** Review Focus #4: suara lagu gagal diambil → video tetap jadi tanpa suara, dengan penanda untuk pesan. */
    @Test
    fun soundUnavailableFallsBackToSilent() = runTest {
        val audio = cardAudio(download = { throw IOException("offline") })

        val result = exporter(audio).video(spec, track, withSound = true, offsetMs = 0, progress = {})

        val done = assertIs<ExportResult.Done>(result)
        assertTrue(done.audioMissing)
        assertNull(encoders.single().starts.single().audio)
        assertTrue(files.exists(done.file))
    }

    /** Encoder iOS melempar dari `start()` bila file audio tidak punya track audio; ulangi tanpa suara. */
    @Test
    fun audioStartFailureRetriesSilently() = runTest {
        val exporter = exporter(encoder = {
            FakeEncoder(failStartWithAudio = encoders.isEmpty()).also(encoders::add)
        })

        val result = exporter.video(spec, track, withSound = true, offsetMs = 0, progress = {})

        val done = assertIs<ExportResult.Done>(result)
        assertTrue(done.audioMissing)
        assertEquals(2, encoders.size)
        val (failed, retry) = encoders
        assertTrue(failed.cancelled)
        assertTrue(failed.presentationUs.isEmpty())
        assertNull(retry.starts.single().audio)
        assertEquals(60, retry.presentationUs.size)
        assertTrue(retry.finished)
        assertEquals(listOf(done.file), outFiles())
        assertFalse(files.exists(downloads.single()))
    }

    /** Review Focus #3: sheet ditutup saat MP4 dibuat → encoder dibatalkan dan semua file sementara dihapus. */
    @Test
    fun cancellationCancelsEncoderAndDeletesFile() = runTest {
        val reached = CompletableDeferred<Unit>()
        val exporter = exporter(frames = { timeMs ->
            captures += timeMs
            if (captures.size == 10) {
                reached.complete(Unit)
                awaitCancellation()
            }
            FakeImageBitmap()
        })

        var result: ExportResult? = null
        val job = launch {
            result = exporter.video(spec, track, withSound = true, offsetMs = 0, progress = {})
        }
        reached.await()
        assertEquals(1, outFiles().size)
        assertTrue(files.exists(downloads.single()))

        job.cancelAndJoin()

        assertNull(result)
        val encoder = encoders.single()
        assertTrue(encoder.cancelled)
        assertFalse(encoder.finished)
        assertTrue(outFiles().isEmpty())
        assertFalse(files.exists(downloads.single()))
    }

    @Test
    fun temporaryAudioDeletedAfterSuccess() = runTest {
        val result = exporter().video(spec, track, withSound = true, offsetMs = 0, progress = {})

        val done = assertIs<ExportResult.Done>(result)
        assertFalse(done.audioMissing)
        val temporary = downloads.single()
        assertEquals(fileUriOf(temporary), encoders.single().starts.single().audio?.fileUri)
        assertFalse(files.exists(temporary))
        assertTrue(files.exists(done.file))
    }

    @Test
    fun temporaryAudioDeletedAfterFailure() = runTest {
        val exporter = exporter(encoder = { FakeEncoder(failFinish = true).also(encoders::add) })

        val result = exporter.video(spec, track, withSound = true, offsetMs = 0, progress = {})

        assertEquals(ExportResult.Failed, result)
        assertTrue(encoders.single().cancelled)
        assertTrue(outFiles().isEmpty())
        assertFalse(files.exists(downloads.single()))
    }

    @Test
    fun imageWritesPngAtImageTime() = runTest {
        val result = exporter().image(spec)

        val done = assertIs<ExportResult.Done>(result)
        assertEquals("image/png", done.mimeType)
        assertFalse(done.audioMissing)
        assertEquals(listOf(spec.imageTimeMs()), captures)
        assertTrue(done.file.name.startsWith("senada-lyrics-") && done.file.name.endsWith(".png"))
        assertContentEquals(PNG_BYTES, files.read(done.file) { readByteArray() })
        assertTrue(encoders.isEmpty())
    }

    @Test
    fun progressReachesOne() = runTest {
        val reported = mutableListOf<Float>()

        exporter().video(spec, track, withSound = false, offsetMs = 0, progress = { reported += it })

        assertEquals(1f, reported.last())
        assertTrue(reported.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(reported.all { it in 0f..1f })
    }

    @Test
    fun videoUnavailableForPlainLyricsFails() = runTest {
        val result = exporter().video(
            spec.copy(videoAvailable = false, clipStartMs = 0, clipEndMs = 0),
            track,
            withSound = true,
            offsetMs = 0,
            progress = {},
        )

        assertEquals(ExportResult.Failed, result)
        assertTrue(encoders.isEmpty())
        assertTrue(captures.isEmpty())
    }

    @Test
    fun missingEncoderFails() = runTest {
        val result = exporter(encoder = { null }).video(spec, track, withSound = true, offsetMs = 0, progress = {})

        assertEquals(ExportResult.Failed, result)
        assertTrue(captures.isEmpty())
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun clearDeletesEveryFileInOutDir() = runTest {
        val exporter = exporter()
        exporter.image(spec)
        files.write(outDir / "sisa.mp4") { writeUtf8("lama") }

        exporter.clear()

        assertTrue(outFiles().isEmpty())
    }

    @Test
    fun clearWithoutOutDirDoesNothing() {
        exporter().clear()

        assertFalse(files.exists(outDir))
    }

    private data class StartCall(val output: Path, val width: Int, val height: Int, val fps: Int, val audio: AudioClip?)

    private class FakeEncoder(
        private val failStartWithAudio: Boolean = false,
        private val failFinish: Boolean = false,
    ) : VideoEncoder {
        val starts = mutableListOf<StartCall>()
        val presentationUs = mutableListOf<Long>()
        var finished = false
        var cancelled = false

        override suspend fun start(output: Path, width: Int, height: Int, fps: Int, audio: AudioClip?) {
            starts += StartCall(output, width, height, fps, audio)
            // Seperti encoder iOS: file audio tanpa track audio membuat start() melempar IllegalStateException.
            check(!(failStartWithAudio && audio != null)) { "File audio tidak punya track audio" }
            FileSystem.SYSTEM.write(output) { writeUtf8("mp4") }
        }

        override suspend fun appendFrame(argb: IntArray, presentationUs: Long) {
            check(argb.size == 1080 * 1920)
            this.presentationUs += presentationUs
        }

        override suspend fun finish() {
            check(!failFinish) { "Menulis MP4 gagal" }
            finished = true
        }

        override fun cancel() {
            cancelled = true
        }
    }

    /** Bingkai 1080×1920 tanpa platform grafis, agar tes juga jalan di JVM Android tanpa `Bitmap`. */
    private class FakeImageBitmap : ImageBitmap {
        override val width: Int = 1080
        override val height: Int = 1920
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val hasAlpha: Boolean = true
        override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888

        override fun readPixels(
            buffer: IntArray,
            startX: Int,
            startY: Int,
            width: Int,
            height: Int,
            bufferOffset: Int,
            stride: Int,
        ) {
            buffer.fill(0xFF101010.toInt(), bufferOffset, bufferOffset + width * height)
        }

        override fun prepareToDraw() = Unit
    }

    private companion object {
        val PNG_BYTES = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
