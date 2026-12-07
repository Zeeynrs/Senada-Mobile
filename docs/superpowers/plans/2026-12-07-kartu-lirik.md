# Kartu Lirik Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pengguna memilih 1–4 baris lirik dan membagikannya sebagai gambar atau video 9:16 bergaya layar karaoke Senada, dengan tautan ke GitHub. README menyambut pendatang baru.

**Architecture:** Satu composable kartu di `commonMain` digambar pada waktu tertentu ke `GraphicsLayer` tersembunyi. Bingkainya dibaca sebagai piksel ARGB dan diserahkan ke `VideoEncoder` per platform (MediaCodec+MediaMuxer / AVAssetWriter), yang juga menyalin potongan audio AAC tanpa encode ulang. Bagikan dan simpan lewat `expect/actual`.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.9.3, Okio, Ktor, Media3 tidak dipakai di sini (MediaCodec/MediaExtractor/MediaMuxer langsung), AVFoundation, Photos, UIKit.

**Spec:** `docs/superpowers/specs/2026-12-07-kartu-lirik-design.md`

## Global Constraints

- Kartu 9:16, dirender **1080×1920 px** dengan `Density(3f)` sehingga tata letak dirancang di **360×640 dp**.
- Video **30 fps**, H.264 + AAC (bila suara), MP4.
- Pilihan **1–4 baris berurutan**. Konteks: 1 baris sebelum dan 1 sesudah, redup.
- Klip: mulai `firstLine.startMs − 500`, berakhir `lastLineEnd + 500`, total maksimal **15 000 ms** (dipotong di akhir).
- Teks penting tidak boleh berada di **14 % atas dan 14 % bawah** kartu (≤ 89,6 dp dari tepi di 640 dp).
- Gaya tetap: sorotan Karaoke, efek `KaraokeWordEffect.Sweep`, font Sans (Plus Jakarta Sans), rata kiri, tanpa terjemahan, romanisasi, atau vokal latar. `LyricsAppearance` pengguna diabaikan.
- Teks bagikan: `"Dengar di Senada → https://github.com/Zeeynrs/Senada-Mobile"` (id) / `"Listen on Senada → https://github.com/Zeeynrs/Senada-Mobile"` (en). Di kartu: `github.com/Zeeynrs/Senada-Mobile`.
- Semua string UI baru masuk ke `values/strings.xml` **dan** `values-id/strings.xml`.
- Pratinjau video berupa composable beranimasi tanpa suara. MP4 dibuat hanya setelah Bagikan/Simpan. Pemutaran lagu tidak boleh dijeda, di-duck, atau di-seek oleh fitur ini.
- Bila `createVideoEncoder` mengembalikan `null` (fallback iOS), pilihan Video disembunyikan. Gambar tetap tersedia.
- Waktu kartu memakai **waktu lirik**. Waktu audio = `lyricSeekPositionMs(lyricMs, offsetMs)` (`LyricsSyncClock.kt`).

## Review Focus

1. **Baris terakhir lagu tanpa `endMs` dan tanpa baris berikutnya.** Klip harus tetap punya akhir yang wajar (fallback `startMs + 5000`), bukan durasi 0 atau tak hingga. Diuji di Task 1.
2. **Offset lirik per lagu ≠ 0.** Audio di video harus sejajar dengan sorotan, sama seperti di layar lirik. Diuji di Task 1 (`audioRange`).
3. **Pengguna menutup sheet atau membatalkan saat MP4 sedang dibuat.** Encoder harus dibatalkan dan file sementara dihapus, tanpa crash. Diuji di Task 5.
4. **Lagu YouTube yang belum diunduh, saat offline.** Suara lagu gagal diambil. Video tetap bisa dibuat tanpa suara, dengan pesan, bukan error buntu. Diuji di Task 4.
5. **Baris lirik yang sangat panjang (atau aksara CJK).** Teks harus membungkus dan tetap di dalam area aman. Kalau 4 baris tidak muat, ukuran font turun. Diuji di Task 2 (`cardFontSizeSp`).

---

## File Structure

| File | Tanggung jawab |
|---|---|
| `commonMain/.../share/LyricCardSpec.kt` | Model pilihan, aturan rentang, perhitungan klip (murni) |
| `commonMain/.../share/LyricCard.kt` | Composable kartu + ukuran font |
| `commonMain/.../share/LyricCardStage.kt` | Panggung tersembunyi yang menangkap bingkai `ImageBitmap` |
| `commonMain/.../share/CardAudio.kt` | Mencari file audio untuk klip |
| `commonMain/.../share/VideoEncoder.kt` | `expect` encoder + `AudioClip` |
| `commonMain/.../share/LyricCardExporter.kt` | Menyusun ekspor gambar/video, progres, batal, pembersihan |
| `commonMain/.../share/CardSharing.kt` | `expect` bagikan, simpan, dan encode PNG |
| `commonMain/.../share/LyricCardSheet.kt` | Sheet pratinjau |
| `{android,ios}Main/.../share/*.kt` | `actual` encoder, sharing, PNG |
| `commonMain/.../lyrics/LyricsPanel.kt` | Mode pilih (tekan lama), bilah pilihan |

(`commonMain/...` = `composeApp/src/commonMain/kotlin/senada`, sama untuk set lain.)

---

### Task 1: Model pilihan dan perhitungan klip

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/share/LyricCardSpec.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/share/LyricCardSpecTest.kt`

**Interfaces:**
- Produces:
  - `internal data class LineSelection(val anchor: Int, val first: Int, val last: Int)` dengan `val size: Int`, `operator fun contains(index: Int): Boolean`.
  - `internal fun LineSelection.tap(index: Int): LineSelection?`. Mengembalikan `null` bila pilihan habis (mode pilih ditutup).
  - `internal fun startSelection(index: Int): LineSelection`
  - `internal data class CardLine(val text: String, val timing: KaraokeTiming?, val startMs: Long, val endMs: Long)`
  - `internal data class LyricCardSpec(val title: String, val artists: String, val artworkUrl: String?, val before: String?, val lines: List<CardLine>, val after: String?, val clipStartMs: Long, val clipEndMs: Long, val videoAvailable: Boolean)` dengan `val durationMs`.
  - `internal fun lyricCardSpec(track: Track, document: LyricsDocument, selection: LineSelection): LyricCardSpec?`
  - `internal fun LyricCardSpec.audioRange(offsetMs: Int): LongRange` (waktu audio)
  - `internal fun LyricCardSpec.imageTimeMs(): Long`
  - `internal const val MAX_CARD_LINES = 4`, `CARD_PAD_MS = 500L`, `MAX_CLIP_MS = 15_000L`, `FALLBACK_LINE_MS = 5_000L`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun tapExtendsToContiguousRange() {
    assertEquals(LineSelection(5, 5, 7), startSelection(5).tap(7))
    assertEquals(LineSelection(5, 3, 5), startSelection(5).tap(3))
}
@Test fun tapBeyondFourKeepsTappedLineAndThreeTowardAnchor() {
    assertEquals(LineSelection(2, 6, 9), startSelection(2).tap(9))
}
@Test fun tapOnEdgeShrinksAndOnLastLineCloses() {
    assertEquals(LineSelection(5, 5, 6), LineSelection(5, 5, 7).tap(7))
    assertNull(startSelection(5).tap(5))
}
@Test fun clipPadsAndCapsAtFifteenSeconds() {
    // baris 10s–14s, 14s–30s: dipilih keduanya
    val spec = lyricCardSpec(track, synced(10_000 to 14_000, 14_000 to 30_000), LineSelection(0, 0, 1))!!
    assertEquals(9_500, spec.clipStartMs)
    assertEquals(24_500, spec.clipEndMs)
}
@Test fun lastLineWithoutEndUsesFallback() {
    val spec = lyricCardSpec(track, synced(10_000 to null), LineSelection(0, 0, 0))!!
    assertEquals(15_500, spec.clipEndMs) // 10_000 + 5_000 + 500
}
@Test fun lineWithoutEndUsesNextLineStart() { /* end = next.startMs */ }
@Test fun clipStartNeverNegative() { /* baris di 200 ms → clipStartMs == 0 */ }
@Test fun contextLinesAreNeighbours() { /* before = index first-1, after = last+1, null di tepi */ }
@Test fun plainLyricsHaveNoVideoAndNoTiming() {
    val spec = lyricCardSpec(track, LyricsDocument.Plain(listOf("a", "b")), LineSelection(0, 0, 1))!!
    assertFalse(spec.videoAvailable); assertTrue(spec.lines.all { it.timing == null })
}
@Test fun instrumentalAndUnavailableGiveNull() { /* null */ }
@Test fun audioRangeAppliesLyricsOffset() {
    val spec = lyricCardSpec(track, synced(10_000 to 14_000), LineSelection(0, 0, 0))!!
    assertEquals(lyricSeekPositionMs(9_500, 300)..lyricSeekPositionMs(14_500, 300), spec.audioRange(300))
}
@Test fun imageTimeIsMiddleOfLastSelectedLine() { /* (start+end)/2 baris terakhir */ }
```

`synced(...)` adalah helper tes yang membuat `LyricsDocument.Synced` dari pasangan `startMs to endMs?` dengan teks `"line N"` dan tanpa kata.

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :composeApp:testDebugUnitTest --tests 'senada.share.LyricCardSpecTest'`
Expected: FAIL (unresolved references)

- [ ] **Step 3: Implement `LyricCardSpec.kt`**

`CardLine.timing` memakai `karaokeTiming(line, nextStartMs)` yang sudah ada, sehingga baris tanpa waktu per kata otomatis menyala per baris (`isEstimated`). Akhir baris = `line.endMs ?: next.startMs ?: startMs + FALLBACK_LINE_MS`. Untuk `Plain`, `startMs = endMs = 0`, `timing = null`, dan `clipStartMs = clipEndMs = 0`. `artists` adalah `track.artists.joinToString()`.

- [ ] **Step 4: Run to verify pass** (perintah yang sama, PASS)

- [ ] **Step 5: Commit** `feat(share): lyric card selection and clip timing`

---

### Task 2: Composable kartu dan panggung bingkai

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/share/LyricCard.kt`, `.../share/LyricCardStage.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/share/LyricCardLayoutTest.kt`

**Interfaces:**
- Consumes: `LyricCardSpec`, `CardLine` (Task 1); `KaraokeText(timing, positionMs: LongState, color, style, effect = KaraokeWordEffect.Sweep)`; `dominantAccent`/`accessibleAccent` (`ArtworkAccent.kt`); `Res.drawable.senada_mark`.
- Produces:
  - `@Composable internal fun LyricCard(spec: LyricCardSpec, accent: Color, artwork: Painter?, timeMs: LongState, modifier: Modifier = Modifier)`, digambar di 360×640 dp.
  - `internal fun cardFontSizeSp(lines: List<String>): Float`
  - `internal class LyricCardStage` dengan `suspend fun capture(timeMs: Long): ImageBitmap`. Dibuat lewat `@Composable internal fun rememberLyricCardStage(spec: LyricCardSpec, accent: Color, artwork: Painter?): LyricCardStage`. Composable yang memanggilnya juga wajib memasang `LyricCardStageHost(stage)` di pohon UI.
  - `internal const val CARD_WIDTH_PX = 1080`, `CARD_HEIGHT_PX = 1920`

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun fontShrinksForLongSelections() {
    assertEquals(30f, cardFontSizeSp(listOf("pendek")))
    assertTrue(cardFontSizeSp(List(4) { "x".repeat(60) }) < 30f)
    assertTrue(cardFontSizeSp(List(4) { "x".repeat(200) }) >= 18f)
}
```

Aturan: dasar 30 sp. Bila total karakter > 90, turun linear sampai minimal 18 sp pada ≥ 240 karakter. CJK dihitung ×2.

- [ ] **Step 2: Run, expect FAIL.** `./gradlew :composeApp:testDebugUnitTest --tests 'senada.share.LyricCardLayoutTest'`

- [ ] **Step 3: Implement `LyricCard`** sesuai gaya C di spec (mockup `alur-bagikan.html`/`kartu-gaya.html`): latar `#121014` dengan dua gradien radial dari `accent` (alpha .55, di 30%/20% dan 80%/70%), header sampul 40 dp + judul/artis mulai di y = 96 dp, blok lirik dimulai di y ≈ 200 dp dengan `before` (alpha .3), baris terpilih (`KaraokeText` warna putih), dan `after` (alpha .3). Footer `senada_mark` 16 dp + "Senada" + URL mono, dengan baseline paling bawah di y ≤ 548 dp. Baris tanpa `timing` (Plain) digambar penuh putih. Waktu di luar rentang baris dijaga oleh `KaraokeTiming` sendiri.

- [ ] **Step 4: Implement `LyricCardStage`.** `LyricCardStageHost` menaruh kartu di `Box(Modifier.size(0.dp))` dengan `wrapContentSize(unbounded = true)` dan `requiredSize(360.dp, 640.dp)` di bawah `CompositionLocalProvider(LocalDensity provides Density(3f))`. Kartu direkam ke `rememberGraphicsLayer()` lewat `drawWithContent { layer.record { this@drawWithContent.drawContent() } }` tanpa menggambar layer ke layar, jadi tidak terlihat. `capture(t)` mengisi `timeMs`, menunggu dua `withFrameNanos`, lalu `layer.toImageBitmap()`.

- [ ] **Step 5: Run test, PASS. Verifikasi manual** setelah Task 8: pratinjau tampil di Android.

- [ ] **Step 6: Commit** `feat(share): lyric card composable and frame stage`

---

### Task 3: Spike + encoder video iOS (gerbang fallback)

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/share/VideoEncoder.kt`, `composeApp/src/iosMain/kotlin/senada/share/VideoEncoder.ios.kt`, `composeApp/src/androidMain/kotlin/senada/share/VideoEncoder.android.kt` (sementara `null`)
- Test: `composeApp/src/iosTest/kotlin/senada/share/VideoEncoderIosTest.kt`

**Interfaces:**
- Produces:
```kotlin
internal data class AudioClip(val fileUri: String, val startMs: Long, val endMs: Long)
internal interface VideoEncoder {
    /** Membuka file keluaran; audio null = video tanpa suara. */
    suspend fun start(output: okio.Path, width: Int, height: Int, fps: Int, audio: AudioClip?)
    /** argb: width*height piksel ARGB_8888 (urutan ImageBitmap.readPixels). */
    suspend fun appendFrame(argb: IntArray, presentationUs: Long)
    suspend fun finish()
    fun cancel()
}
internal expect fun createVideoEncoder(): VideoEncoder?
```

- [ ] **Step 1: Write the failing iOS test.** `encodesOneSecondSilentVideo`: 30 bingkai warna polos 1080×1920 → `finish()` → file ada, dan `AVURLAsset` punya satu track video dengan durasi 1,0 ± 0,05 dtk. `encodesWithAudioClip`: memakai fixture m4a pendek (buat di tes dengan `AVAudioFile`/AAC 2 dtk ke direktori sementara), klip 500–1500 ms → asset punya track audio dengan durasi 1,0 ± 0,1 dtk.
- [ ] **Step 2: Run, expect FAIL.** `./gradlew :composeApp:iosSimulatorArm64Test --tests 'senada.share.VideoEncoderIosTest'`
- [ ] **Step 3: Implement `VideoEncoder.ios.kt`** dengan `AVAssetWriter` (`AVFileTypeMPEG4`), `AVAssetWriterInputPixelBufferAdaptor` (`kCVPixelFormatType_32BGRA`; ARGB little-endian berurutan byte BGRA sehingga bisa disalin langsung baris per baris sesuai `bytesPerRow`). Audio diambil lewat `AVAssetReader` dengan `timeRange` klip, keluaran passthrough (`outputSettings = null`) ke input audio writer, dan timestamp digeser ke 0.
- [ ] **Step 4: Run, PASS.**
- [ ] **Step 5: Gerbang.** Bila Step 3–4 tidak berhasil setelah upaya wajar, iOS `actual fun createVideoEncoder() = null` dan catat alasannya di header file serta di PR. Ini fallback yang disetujui pemilik: iPhone hanya gambar. Lanjutkan task berikutnya.
- [ ] **Step 6: Commit** `feat(share): iOS video encoder` (atau `chore(share): iOS cards image-only for now`)

---

### Task 4: Sumber audio klip

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/share/CardAudio.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/share/CardAudioTest.kt`

**Interfaces:**
- Consumes: `OfflineDownloads.song(track): OfflineSong?` (`audioUri`), `localFileNameOf(track)` + `LocalAudioFiles.uriFor`, `SenadaSources.streams.resolve`, `fetchOfflineFile(http, url, target, headers)`.
- Produces:
```kotlin
internal sealed interface CardAudioResult {
    data class Ready(val fileUri: String, val temporary: okio.Path?) : CardAudioResult
    data object Unavailable : CardAudioResult
}
internal class CardAudio(
    private val offlineUri: suspend (Track) -> String?,
    private val localUri: (Track) -> String?,
    private val download: suspend (Track, okio.Path) -> Unit,
    private val tempDir: okio.Path,
) { suspend fun locate(track: Track): CardAudioResult }
```
  Plus `internal fun cardAudio(context: PlatformContext, localFiles: LocalAudioFiles): CardAudio` yang menghubungkan ketergantungan nyata. Direktori sementara: `<cacheDir>/lyric-cards/`. Untuk `tempDir`, tambahkan `internal expect fun lyricCardCacheDir(context: PlatformContext): Path` di samping `StorageCache.*.kt`.

- [ ] **Step 1: Write the failing tests:** `prefersOfflineFile` (offline ada → `Ready(offline, temporary = null)`, download tidak dipanggil), `usesImportedFileForLocalTracks`, `downloadsToTempWhenNotOffline` (`temporary` berada di `tempDir`, berakhiran `.m4a`), `downloadFailureIsUnavailable` (download melempar `IOException` → `Unavailable`, dan file sebagian dihapus). Pakai `FakeFileSystem` Okio bila dipakai di tes lain proyek ini, atau direktori sementara.
- [ ] **Step 2: Run, FAIL.** `./gradlew :composeApp:testDebugUnitTest --tests 'senada.share.CardAudioTest'`
- [ ] **Step 3: Implement.** Cache ExoPlayer Android sengaja dilewati: membaca `SimpleCache` di luar pemutar rumit, dan unduhan sementara beberapa MB sudah cukup. Ini penyimpangan kecil dari spec dan disebut di PR.
- [ ] **Step 4: Run, PASS.**
- [ ] **Step 5: Commit** `feat(share): locate audio for lyric card clips`

---

### Task 5: Pengekspor (gambar, video, batal, pembersihan)

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/share/LyricCardExporter.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/share/LyricCardExporterTest.kt`

**Interfaces:**
- Consumes: `LyricCardSpec` (T1), `LyricCardStage.capture` (T2) lewat abstraksi `FrameSource`, `VideoEncoder`/`AudioClip` (T3), `CardAudio` (T4), `encodePng` (T6).
- Produces:
```kotlin
internal fun interface FrameSource { suspend fun capture(timeMs: Long): ImageBitmap }
internal sealed interface ExportResult {
    data class Done(val file: okio.Path, val mimeType: String, val audioMissing: Boolean = false) : ExportResult
    data object Failed : ExportResult
}
internal class LyricCardExporter(
    private val frames: FrameSource,
    private val encoder: () -> VideoEncoder?,
    private val audio: CardAudio,
    private val outDir: okio.Path,
    private val encodePng: (ImageBitmap) -> ByteArray,
) {
    suspend fun image(spec: LyricCardSpec): ExportResult
    suspend fun video(spec: LyricCardSpec, track: Track, withSound: Boolean, offsetMs: Int, progress: (Float) -> Unit): ExportResult
    fun clear()  // hapus semua file di outDir
}
internal const val CARD_FPS = 30
```

- [ ] **Step 1: Write failing tests** dengan `FakeEncoder` yang merekam pemanggilan dan `FrameSource` yang mengembalikan `ImageBitmap(1080, 1920)`:
  - `videoCapturesOneFramePerThirtiethSecond`: spec 2 000 ms → 60 `appendFrame`. Waktu capture pertama `clipStartMs`, langkahnya `1000/30` ms, dan `presentationUs` naik `33_333`.
  - `videoWithSoundPassesAudioRange`: `start(..., audio = AudioClip(uri, audioRange.first, audioRange.last))`.
  - `soundUnavailableFallsBackToSilent`: `CardAudio` → `Unavailable` → `audio = null` dan `Done(audioMissing = true)`.
  - `cancellationCancelsEncoderAndDeletesFile`: batalkan coroutine di tengah → `cancel()` terpanggil, tidak ada file tersisa di `outDir`, dan file audio sementara terhapus.
  - `temporaryAudioDeletedAfterSuccess`
  - `imageWritesPngAtImageTime`: capture dipanggil sekali dengan `spec.imageTimeMs()` dan `Done(mimeType = "image/png")`.
  - `progressReachesOne`
- [ ] **Step 2: Run, FAIL.** `./gradlew :composeApp:testDebugUnitTest --tests 'senada.share.LyricCardExporterTest'`
- [ ] **Step 3: Implement.** Nama file `senada-lyrics-<epochMs>.mp4|.png`. `ImageBitmap.readPixels` ke `IntArray` yang dipakai ulang. Pekerjaan encoder di `Dispatchers.Default`, capture di Main. `clear()` dipanggil saat sheet ditutup dan saat aplikasi dibuka (Task 8).
- [ ] **Step 4: Run, PASS.**
- [ ] **Step 5: Commit** `feat(share): export lyric cards as image or video`

---

### Task 6: Bagikan, simpan, PNG (per platform)

**Files:**
- Create: `commonMain/.../share/CardSharing.kt`, `androidMain/.../share/CardSharing.android.kt`, `iosMain/.../share/CardSharing.ios.kt`
- Create: `composeApp/src/androidMain/res/xml/lyric_card_paths.xml`. Modify: `composeApp/src/androidMain/AndroidManifest.xml`, dengan provider kedua berotoritas `${applicationId}.share.fileprovider` (atau tambahkan `<cache-path name="lyric-cards" path="lyric-cards/" />` ke provider updater; pilih salah satu dan jelaskan di commit).
- Modify: `iosApp/Info.plist`, dengan `NSPhotoLibraryAddUsageDescription` = "Senada menyimpan kartu lirik ke Foto."

**Interfaces:**
```kotlin
internal interface CardSharing {
    suspend fun share(file: okio.Path, mimeType: String, text: String)
    /** true bila tersimpan; false bila izin ditolak atau gagal. */
    suspend fun saveToGallery(file: okio.Path, mimeType: String): Boolean
}
@Composable internal expect fun rememberCardSharing(): CardSharing
internal expect fun encodePng(image: ImageBitmap): ByteArray
```

- [ ] **Step 1: Android.** `share` memakai `FileProvider.getUriForFile` + `Intent.ACTION_SEND` (`EXTRA_STREAM`, `EXTRA_TEXT`, `FLAG_GRANT_READ_URI_PERMISSION`, `createChooser`). `saveToGallery` lewat `MediaStore` (`Pictures/Senada` atau `Movies/Senada`, `IS_PENDING`). `encodePng` = `asAndroidBitmap().compress(PNG)`.
- [ ] **Step 2: iOS.** `share` = `UIActivityViewController(activityItems = [NSURL file, text])`, dipresentasikan dari root view controller (ikuti pola `DocumentPicker.ios.kt`). `saveToGallery` = `PHPhotoLibrary.requestAuthorizationForAccessLevel(addOnly)` lalu `performChanges` (`creationRequestForAssetFromImage/VideoAtFileURL`). `encodePng` lewat Skia: `Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)`.
- [ ] **Step 3: Tes PNG** di `commonTest` (`encodePngProducesPngSignature`: 8 byte pertama `89 50 4E 47 0D 0A 1A 0A`) bila tes dapat menjalankan `actual`. Kalau tidak, taruh di `iosTest` dan `androidUnitTest` sesuai kemampuan.
- [ ] **Step 4: Build kedua platform:** `./gradlew :composeApp:assembleDebug :composeApp:linkDebugFrameworkIosSimulatorArm64` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `feat(share): share and save lyric cards`

---

### Task 7: Encoder video Android

**Files:**
- Modify: `composeApp/src/androidMain/kotlin/senada/share/VideoEncoder.android.kt`

**Interfaces:** mengimplementasikan `VideoEncoder` dari Task 3.

- [ ] **Step 1: Implement.** `MediaCodec` `video/avc` 1080×1920, 30 fps, bitrate 8 Mbps, I-frame 1 dtk, input `COLOR_FormatSurface`. Tiap bingkai: `IntArray` → `Bitmap.setPixels` (bitmap dipakai ulang) → `surface.lockHardwareCanvas()` → `drawBitmap` → `unlockCanvasAndPost`. Lalu drain encoder ke `MediaMuxer` (MPEG_4). Untuk audio, `MediaExtractor` (`setDataSource(context, Uri)`) memilih track `audio/*` dan `seekTo(startMs*1000, SEEK_TO_PREVIOUS_SYNC)`. Sampel disalin sampai `endMs` dengan `presentationTimeUs − startUs` (buang yang < 0). Track audio ditambahkan ke muxer sebelum `start()`, dan sampel audio ditulis setelah semua video. `cancel()` melepas codec/muxer dan menghapus file. `createVideoEncoder()` mengembalikan instance yang butuh `Context`: ambil dari application context global yang sudah dipakai proyek (lihat `MainActivity.kt`/`AndroidPlayback.kt`). Kalau tidak ada, ubah signature `expect` menjadi `createVideoEncoder(context: PlatformContext)` dan sesuaikan Task 3/5.
- [ ] **Step 2: Build.** `./gradlew :composeApp:assembleDebug`
- [ ] **Step 3: Verifikasi di emulator/perangkat** (setelah Task 8): buat video 2 baris dengan dan tanpa suara, lalu `adb pull` dan periksa dengan `ffprobe`: video h264 1080×1920 30 fps, audio aac (bila suara), durasi sesuai `durationMs` ± 100 ms.
- [ ] **Step 4: Commit** `feat(share): Android video encoder`

---

### Task 8: Mode pilih dan sheet pratinjau

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/lyrics/LyricsPanel.kt` (`SyncedLyrics` + cabang `Plain`)
- Create: `composeApp/src/commonMain/kotlin/senada/share/LyricCardSheet.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/NowPlayingScreen.kt` (kedua pemanggilan `LyricsPanel`), `composeApp/src/commonMain/kotlin/senada/app/SenadaApp.kt` (`LyricCardExporter.clear()` saat start)
- Modify: `composeApp/src/commonMain/composeResources/values/strings.xml`, `values-id/strings.xml`
- Test: `composeApp/src/commonTest/kotlin/senada/share/LyricCardSheetStateTest.kt`

**Interfaces:**
- Consumes: semua task sebelumnya.
- Produces: `LyricsPanel(..., onShareLines: ((LineSelection) -> Unit)? = null)`; `@Composable internal fun LyricCardSheet(track: Track, document: LyricsDocument, selection: LineSelection, offsetMs: Int, localFiles: LocalAudioFiles, onDismiss: () -> Unit)`; `internal enum class CardFormat { Image, Video }`; `internal fun availableFormats(spec: LyricCardSpec, videoSupported: Boolean): List<CardFormat>`.

- [ ] **Step 1: Failing test** `availableFormats`: Synced + encoder → `[Image, Video]`. Plain → `[Image]`. Synced tanpa encoder (iOS fallback) → `[Image]`.
- [ ] **Step 2: Run, FAIL**, lalu implementasikan `availableFormats`, dan Run, PASS.
- [ ] **Step 3: Mode pilih.** `combinedClickable(onLongClick = …)` pada baris (Synced dan Plain) memulai `startSelection`. Selama ada pilihan, ketukan memanggil `tap` (bukan seek), baris terpilih diberi latar `accent` alpha .18 + garis kiri 3 dp, dan auto-scroll mengikuti lagu dijeda. `PlatformBackHandler` menutup pilihan. Bilah bawah berisi "N baris dipilih · X dtk" (dari `spec.durationMs`, `X` dibulatkan) dan tombol Bagikan. Bila `durationMs` mencapai `MAX_CLIP_MS`, tampilkan "dipotong 15 dtk". Instrumental/Unavailable: tidak ada tekan lama. Tanpa `onShareLines`, perilaku lama tidak berubah.
- [ ] **Step 4: Sheet.** Segmented Gambar | Video (hanya `availableFormats`). Pratinjau `LyricCard` diskalakan agar muat. Untuk video, `timeMs` dianimasikan berulang dari `clipStartMs` ke `clipEndMs` dengan `withFrameNanos`, tanpa suara. Saklar Suara lagu (hanya Video, bawaan menyala). Tombol **Bagikan** dan **Simpan**. Saat membuat: progres + Batal, dan sheet tidak bisa ditutup tanpa membatalkan. `audioMissing` → snackbar/teks "Suara lagu tidak bisa diambil, video dibuat tanpa suara." Saat sheet ditutup → `exporter.clear()`. Warna aksen diambil lewat `loadArtworkAccent`, dengan fallback `SenadaTokens.AccentDark`.
- [ ] **Step 5: String** (en/id) untuk semua label di atas, ditambah `lyric_card_share_text` (teks bagikan dari Global Constraints).
- [ ] **Step 6: Run semua tes.** `./gradlew :composeApp:testDebugUnitTest :composeApp:iosSimulatorArm64Test` → PASS.
- [ ] **Step 7: Verifikasi manual Android** (emulator atau perangkat): pilih 1 dan 4 baris, lagu berlirik per kata dan per baris, Plain, offline, lagu impor. Bagikan ke aplikasi chat (teks ikut terkirim), simpan ke galeri, batal di tengah, lagu tetap berputar tanpa jeda. Lakukan juga di iPhone (lewat CI `ios-device.yml`/AltStore) bila tersedia, dan catat di PR mana yang belum diuji.
- [ ] **Step 8: Commit** `feat(share): pick lyric lines and share them as a card`

---

### Task 9: README, rilis APK bernama tetap, deskripsi repo

**Files:**
- Modify: `README.md`, `docs/setup.md` (bagian baru `## Rilis`), `composeApp/src/commonMain/kotlin/senada/updater/UpdateReleaseSelector.kt:96-102`
- Test: `composeApp/src/commonTest/kotlin/senada/updater/` (file tes selector yang sudah ada)

Catatan: rilis dibuat manual (workflow `android-release.yml` hanya mengunggah artefak). Karena itu, "unggah salinan bernama tetap" menjadi langkah rilis yang terdokumentasi, bukan langkah CI.

- [ ] **Step 1: Failing test** `primaryApkPrefersVersionedNameWhenFixedCopyExists`: aset `[Senada-Android.apk, Senada-Android-1.2.0.apk, Senada-Android-1.1.1-to-1.2.0.delta, senada-android-delta.json]` → terpilih `Senada-Android-1.2.0.apk`, apa pun urutannya. Tambahkan `fixedCopyAloneStillSelected` (hanya `Senada-Android.apk` → terpilih).
- [ ] **Step 2: Run, FAIL**, lalu ubah selector agar mengutamakan APK yang namanya memuat versi (`\d+\.\d+\.\d+`), lalu Run, PASS.
- [ ] **Step 3: README.** Tepat di bawah judul dan kalimat pembuka, tambahkan `## Pasang Senada` dalam bahasa awam. Android: tautan `https://github.com/Zeeynrs/Senada-Mobile/releases/latest/download/Senada-Android.apk`, 3 langkah (unduh, izinkan "Instal aplikasi tak dikenal", buka). iPhone: AltStore/SideStore, dengan jujur menyebut butuh komputer dan penandatanganan ulang tiap 7 hari, plus tautan ke panduan yang ada. Tambahkan satu kalimat bahwa file `.delta`/`.json` di halaman rilis untuk pembaruan dalam aplikasi dan tidak perlu diunduh. Bagian "Memasang untuk pengujian" tetap ada di bawahnya.
- [ ] **Step 4: `docs/setup.md` `## Rilis`.** Daftar aset rilis, termasuk `Senada-Android.apk` (salinan identik APK bervesi), dan perintahnya: `cp Senada-Android-X.Y.Z.apk Senada-Android.apk && gh release upload vX.Y.Z Senada-Android.apk`.
- [ ] **Step 5: Commit** `docs: install guide for newcomers and fixed-name APK release asset`
- [ ] **Step 6 (pemilik, keluar ke GitHub; minta persetujuan dulu):** `gh repo edit Zeeynrs/Senada-Mobile --description "Aplikasi musik gratis untuk Android dan iPhone: YouTube Music, lirik karaoke, tanpa akun dan iklan."` dan unggah `Senada-Android.apk` ke rilis terbaru agar tautan README langsung berfungsi.
