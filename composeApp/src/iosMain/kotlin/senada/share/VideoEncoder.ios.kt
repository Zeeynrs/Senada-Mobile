@file:OptIn(ExperimentalForeignApi::class)

package senada.share

// Encoder video iOS: AVAssetWriter (H.264, MP4) dengan AVAssetWriterInputPixelBufferAdaptor BGRA.
// Piksel ARGB_8888 little-endian tersusun B,G,R,A di memori, jadi tiap baris disalin langsung ke
// CVPixelBuffer kCVPixelFormatType_32BGRA sesuai bytesPerRow. Audio dibaca AVAssetReader dengan
// timeRange klip dan diteruskan tanpa encode ulang (passthrough); timestamp-nya digeser ke 0.
// Audio diselipkan di antara bingkai video karena AVAssetWriter menahan satu input bila input lain
// tertinggal jauh (interleaving).

import kotlin.coroutines.resume
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readValue
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path
import platform.AVFoundation.*
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreMedia.*
import platform.CoreVideo.*
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSURL
import platform.posix.memcpy

internal actual fun createVideoEncoder(): VideoEncoder? = IosVideoEncoder()

private const val MICROS = 1_000_000

/** Audio boleh mendahului bingkai video sejauh ini sebelum ditunda ke bingkai berikutnya. */
private const val AUDIO_LEAD_US = 500_000L

private class IosVideoEncoder : VideoEncoder {
    private val gate = NSLock()
    private var writer: AVAssetWriter? = null
    private var videoInput: AVAssetWriterInput? = null
    private var adaptor: AVAssetWriterInputPixelBufferAdaptor? = null
    private var outputPath: String? = null
    private var width = 0
    private var height = 0
    private var frameDurationUs = 0L
    private var lastPresentationUs = -1L

    private var reader: AVAssetReader? = null
    private var readerOutput: AVAssetReaderTrackOutput? = null
    private var audioInput: AVAssetWriterInput? = null
    private var pendingAudio: CMSampleBufferRef? = null
    private var audioStartUs = 0L
    private var cancelled = false

    override suspend fun start(output: Path, width: Int, height: Int, fps: Int, audio: AudioClip?) {
        require(width > 0 && height > 0 && fps > 0)
        gate.locked {
            check(writer == null && !cancelled) { "Encoder hanya dipakai sekali" }
            this.width = width
            this.height = height
            frameDurationUs = MICROS.toLong() / fps
            val path = output.toString()
            outputPath = path
            val files = NSFileManager.defaultManager
            output.parent?.let { files.createDirectoryAtPath(it.toString(), true, null, null) }
            // AVAssetWriter gagal bila file tujuan sudah ada.
            files.removeItemAtPath(path, null)

            val newWriter = AVAssetWriter.assetWriterWithURL(NSURL.fileURLWithPath(path), AVFileTypeMPEG4, null)
                ?: error("AVAssetWriter tidak bisa dibuat")
            newWriter.shouldOptimizeForNetworkUse = true
            writer = newWriter

            val video = AVAssetWriterInput.assetWriterInputWithMediaType(
                AVMediaTypeVideo,
                mapOf<Any?, Any?>(
                    AVVideoCodecKey to AVVideoCodecTypeH264,
                    AVVideoWidthKey to width,
                    AVVideoHeightKey to height,
                ),
            )
            video.expectsMediaDataInRealTime = false
            check(newWriter.canAddInput(video)) { "Input video ditolak AVAssetWriter" }
            newWriter.addInput(video)
            videoInput = video
            adaptor = AVAssetWriterInputPixelBufferAdaptor.assetWriterInputPixelBufferAdaptorWithAssetWriterInput(
                video,
                mapOf<Any?, Any?>(
                    cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA.toInt(),
                    cfKey(kCVPixelBufferWidthKey) to width,
                    cfKey(kCVPixelBufferHeightKey) to height,
                    cfKey(kCVPixelBufferIOSurfacePropertiesKey) to emptyMap<Any?, Any?>(),
                ),
            )

            if (audio != null) openAudio(newWriter, audio)

            check(newWriter.startWriting()) { "startWriting gagal: ${newWriter.error?.localizedDescription}" }
            newWriter.startSessionAtSourceTime(CMTimeMake(0, MICROS))
        }
    }

    /** Menyiapkan pembaca audio passthrough dan input audio writer. Dipanggil di dalam [gate]. */
    private fun openAudio(writer: AVAssetWriter, clip: AudioClip) {
        require(clip.endMs > clip.startMs) { "Klip audio kosong" }
        val url = NSURL.URLWithString(clip.fileUri)?.takeIf { it.scheme != null }
            ?: NSURL.fileURLWithPath(clip.fileUri)
        val asset = AVURLAsset.URLAssetWithURL(url, null)
        val track = asset.tracksWithMediaType(AVMediaTypeAudio).filterIsInstance<AVAssetTrack>().firstOrNull()
            ?: error("File audio tidak punya track audio")
        val newReader = AVAssetReader.assetReaderWithAsset(asset, null) ?: error("AVAssetReader tidak bisa dibuat")
        // outputSettings null = sampel AAC asli, tanpa decode/encode ulang.
        val output = AVAssetReaderTrackOutput.assetReaderTrackOutputWithTrack(track, null)
        output.alwaysCopiesSampleData = false
        check(newReader.canAddOutput(output)) { "Output audio ditolak AVAssetReader" }
        newReader.addOutput(output)
        audioStartUs = clip.startMs * 1_000
        newReader.timeRange = CMTimeRangeMake(
            CMTimeMake(audioStartUs, MICROS),
            CMTimeMake((clip.endMs - clip.startMs) * 1_000, MICROS),
        )
        check(newReader.startReading()) { "startReading gagal: ${newReader.error?.localizedDescription}" }
        reader = newReader
        readerOutput = output

        // Passthrough ke MP4 butuh petunjuk format; ambil dari sampel pertama.
        val first = nextAudioSample() ?: error("Klip audio tidak berisi sampel")
        pendingAudio = first
        val input = AVAssetWriterInput.assetWriterInputWithMediaType(
            AVMediaTypeAudio,
            null,
            CMSampleBufferGetFormatDescription(first),
        )
        input.expectsMediaDataInRealTime = false
        check(writer.canAddInput(input)) { "Input audio ditolak AVAssetWriter" }
        writer.addInput(input)
        audioInput = input
    }

    override suspend fun appendFrame(argb: IntArray, presentationUs: Long) {
        require(argb.size >= width * height) { "Bingkai kurang dari ${width}x$height piksel" }
        val input = gate.locked { checkNotNull(videoInput) { "Encoder belum dimulai" } }
        while (true) {
            val ready = gate.locked {
                ensureWriting()
                // Selipkan audio dulu supaya writer tidak menahan input video.
                pumpAudio(untilUs = presentationUs + AUDIO_LEAD_US)
                input.readyForMoreMediaData
            }
            if (ready) break
            delay(2)
        }
        gate.locked {
            ensureWriting()
            val buffer = newPixelBuffer()
            try {
                copyPixels(argb, buffer)
                val appended = checkNotNull(adaptor).appendPixelBuffer(buffer, CMTimeMake(presentationUs, MICROS))
                check(appended) { "Bingkai gagal ditulis: ${writer?.error?.localizedDescription}" }
            } finally {
                CVPixelBufferRelease(buffer)
            }
            lastPresentationUs = maxOf(lastPresentationUs, presentationUs)
        }
    }

    override suspend fun finish() {
        val currentWriter = gate.locked {
            ensureWriting()
            check(lastPresentationUs >= 0) { "Belum ada bingkai" }
            checkNotNull(videoInput).markAsFinished()
            checkNotNull(writer)
        }
        while (true) {
            val audioDone = gate.locked {
                ensureWriting()
                pumpAudio(untilUs = Long.MAX_VALUE)
                audioInput == null
            }
            if (audioDone) break
            delay(2)
        }
        gate.locked {
            ensureWriting()
            currentWriter.endSessionAtSourceTime(CMTimeMake(lastPresentationUs + frameDurationUs, MICROS))
        }
        suspendCancellableCoroutine { continuation ->
            currentWriter.finishWritingWithCompletionHandler { continuation.resume(Unit) }
        }
        gate.locked {
            check(!cancelled) { "Encoder dibatalkan" }
            check(currentWriter.status == AVAssetWriterStatusCompleted) {
                "Video gagal diselesaikan: ${currentWriter.error?.localizedDescription}"
            }
            releaseAudio()
        }
    }

    override fun cancel() {
        gate.locked {
            if (cancelled) return@locked
            cancelled = true
            reader?.cancelReading()
            writer?.takeIf { it.status == AVAssetWriterStatusWriting }?.cancelWriting()
            releaseAudio()
            outputPath?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
        }
    }

    private fun ensureWriting() {
        check(!cancelled) { "Encoder dibatalkan" }
        val current = checkNotNull(writer) { "Encoder belum dimulai" }
        check(current.status == AVAssetWriterStatusWriting) {
            "AVAssetWriter berhenti: ${current.error?.localizedDescription}"
        }
    }

    /** Menulis sampel audio selama input siap dan waktunya (setelah digeser) ≤ [untilUs]. */
    private fun pumpAudio(untilUs: Long) {
        val input = audioInput ?: return
        while (input.readyForMoreMediaData) {
            val sample = pendingAudio ?: nextAudioSample()
            if (sample == null) {
                check(reader?.status != AVAssetReaderStatusFailed) {
                    "Audio gagal dibaca: ${reader?.error?.localizedDescription}"
                }
                input.markAsFinished()
                audioInput = null
                releaseAudio()
                return
            }
            pendingAudio = sample
            val shiftedUs = sampleTimeUs(sample) - audioStartUs
            if (shiftedUs > untilUs) return
            pendingAudio = null
            try {
                val retimed = retimed(sample, CMTimeMake(audioStartUs, MICROS))
                    ?: error("Timestamp audio gagal digeser")
                try {
                    check(input.appendSampleBuffer(retimed)) {
                        "Audio gagal ditulis: ${writer?.error?.localizedDescription}"
                    }
                } finally {
                    CFRelease(retimed)
                }
            } finally {
                CFRelease(sample)
            }
        }
    }

    /** Sampel audio berikutnya yang berisi data (+1 retain), atau null bila klip habis. */
    private fun nextAudioSample(): CMSampleBufferRef? {
        val output = readerOutput ?: return null
        while (reader?.status == AVAssetReaderStatusReading) {
            val sample = output.copyNextSampleBuffer() ?: return null
            if (CMSampleBufferGetNumSamples(sample) > 0) return sample
            CFRelease(sample)
        }
        return null
    }

    private fun releaseAudio() {
        pendingAudio?.let { CFRelease(it) }
        pendingAudio = null
        readerOutput = null
        reader = null
    }

    private fun newPixelBuffer(): CVPixelBufferRef = memScoped {
        val out = alloc<CVPixelBufferRefVar>()
        val pool = adaptor?.pixelBufferPool
        val status = if (pool != null) {
            CVPixelBufferPoolCreatePixelBuffer(null, pool, out.ptr)
        } else {
            CVPixelBufferCreate(null, width.convert(), height.convert(), kCVPixelFormatType_32BGRA, null, out.ptr)
        }
        check(status == kCVReturnSuccess) { "CVPixelBuffer gagal dibuat ($status)" }
        checkNotNull(out.value)
    }

    private fun copyPixels(argb: IntArray, buffer: CVPixelBufferRef) {
        check(CVPixelBufferLockBaseAddress(buffer, 0.convert()) == kCVReturnSuccess) { "CVPixelBuffer tidak bisa dikunci" }
        try {
            val base = checkNotNull(CVPixelBufferGetBaseAddress(buffer)).reinterpret<ByteVar>()
            val bytesPerRow = CVPixelBufferGetBytesPerRow(buffer).toLong()
            val rowBytes = width * 4
            argb.usePinned { pinned ->
                for (y in 0 until height) {
                    val row: CPointer<ByteVar>? = base + y * bytesPerRow
                    memcpy(row, pinned.addressOf(y * width), rowBytes.convert())
                }
            }
        } finally {
            CVPixelBufferUnlockBaseAddress(buffer, 0.convert())
        }
    }
}

private inline fun <T> NSLock.locked(block: () -> T): T {
    lock()
    try {
        return block()
    } finally {
        unlock()
    }
}

/** Kunci CFString sebagai objek Kotlin untuk NSDictionary (CFRetain diimbangi CFBridgingRelease). */
private fun cfKey(key: CFStringRef?): Any = checkNotNull(CFBridgingRelease(CFRetain(key)))

private fun sampleTimeUs(sample: CMSampleBufferRef): Long {
    val seconds = CMTimeGetSeconds(CMSampleBufferGetPresentationTimeStamp(sample))
    return if (seconds.isNaN()) 0L else (seconds * MICROS).toLong()
}

/** Salinan [sample] (+1 retain) dengan semua timestamp dikurangi [offset]. */
private fun retimed(sample: CMSampleBufferRef, offset: CValue<CMTime>): CMSampleBufferRef? = memScoped {
    val count = alloc<CMItemCountVar>()
    if (CMSampleBufferGetSampleTimingInfoArray(sample, 0, null, count.ptr) != 0) return null
    val entries = count.value
    val timings = allocArray<CMSampleTimingInfo>(entries)
    if (CMSampleBufferGetSampleTimingInfoArray(sample, entries, timings, count.ptr) != 0) return null
    for (i in 0 until entries.toInt()) {
        timings[i].presentationTimeStamp.shiftBack(offset)
        timings[i].decodeTimeStamp.shiftBack(offset)
    }
    val out = alloc<CMSampleBufferRefVar>()
    if (CMSampleBufferCreateCopyWithNewTiming(null, sample, entries, timings, out.ptr) != 0) return null
    out.value
}

private fun CMTime.shiftBack(offset: CValue<CMTime>) {
    if ((flags and kCMTimeFlags_Valid) == 0u) return
    val target = this
    CMTimeSubtract(target.readValue(), offset).useContents {
        target.value = value
        target.timescale = timescale
        target.flags = flags
        target.epoch = epoch
    }
}
