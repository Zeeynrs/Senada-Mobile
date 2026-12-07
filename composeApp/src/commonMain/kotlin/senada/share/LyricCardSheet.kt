package senada.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.PlatformContext
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import senada.app.SenadaFilterPill
import senada.app.SenadaSwitch
import senada.app.appString
import senada.app.artworkRequest
import senada.app.loadArtworkAccent
import senada.app.minTouchTarget
import senada.app.offlineDownloads
import senada.app.rememberOfflineArtwork
import senada.app.theme.SenadaPalette
import senada.local.LocalAudioFiles
import senada.lyrics.LyricsDocument
import senada.model.Track
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_save
import senada.resources.lyric_card_audio_missing
import senada.resources.lyric_card_export_failed
import senada.resources.lyric_card_format_image
import senada.resources.lyric_card_format_video
import senada.resources.lyric_card_making_image
import senada.resources.lyric_card_making_video
import senada.resources.lyric_card_preview_a11y
import senada.resources.lyric_card_save_failed
import senada.resources.lyric_card_saved
import senada.resources.lyric_card_share
import senada.resources.lyric_card_share_text
import senada.resources.lyric_card_song_audio
import senada.resources.lyric_card_title

/** Bentuk kartu lirik yang bisa dibagikan. */
internal enum class CardFormat { Image, Video }

/**
 * Bentuk kartu yang ditawarkan untuk [spec]. Gambar selalu ada. Video hanya untuk lirik sinkron, dan hanya bila
 * platform punya encoder ([videoSupported] false, misalnya fallback iOS, menyembunyikannya).
 */
internal fun availableFormats(spec: LyricCardSpec, videoSupported: Boolean): List<CardFormat> =
    if (spec.videoAvailable && videoSupported) listOf(CardFormat.Image, CardFormat.Video) else listOf(CardFormat.Image)

/** Tinggi pratinjau kartu terbesar di sheet. */
private val PREVIEW_MAX_HEIGHT = 380.dp

/** Ukuran sampul yang dimuat untuk kartu (40 dp × kepadatan panggung 3, dengan cadangan). */
private const val CARD_ARTWORK_LOAD_PX = 240

/** Pilihan ekspor; file hasil ekspor sebelumnya dipakai ulang bila pilihan sama (misalnya Bagikan lalu Simpan). */
private data class ExportKey(val format: CardFormat, val withSound: Boolean)

/** Ekspor yang sedang berjalan; [progress] null berarti belum bisa diukur (misalnya sedang mengunduh suara). */
private data class CardWork(val format: CardFormat, val progress: Float?)

private enum class CardNotice { Saved, SaveFailed, ExportFailed }

/**
 * Sheet pratinjau kartu lirik untuk [selection] pada [document].
 *
 * Menawarkan Gambar | Video ([availableFormats]), pratinjau kartu yang untuk video dianimasikan berulang tanpa suara,
 * saklar Suara lagu (bawaan menyala), serta Bagikan dan Simpan. File kartu baru dibuat saat Bagikan atau Simpan
 * diketuk; selama dibuat, sheet menampilkan progres dan Batal, dan tidak bisa ditutup tanpa membatalkan. Pemutaran
 * lagu tidak disentuh sama sekali. File kartu yang sudah jadi dihapus saat aplikasi dibuka berikutnya, bukan saat
 * sheet ditutup, karena aplikasi penerima share mungkin masih membacanya.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricCardSheet(
    track: Track,
    document: LyricsDocument,
    selection: LineSelection,
    offsetMs: Int,
    localFiles: LocalAudioFiles,
    onDismiss: () -> Unit,
) {
    val spec = remember(track, document, selection) { lyricCardSpec(track, document, selection) }
    if (spec == null) {
        // Lirik berganti (misalnya sumber lain dipilih) sehingga pilihan tidak lagi berlaku.
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val scope = rememberCoroutineScope()
    var work by remember { mutableStateOf<CardWork?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val busy by rememberUpdatedState(work != null)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // Selama kartu dibuat, sheet hanya bisa ditutup lewat Batal.
        confirmValueChange = { it != SheetValue.Hidden || !busy },
    )
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
    ) {
        LyricCardSheetContent(
            track, spec, offsetMs, localFiles,
            work = work,
            onWork = { work = it },
            job = job,
            onLaunch = { block -> job = scope.launch { block() } },
            onCancel = {
                job?.cancel()
                work = null
            },
        )
    }
}

@Composable
private fun LyricCardSheetContent(
    track: Track,
    spec: LyricCardSpec,
    offsetMs: Int,
    localFiles: LocalAudioFiles,
    work: CardWork?,
    onWork: (CardWork?) -> Unit,
    job: Job?,
    onLaunch: (suspend () -> Unit) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val downloads = remember(context) { offlineDownloads(context) }
    val artworkUrl = rememberOfflineArtwork(track.id, downloads) ?: spec.artworkUrl
    val artwork = rememberCardArtwork(context, artworkUrl)
    val loadedAccent by produceState<Color?>(null, artworkUrl) {
        value = artworkUrl?.let { loadArtworkAccent(context, it) }
    }
    val accent = loadedAccent ?: SenadaPalette.AccentDark
    val videoSupported by produceState(false) {
        value = withContext(Dispatchers.Default) { createVideoEncoder() != null }
    }
    val formats = availableFormats(spec, videoSupported)
    var chosenFormat by remember { mutableStateOf(CardFormat.Image) }
    val format = chosenFormat.takeIf { it in formats } ?: formats.first()
    var withSound by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf<CardNotice?>(null) }
    var lastExport by remember { mutableStateOf<Pair<ExportKey, ExportResult.Done>?>(null) }
    val key = ExportKey(format, withSound = format == CardFormat.Video && withSound)

    // Panggung tersembunyi tempat bingkai ekspor digambar; harus terpasang selama ekspor.
    val stage = rememberLyricCardStage(spec, accent, artwork)
    LyricCardStageHost(stage)
    val sharing = rememberCardSharing()
    val exporter = remember(stage, context, localFiles) {
        LyricCardExporter(
            frames = FrameSource { timeMs -> stage.capture(timeMs) },
            encoder = ::createVideoEncoder,
            audio = cardAudio(context, localFiles),
            outDir = lyricCardCacheDir(context),
            encodePng = ::encodePng,
        )
    }
    val currentJob by rememberUpdatedState(job)
    DisposableEffect(exporter) {
        onDispose {
            // Ekspor yang belum selesai dibatalkan (pengekspor menghapus file setengah jadi). File yang sudah jadi
            // dibiarkan: aplikasi penerima share mungkin masih membacanya setelah sheet ditutup. Sisanya dihapus
            // saat aplikasi dibuka berikutnya (clearLyricCardCacheOnStart).
            currentJob?.cancel()
        }
    }

    val shareText = appString(Res.string.lyric_card_share_text)
    fun export(share: Boolean) {
        if (work != null || job?.isActive == true) return
        val requested = key
        notice = null
        onLaunch {
            val reusable = lastExport?.takeIf { it.first == requested && FileSystem.SYSTEM.exists(it.second.file) }
            val done = reusable?.second ?: run {
                onWork(CardWork(requested.format, progress = null))
                val result = try {
                    when (requested.format) {
                        CardFormat.Image -> exporter.image(spec)
                        CardFormat.Video -> exporter.video(spec, track, requested.withSound, offsetMs) { progress ->
                            onWork(CardWork(CardFormat.Video, progress.takeIf { it > 0f }))
                        }
                    }
                } finally {
                    onWork(null)
                }
                (result as? ExportResult.Done)?.also { lastExport = requested to it }
            }
            if (done == null) {
                notice = CardNotice.ExportFailed
            } else if (share) {
                sharing.share(done.file, done.mimeType, shareText)
            } else {
                notice = if (sharing.saveToGallery(done.file, done.mimeType)) CardNotice.Saved else CardNotice.SaveFailed
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = appString(Res.string.lyric_card_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        if (formats.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in formats) {
                    SenadaFilterPill(
                        label = appString(
                            if (option == CardFormat.Image) Res.string.lyric_card_format_image else Res.string.lyric_card_format_video,
                        ),
                        selected = option == format,
                        enabled = work == null,
                        onClick = {
                            chosenFormat = option
                            notice = null
                        },
                    )
                }
            }
        }
        CardPreview(spec, accent, artwork, animate = format == CardFormat.Video && work == null)
        if (format == CardFormat.Video) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    appString(Res.string.lyric_card_song_audio),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                SenadaSwitch(withSound, onCheckedChange = { withSound = it }, enabled = work == null)
            }
        }
        if (work != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    appString(
                        if (work.format == CardFormat.Video) Res.string.lyric_card_making_video else Res.string.lyric_card_making_image,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                val progress = work.progress
                if (progress == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().minTouchTarget()) {
                    Text(appString(Res.string.action_cancel))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { export(share = false) }, modifier = Modifier.weight(1f).minTouchTarget()) {
                    Text(appString(Res.string.action_save))
                }
                Button(onClick = { export(share = true) }, modifier = Modifier.weight(1f).minTouchTarget()) {
                    Text(appString(Res.string.lyric_card_share))
                }
            }
        }
        val audioMissing = lastExport?.takeIf { it.first == key }?.second?.audioMissing == true
        val messages = listOfNotNull(
            Res.string.lyric_card_audio_missing.takeIf { audioMissing },
            when (notice) {
                CardNotice.Saved -> Res.string.lyric_card_saved
                CardNotice.SaveFailed -> Res.string.lyric_card_save_failed
                CardNotice.ExportFailed -> Res.string.lyric_card_export_failed
                null -> null
            },
        )
        for (message in messages) {
            Text(
                appString(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * Pratinjau [LyricCard] yang diskalakan agar muat di sheet. Kartu selalu berukuran 360×640 dp, jadi kotak
 * pratinjau yang lebih kecil menyusutkannya dengan `graphicsLayer` dari tengah. Untuk video ([animate]), waktu kartu
 * berputar berulang sepanjang klip mengikuti jam bingkai, tanpa suara; selain itu sorotan berhenti di waktu gambar.
 */
@Composable
private fun CardPreview(spec: LyricCardSpec, accent: Color, artwork: Painter?, animate: Boolean) {
    val timeMs = remember { mutableLongStateOf(spec.imageTimeMs()) }
    LaunchedEffect(spec, animate) {
        if (!animate || spec.durationMs <= 0) {
            timeMs.longValue = spec.imageTimeMs()
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeMs.longValue = spec.clipStartMs + ((now - startNanos) / 1_000_000L) % spec.durationMs
            }
        }
    }
    val description = appString(Res.string.lyric_card_preview_a11y)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val height = min(PREVIEW_MAX_HEIGHT, maxWidth * CARD_HEIGHT_DP / CARD_WIDTH_DP)
        val width = height * CARD_WIDTH_DP / CARD_HEIGHT_DP
        val scale = height / CARD_HEIGHT_DP.dp
        Box(
            Modifier
                .size(width, height)
                .clip(RoundedCornerShape(16.dp))
                .clearAndSetSemantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            LyricCard(
                spec, accent, artwork, timeMs,
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
    }
}

/** Sampul kartu sebagai `Painter`, atau null selama belum termuat atau bila gagal (kartu memakai kotak aksen). */
@Composable
private fun rememberCardArtwork(context: PlatformContext, url: String?): Painter? {
    val request = remember(context, url) {
        url?.let { artworkRequest(context).data(it).size(CARD_ARTWORK_LOAD_PX).build() }
    }
    val painter = rememberAsyncImagePainter(request)
    val state by painter.state.collectAsState()
    return painter.takeIf { url != null && state is AsyncImagePainter.State.Success }
}

private var lyricCardCacheCleared = false

/**
 * Menghapus sisa file kartu lirik (gambar, video, audio sementara) dari sesi sebelumnya. Dipanggil saat aplikasi
 * dibuka; hanya sekali per proses agar tidak mengenai file yang sedang dibagikan bila layar dibuat ulang.
 */
internal suspend fun clearLyricCardCacheOnStart(context: PlatformContext) {
    if (lyricCardCacheCleared) return
    lyricCardCacheCleared = true
    withContext(Dispatchers.IO) {
        val dir = lyricCardCacheDir(context)
        val children = runCatching { FileSystem.SYSTEM.listOrNull(dir) }.getOrNull() ?: return@withContext
        children.forEach { child -> runCatching { FileSystem.SYSTEM.deleteRecursively(child, mustExist = false) } }
    }
}
