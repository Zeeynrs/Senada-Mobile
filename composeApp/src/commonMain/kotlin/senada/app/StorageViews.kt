package senada.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsInfoRow
import senada.app.settings.SettingsPillButton
import senada.library.LibraryRepository
import senada.local.ImportedAudioStorage
import senada.local.ImportedAudioSummary
import senada.local.deleteUnusedImportedAudio
import senada.local.importedAudioLock
import senada.local.summarizeImportedAudio
import senada.platform.importedAudioStorage
import senada.playback.PlaybackController
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_delete
import senada.resources.settings_group_cache
import senada.resources.settings_group_imported_audio
import senada.resources.storage_audio_cache_size
import senada.resources.storage_clear_cache
import senada.resources.storage_clear_cache_done
import senada.resources.storage_clear_cache_failed
import senada.resources.storage_clearing
import senada.resources.storage_cover_cache_calculating
import senada.resources.storage_cover_cache_size
import senada.resources.storage_cover_cache_unavailable
import senada.resources.storage_delete_unused
import senada.resources.storage_delete_unused_failed
import senada.resources.storage_delete_unused_message
import senada.resources.storage_delete_unused_none
import senada.resources.storage_delete_unused_title
import senada.resources.storage_file_count
import senada.resources.storage_imported_calculating
import senada.resources.storage_imported_title
import senada.resources.storage_imported_unavailable
import senada.resources.storage_unused_deleted

internal const val ARTWORK_CACHE_DIRECTORY = "coil3_disk_cache"

internal expect fun artworkCacheDirectory(context: PlatformContext): Path

/** Ukuran cache audio stream dalam byte, atau null bila platform ini tidak menyimpannya. Dipanggil di luar main thread. */
internal expect fun audioCacheBytes(context: PlatformContext): Long?

internal expect fun clearAudioCache(context: PlatformContext)

private val storageCacheLock = Mutex()
private val StorageStatusColor = Color.White.copy(alpha = 0.75f)

@Composable
internal fun StorageSection(playback: PlaybackController, library: LibraryRepository) {
    val context = LocalPlatformContext.current
    val importedAudio = remember(context) { importedAudioStorage(context) }
    Column(modifier = Modifier.fillMaxWidth()) {
        StorageCacheGroup(context = context)
        ImportedAudioStorageGroup(storage = importedAudio, playback = playback, library = library)
    }
}

@Composable
private fun StorageCacheGroup(context: PlatformContext) {
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val scope = rememberCoroutineScope()
    var cacheSize by remember(imageLoader) { mutableStateOf<Long?>(null) }
    var audioCacheSize by remember(context) { mutableStateOf<Long?>(null) }
    var readingSize by remember(imageLoader) { mutableStateOf(true) }
    var clearing by remember(imageLoader) { mutableStateOf(false) }
    var clearMessage by remember(imageLoader) { mutableStateOf<UiText?>(null) }
    val language = LocalAppLanguage.current

    LaunchedEffect(imageLoader) {
        cacheSize = imageLoader.readArtworkCacheSize()
        audioCacheSize = readAudioCacheSize(context)
        readingSize = false
    }

    val coverTitle = appString(Res.string.storage_cover_cache_size, "").substringBefore(':').trim()
    val audioTitle = appString(Res.string.storage_audio_cache_size, "").substringBefore(':').trim()

    SettingsGroup(label = appString(Res.string.settings_group_cache)) {
        CacheSizeRows(coverTitle, audioTitle, cacheSize, audioCacheSize, readingSize)
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            SettingsPillButton(
                text = if (clearing) appString(Res.string.storage_clearing) else appString(Res.string.storage_clear_cache),
                enabled = !readingSize && !clearing,
                onClick = {
                    clearing = true
                    clearMessage = null
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        val failed = clearAllCaches(imageLoader, context)
                        cacheSize = imageLoader.readArtworkCacheSize()
                        audioCacheSize = readAudioCacheSize(context)
                        clearMessage = UiText.Resource(
                            if (failed) Res.string.storage_clear_cache_failed else Res.string.storage_clear_cache_done,
                        )
                        clearing = false
                    }
                },
            )
        }
        clearMessage?.let { StorageStatusRow(it.resolve(language)) }
    }
}

@Composable
private fun CacheSizeRows(
    coverTitle: String,
    audioTitle: String,
    cacheSize: Long?,
    audioCacheSize: Long?,
    readingSize: Boolean,
) {
    if (cacheSize != null) {
        SettingsInfoRow(title = coverTitle, value = formatSize(cacheSize))
    } else {
        val status = if (readingSize) {
            appString(Res.string.storage_cover_cache_calculating)
        } else {
            appString(Res.string.storage_cover_cache_unavailable)
        }
        SettingsInfoRow(title = coverTitle, description = status)
    }
    audioCacheSize?.let { bytes ->
        SettingsInfoRow(title = audioTitle, value = formatSize(bytes))
    }
}

private suspend fun clearAllCaches(imageLoader: ImageLoader, context: PlatformContext): Boolean {
    return try {
        // Penghapusan yang sudah dimulai tetap selesai saat pengguna pindah tab.
        withContext(NonCancellable) {
            storageCacheLock.withLock {
                SenadaSources.lyrics.clearCache()
                withContext(Dispatchers.IO) {
                    imageLoader.memoryCache?.clear()
                    imageLoader.diskCache?.clear()
                    clearAudioCache(context)
                }
            }
        }
        false
    } catch (_: IOException) {
        true
    }
}

@Composable
private fun ImportedAudioStorageGroup(
    storage: ImportedAudioStorage,
    playback: PlaybackController,
    library: LibraryRepository,
) {
    val scope = rememberCoroutineScope()
    var summary by remember(storage) { mutableStateOf<ImportedAudioSummary?>(null) }
    var reading by remember(storage) { mutableStateOf(true) }
    var confirmingDelete by remember(storage) { mutableStateOf(false) }
    var deleting by remember(storage) { mutableStateOf(false) }
    var deleteMessage by remember(storage) { mutableStateOf<String?>(null) }
    var deletedUnusedCount by remember(storage) { mutableStateOf<Int?>(null) }
    val language = LocalAppLanguage.current

    LaunchedEffect(storage) {
        summary = storage.readImportedAudioSummary()
        reading = false
    }

    val displayedDeleteMessage = deletedUnusedCount?.let { appPlural(Res.plurals.storage_unused_deleted, it, it) }
        ?: deleteMessage

    SettingsGroup(label = appString(Res.string.settings_group_imported_audio)) {
        ImportedAudioSizeRow(summary = summary, reading = reading)
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            SettingsPillButton(
                text = if (deleting) appString(Res.string.storage_clearing) else appString(Res.string.storage_delete_unused),
                enabled = !reading && !deleting,
                onClick = { confirmingDelete = true },
            )
        }
        displayedDeleteMessage?.let { StorageStatusRow(it) }
    }

    if (confirmingDelete) {
        DeleteUnusedDialog(
            onConfirm = {
                confirmingDelete = false
                deleting = true
                deleteMessage = null
                deletedUnusedCount = null
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    val outcome = runDeleteUnused(storage, playback, library, language)
                    summary = outcome.summary
                    deleteMessage = outcome.message
                    deletedUnusedCount = outcome.deletedCount
                    deleting = false
                }
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

private data class DeleteUnusedOutcome(
    val summary: ImportedAudioSummary?,
    val message: String? = null,
    val deletedCount: Int? = null,
)

private suspend fun runDeleteUnused(
    storage: ImportedAudioStorage,
    playback: PlaybackController,
    library: LibraryRepository,
    language: AppLanguage,
): DeleteUnusedOutcome {
    return try {
        withContext(NonCancellable) {
            val result = deleteUnusedImportedAudio(
                storage = storage,
                library = library,
                queueTracks = { playback.state.value.queue.entries.map { it.track } },
            )
            when {
                result.failedCount > 0 ->
                    DeleteUnusedOutcome(result.summary, message = UiText.Resource(Res.string.storage_delete_unused_failed).resolve(language))
                result.unusedCount == 0 ->
                    DeleteUnusedOutcome(result.summary, message = UiText.Resource(Res.string.storage_delete_unused_none).resolve(language))
                else ->
                    DeleteUnusedOutcome(result.summary, deletedCount = result.unusedCount)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        DeleteUnusedOutcome(
            summary = storage.readImportedAudioSummary(),
            message = UiText.Resource(Res.string.storage_delete_unused_failed).resolve(language),
        )
    }
}

@Composable
private fun ImportedAudioSizeRow(summary: ImportedAudioSummary?, reading: Boolean) {
    if (summary != null) {
        SettingsInfoRow(
            title = appString(Res.string.storage_imported_title),
            value = formatSize(summary.sizeBytes),
            description = appPlural(Res.plurals.storage_file_count, summary.count, summary.count),
        )
    } else {
        val status = if (reading) {
            appString(Res.string.storage_imported_calculating)
        } else {
            appString(Res.string.storage_imported_unavailable)
        }
        SettingsInfoRow(title = appString(Res.string.storage_imported_title), description = status)
    }
}

@Composable
private fun StorageStatusRow(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = StorageStatusColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun DeleteUnusedDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(Res.string.storage_delete_unused_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Text(
                appString(Res.string.storage_delete_unused_message),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.minTouchTarget()) {
                Text(appString(Res.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minTouchTarget()) {
                Text(appString(Res.string.action_cancel))
            }
        },
    )
}

private suspend fun ImportedAudioStorage.readImportedAudioSummary(): ImportedAudioSummary? =
    importedAudioLock.withLock {
        withContext(Dispatchers.IO) {
            try {
                summarizeImportedAudio(listFiles())
            } catch (_: IOException) {
                null
            }
        }
    }

private suspend fun readAudioCacheSize(context: PlatformContext): Long? = withContext(Dispatchers.IO) {
    try {
        audioCacheBytes(context)
    } catch (_: IllegalStateException) {
        // Cache yang gagal dibuka tidak perlu ditampilkan; pemutaran tetap memakai jaringan.
        null
    }
}

private suspend fun ImageLoader.readArtworkCacheSize(): Long? = storageCacheLock.withLock {
    withContext(Dispatchers.IO) {
        try {
            diskCache?.size ?: 0L
        } catch (_: IOException) {
            null
        }
    }
}
