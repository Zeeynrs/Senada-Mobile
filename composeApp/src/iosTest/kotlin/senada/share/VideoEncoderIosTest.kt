@file:OptIn(ExperimentalForeignApi::class)

package senada.share

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.readValue
import kotlinx.cinterop.set
import kotlinx.cinterop.useContents
import kotlinx.coroutines.runBlocking
import okio.Path
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.*
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID

class VideoEncoderIosTest {
    private val dir = NSTemporaryDirectory().trimEnd('/') + "/senada-video-test-" + NSUUID().UUIDString

    @AfterTest
    fun cleanup() {
        NSFileManager.defaultManager.removeItemAtPath(dir, null)
    }

    @Test
    fun encodesOneSecondSilentVideo() = runBlocking<Unit> {
        val out = "$dir/silent.mp4"
        encodeOneSecond(out.toPath(), audio = null)

        assertTrue(NSFileManager.defaultManager.fileExistsAtPath(out))
        val asset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(out), null)
        val video = asset.tracksWithMediaType(AVMediaTypeVideo).filterIsInstance<AVAssetTrack>()
        assertEquals(1, video.size)
        assertEquals(1.0, durationSeconds(video.single()), 0.05)
        assertTrue(asset.tracksWithMediaType(AVMediaTypeAudio).isEmpty())
    }

    @Test
    fun encodesWithAudioClip() = runBlocking<Unit> {
        NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
        val fixture = "$dir/fixture.m4a"
        writeAacFixture(fixture, seconds = 2)
        val fixtureUri = assertNotNull(NSURL.fileURLWithPath(fixture).absoluteString)

        val out = "$dir/with-audio.mp4"
        encodeOneSecond(out.toPath(), audio = AudioClip(fixtureUri, startMs = 500, endMs = 1500))

        assertTrue(NSFileManager.defaultManager.fileExistsAtPath(out))
        val asset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(out), null)
        assertEquals(1, asset.tracksWithMediaType(AVMediaTypeVideo).size)
        val audio = asset.tracksWithMediaType(AVMediaTypeAudio).filterIsInstance<AVAssetTrack>()
        assertEquals(1, audio.size)
        assertEquals(1.0, durationSeconds(audio.single()), 0.1)
    }

    /** 30 bingkai warna polos 1080×1920 pada 30 fps = 1 detik. */
    private suspend fun encodeOneSecond(out: Path, audio: AudioClip?) {
        val encoder = assertNotNull(createVideoEncoder())
        val frame = IntArray(WIDTH * HEIGHT) { 0xFF1E88E5.toInt() }
        encoder.start(out, WIDTH, HEIGHT, FPS, audio)
        repeat(FPS) { index -> encoder.appendFrame(frame, index * 1_000_000L / FPS) }
        encoder.finish()
    }

    private fun durationSeconds(track: AVAssetTrack): Double =
        track.timeRange.useContents { CMTimeGetSeconds(duration.readValue()) }

    /** Menulis nada sinus AAC mono ke file .m4a sebagai fixture. */
    private fun writeAacFixture(path: String, seconds: Int) {
        val sampleRate = 44_100
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to kAudioFormatMPEG4AAC.toInt(),
            AVSampleRateKey to sampleRate.toDouble(),
            AVNumberOfChannelsKey to 1,
        )
        val file = AVAudioFile(NSURL.fileURLWithPath(path), settings, null)
        val frames = (sampleRate * seconds).toUInt()
        val buffer = AVAudioPCMBuffer(file.processingFormat, frames)
        buffer.frameLength = frames
        val channel = assertNotNull(assertNotNull(buffer.floatChannelData)[0])
        for (i in 0 until frames.toInt()) {
            channel[i] = (sin(2 * PI * 440 * i / sampleRate) * 0.2).toFloat()
        }
        assertTrue(file.writeFromBuffer(buffer, null))
        // close() menuntaskan header m4a sekarang, bukan saat objek dibebaskan GC.
        file.close()
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920
        const val FPS = 30
    }
}
