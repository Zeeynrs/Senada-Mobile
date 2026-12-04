package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import senada.app.shell.SenadaIcons
import senada.download.DownloadManager
import senada.download.DownloadProgress
import senada.download.SenadaDownloads
import senada.library.DownloadSummary
import senada.library.LibraryRepository
import senada.library.downloadSummary
import senada.model.Track

private val noProgress: StateFlow<Map<String, DownloadProgress>> = MutableStateFlow(emptyMap())
private val noDownloads: StateFlow<Set<String>> = MutableStateFlow(emptySet())

@Composable
private fun DownloadManager?.progressState() = (this?.progress ?: noProgress).collectAsState()

@Composable
private fun DownloadManager?.downloadedState() = (this?.downloadedIds ?: noDownloads).collectAsState()

/** Unduh, batalkan, atau hapus unduhan satu lagu dari menu ⋯. */
@Composable
internal fun ColumnScope.DownloadMenuItem(track: Track, actions: LibraryActions, close: () -> Unit) {
    val manager = actions.downloads ?: return
    if (!manager.canDownload(track)) return
    val downloaded by manager.downloadedState()
    val progress by manager.progressState()
    val state = progress[track.id]
    val (label, action) = when {
        track.id in downloaded -> "Hapus unduhan" to { actions.deleteDownload(track) }
        state is DownloadProgress.Waiting || state is DownloadProgress.Running ->
            "Batalkan unduhan" to { manager.cancel(track.id) }
        state is DownloadProgress.Failed -> "Coba unduh lagi" to { actions.download(listOf(track)) }
        else -> "Unduh" to { actions.download(listOf(track)) }
    }
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            close()
            action()
        },
        modifier = Modifier.minTouchTarget(),
    )
}

/** Penanda kecil di baris lagu: sudah diunduh, sedang diunduh, atau gagal. */
@Composable
internal fun DownloadBadge(track: Track) {
    val manager = SenadaDownloads.manager ?: return
    val downloaded by manager.downloadedState()
    val progress by manager.progressState()
    val colors = MaterialTheme.colorScheme
    when (val state = progress[track.id]) {
        is DownloadProgress.Running -> {
            val fraction = state.fraction
            if (fraction == null) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
            } else {
                CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
            }
        }
        DownloadProgress.Waiting -> Icon(SenadaIcons.Download, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant)
        is DownloadProgress.Failed -> Icon(SenadaIcons.Download, null, Modifier.size(13.dp), tint = colors.error)
        null -> if (track.id in downloaded) {
            Icon(SenadaIcons.Downloaded, null, Modifier.size(13.dp), tint = colors.primary)
        }
    }
}

/** Status unduhan untuk pembaca layar, digabung ke label baris lagu. */
@Composable
internal fun downloadAccessibilityLabel(track: Track): String? {
    val manager = SenadaDownloads.manager ?: return null
    val downloaded by manager.downloadedState()
    val progress by manager.progressState()
    return when (progress[track.id]) {
        is DownloadProgress.Running -> "Sedang diunduh"
        DownloadProgress.Waiting -> "Menunggu diunduh"
        is DownloadProgress.Failed -> "Unduhan gagal"
        null -> "Diunduh".takeIf { track.id in downloaded }
    }
}

/**
 * Tombol "Unduh semua" untuk halaman playlist, album, dan favorit. Bila [tracks] baru sebagian dari daftar
 * (halaman pertama), [complete] false dan [onDownloadAll] mengunduh seluruh daftar.
 */
@Composable
internal fun DownloadAllButton(
    tracks: List<Track>,
    actions: LibraryActions,
    complete: Boolean = true,
    onDownloadAll: (() -> Unit)? = null,
) {
    val manager = actions.downloads ?: return
    val downloaded by manager.downloadedState()
    val progress by manager.progressState()
    val candidates = tracks.filter(manager::canDownload)
    if (candidates.isEmpty()) return
    val missing = candidates.filter { it.id !in downloaded }
    val active = progress.values.count { it is DownloadProgress.Running || it == DownloadProgress.Waiting }
    val label = when {
        active > 0 -> "Mengunduh… ($active tersisa)"
        missing.isEmpty() && complete -> "Semua lagu sudah diunduh"
        !complete -> "Unduh semua"
        else -> "Unduh semua (${missing.size} lagu)"
    }
    OutlinedButton(
        onClick = { onDownloadAll?.invoke() ?: actions.download(missing) },
        enabled = (missing.isNotEmpty() || !complete) && active == 0,
        shape = CircleShape,
        modifier = Modifier.minTouchTarget(),
    ) {
        Icon(SenadaIcons.Download, null, Modifier.size(18.dp))
        Text(label, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 8.dp))
    }
}

/** Isi chip Library › Unduhan. */
internal fun LazyListScope.downloadsTab(library: LibraryState, actions: LibraryActions) {
    item(key = "library-downloads") {
        val tracks by remember(actions) { actions.downloadedTracks() }.collectAsState(emptyList())
        val meta = remember(tracks) { collectionMeta(trackCount = tracks.size, totalDurationMs = sumKnownDurationMs(tracks)) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CompactCollectionHeader(title = "Unduhan", meta = meta) {
                CollectionPlayButtons(
                    title = "Unduhan",
                    canPlay = tracks.isNotEmpty(),
                    onPlay = { actions.playDownloads(tracks) },
                    onShuffle = { actions.shuffleDownloads(tracks) },
                )
            }
            if (tracks.isEmpty()) {
                Text(
                    "Belum ada lagu yang diunduh. Pilih Unduh di menu ⋯ sebuah lagu, atau Unduh semua di halaman " +
                        "playlist, agar bisa didengar tanpa internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                for ((index, track) in tracks.withIndex()) {
                    TrackRow(
                        track = track,
                        favorite = track.id in library.favoriteIds,
                        onClick = { actions.playDownloads(tracks, startIndex = index) },
                    ) {
                        TrackMenu(track, library, actions)
                    }
                }
            }
        }
    }
}

/** Bagian unduhan di kartu Penyimpanan: jumlah, ukuran, dan hapus semua. */
@Composable
internal fun DownloadStorageControls(library: LibraryRepository) {
    val manager = SenadaDownloads.manager ?: return
    val summary by remember(library) { library.downloadSummary() }.collectAsState(null as DownloadSummary?)
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Text(
        summary?.let { "Unduhan: ${it.count} lagu, ${formatSize(it.sizeBytes)}" } ?: "Menghitung ukuran unduhan…",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        enabled = (summary?.count ?: 0) > 0 && !deleting,
        shape = CircleShape,
        modifier = Modifier.minTouchTarget(),
        onClick = { confirming = true },
    ) { Text(if (deleting) "Menghapus…" else "Hapus semua unduhan") }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Hapus semua unduhan?", modifier = Modifier.semantics { heading() }) },
            text = {
                Text("Lagu tetap ada di favorit, playlist, dan riwayat, tetapi butuh internet untuk diputar lagi.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        deleting = true
                        scope.launch {
                            runCatching { manager.deleteAll() }
                            deleting = false
                        }
                    },
                    modifier = Modifier.minTouchTarget(),
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }, modifier = Modifier.minTouchTarget()) { Text("Batal") }
            },
        )
    }
}
