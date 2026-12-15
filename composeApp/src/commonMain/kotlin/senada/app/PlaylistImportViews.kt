package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import senada.app.shell.SenadaIcons
import senada.catalog.CatalogException
import senada.catalog.PlaylistImportException
import senada.catalog.PlaylistLink
import senada.catalog.PlaylistLinkParseResult
import senada.catalog.external.SongListOrder
import senada.catalog.parsePlaylistLink
import senada.library.NoMatchedTracksException
import senada.library.PlaylistImportProgress
import senada.library.PlaylistImportSummary
import senada.library.PlaylistImporter
import senada.library.SkippedImportTrack
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_close
import senada.resources.action_import
import senada.resources.playlist_import_cancelled
import senada.resources.playlist_import_clear_link
import senada.resources.playlist_import_desc
import senada.resources.playlist_import_done_title
import senada.resources.playlist_import_failed
import senada.resources.playlist_import_field_label
import senada.resources.playlist_import_hint
import senada.resources.playlist_import_in_progress_title
import senada.resources.playlist_import_matching
import senada.resources.playlist_import_retrying
import senada.resources.playlist_import_mode_link
import senada.resources.playlist_import_mode_text
import senada.resources.playlist_import_not_found_heading
import senada.resources.playlist_import_open_button
import senada.resources.playlist_import_preparing
import senada.resources.playlist_import_saving
import senada.resources.playlist_import_skipped_heading
import senada.resources.playlist_import_title
import senada.resources.playlist_import_update_hint
import senada.resources.playlist_import_added_count
import senada.resources.playlist_import_skipped_count
import senada.resources.playlist_sync_action
import senada.resources.playlist_sync_added
import senada.resources.playlist_sync_done_title
import senada.resources.playlist_sync_none
import senada.resources.playlist_text_artist_first
import senada.resources.playlist_text_description
import senada.resources.playlist_text_file_failed
import senada.resources.playlist_text_label
import senada.resources.playlist_text_order_label
import senada.resources.playlist_text_pick_file
import senada.resources.playlist_text_title_first

private sealed interface ImportDialogPhase {
    data class Input(
        val errorText: UiText? = null,
        val statusText: UiText? = null,
        val unmatchedTracks: List<SkippedImportTrack> = emptyList(),
    ) : ImportDialogPhase

    data class Running(val progress: PlaylistImportProgress) : ImportDialogPhase

    data class Failed(val errorText: UiText) : ImportDialogPhase

    data class Completed(val summary: PlaylistImportSummary) : ImportDialogPhase
}

private enum class ImportInputMode { Link, Text }

/** Dialog impor tautan atau daftar lagu dengan progres, pembatalan, dan ringkasan akhir. */
@Composable
internal fun PlaylistImportDialog(
    importer: PlaylistImporter,
    onDismiss: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    initialLink: String = "",
    syncPlaylistId: String? = null,
) {
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val files = rememberSongListFiles()
    var mode by remember { mutableStateOf(ImportInputMode.Link) }
    var linkText by remember { mutableStateOf(initialLink) }
    var songList by remember { mutableStateOf("") }
    var songOrder by remember { mutableStateOf(SongListOrder.ArtistFirst) }
    var pickingFile by remember { mutableStateOf(false) }
    var phase by remember(syncPlaylistId) {
        mutableStateOf<ImportDialogPhase>(
            if (syncPlaylistId != null) {
                ImportDialogPhase.Running(
                    PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_preparing)),
                )
            } else {
                ImportDialogPhase.Input()
            },
        )
    }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun cancelActiveImport() {
        val job = activeJob
        activeJob = null
        job?.cancel()
        if (syncPlaylistId != null) {
            onDismiss()
        } else if (job != null) {
            phase = ImportDialogPhase.Input(statusText = UiText.Resource(Res.string.playlist_import_cancelled))
        }
    }

    LaunchedEffect(syncPlaylistId) {
        val targetId = syncPlaylistId ?: return@LaunchedEffect
        phase = ImportDialogPhase.Running(
            PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_preparing)),
        )
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val onProgress: (PlaylistImportProgress) -> Unit = { phase = ImportDialogPhase.Running(it) }
                val summary = importer.sync(targetId, onProgress)
                phase = ImportDialogPhase.Completed(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: PlaylistImportException) {
                phase = ImportDialogPhase.Failed(e.uiText)
            } catch (e: CatalogException) {
                phase = ImportDialogPhase.Failed(e.uiText)
            } catch (_: Exception) {
                phase = ImportDialogPhase.Failed(UiText.Resource(Res.string.playlist_import_failed))
            } finally {
                if (activeJob == coroutineContext[Job]) activeJob = null
            }
        }
        activeJob = job
        job.start()
    }

    fun startImport() {
        if (activeJob != null || pickingFile) return
        val link: PlaylistLink? = if (mode == ImportInputMode.Link) {
            when (val parsed = parsePlaylistLink(linkText)) {
                is PlaylistLinkParseResult.Invalid -> {
                    phase = ImportDialogPhase.Input(errorText = parsed.uiText)
                    return
                }
                is PlaylistLinkParseResult.Valid -> parsed.link
            }
        } else {
            null
        }
        val text = songList
        val order = songOrder
        phase = ImportDialogPhase.Running(
            PlaylistImportProgress.Reading(UiText.Resource(Res.string.playlist_import_preparing)),
        )
        activeJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val onProgress: (PlaylistImportProgress) -> Unit = { phase = ImportDialogPhase.Running(it) }
                val summary = if (link == null) {
                    importer.importSongs(text, order, onProgress)
                } else {
                    importer.import(link, onProgress)
                }
                phase = ImportDialogPhase.Completed(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoMatchedTracksException) {
                phase = ImportDialogPhase.Input(errorText = e.uiText, unmatchedTracks = e.skippedTracks)
            } catch (e: PlaylistImportException) {
                phase = ImportDialogPhase.Input(errorText = e.uiText)
            } catch (e: CatalogException) {
                phase = ImportDialogPhase.Input(errorText = e.uiText)
            } catch (_: Exception) {
                phase = ImportDialogPhase.Input(errorText = UiText.Resource(Res.string.playlist_import_failed))
            } finally {
                if (activeJob == coroutineContext[Job]) activeJob = null
            }
        }
        activeJob?.start()
    }

    fun pickSongListFile() {
        if (pickingFile) return
        pickingFile = true
        scope.launch {
            try {
                files.open()?.let {
                    songList = it
                    phase = ImportDialogPhase.Input()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: PlaylistImportException) {
                phase = ImportDialogPhase.Input(errorText = e.uiText)
            } catch (_: Exception) {
                phase = ImportDialogPhase.Input(errorText = UiText.Resource(Res.string.playlist_text_file_failed))
            } finally {
                pickingFile = false
            }
        }
    }

    when (val current = phase) {
        is ImportDialogPhase.Input -> {
            val clearLinkDesc = appString(Res.string.playlist_import_clear_link)
            AlertDialog(
                onDismissRequest = { if (!pickingFile) onDismiss() },
                title = { Text(appString(Res.string.playlist_import_title), modifier = Modifier.semantics { heading() }) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ImportInputMode.entries.forEachIndexed { index, option ->
                                val label = if (option == ImportInputMode.Link) {
                                    Res.string.playlist_import_mode_link
                                } else {
                                    Res.string.playlist_import_mode_text
                                }
                                SegmentedButton(
                                    selected = mode == option,
                                    onClick = {
                                        mode = option
                                        phase = ImportDialogPhase.Input()
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, ImportInputMode.entries.size),
                                    enabled = !pickingFile,
                                ) { Text(appString(label)) }
                            }
                        }
                        if (mode == ImportInputMode.Link) {
                            Text(
                                appString(Res.string.playlist_import_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = linkText,
                                onValueChange = { next ->
                                    linkText = next.replace("\r", "").replace("\n", "")
                                    phase = ImportDialogPhase.Input()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 3,
                                isError = current.errorText != null,
                                label = {
                                    Text(appString(Res.string.playlist_import_field_label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                placeholder = { Text(appString(Res.string.playlist_import_hint)) },
                                trailingIcon = if (linkText.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = {
                                                linkText = ""
                                                phase = ImportDialogPhase.Input()
                                            },
                                            modifier = Modifier.minTouchTarget().semantics {
                                                contentDescription = clearLinkDesc
                                            },
                                        ) {
                                            Icon(SenadaIcons.Close, contentDescription = null)
                                        }
                                    }
                                } else {
                                    null
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    if (linkText.isNotBlank()) startImport()
                                }),
                            )
                            Text(
                                appString(Res.string.playlist_import_update_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            SongListInput(
                                text = songList,
                                order = songOrder,
                                pickingFile = pickingFile,
                                hasError = current.errorText != null,
                                onTextChange = {
                                    songList = it
                                    phase = ImportDialogPhase.Input()
                                },
                                onOrderChange = {
                                    songOrder = it
                                    phase = ImportDialogPhase.Input()
                                },
                                onPickFile = ::pickSongListFile,
                            )
                        }
                        current.errorText?.resolve(language)?.let { message ->
                            Text(
                                message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        current.statusText?.resolve(language)?.let { message ->
                            Text(
                                message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        if (current.unmatchedTracks.isNotEmpty()) {
                            SkippedTracksSection(
                                heading = appString(Res.string.playlist_import_not_found_heading),
                                skippedTracks = current.unmatchedTracks,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { startImport() },
                        enabled = !pickingFile && if (mode == ImportInputMode.Link) linkText.isNotBlank() else songList.isNotBlank(),
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.action_import)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !pickingFile,
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.action_cancel)) }
                },
            )
        }

        is ImportDialogPhase.Running -> {
            AlertDialog(
                onDismissRequest = { cancelActiveImport() },
                title = { Text(appString(Res.string.playlist_import_in_progress_title), modifier = Modifier.semantics { heading() }) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (val progress = current.progress) {
                            is PlaylistImportProgress.Reading -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    progress.statusText(language),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            is PlaylistImportProgress.Matching -> {
                                Text(
                                    progress.playlistName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val fraction = if (progress.total > 0) {
                                    (progress.completed.toFloat() / progress.total).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    appString(
                                        if (progress.retrying) Res.string.playlist_import_retrying else Res.string.playlist_import_matching,
                                        progress.completed,
                                        progress.total,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            PlaylistImportProgress.Saving -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    appString(Res.string.playlist_import_saving),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = { cancelActiveImport() },
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.action_cancel)) }
                },
            )
        }

        is ImportDialogPhase.Failed -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(appString(Res.string.playlist_sync_action), modifier = Modifier.semantics { heading() }) },
                text = {
                    Text(
                        current.errorText.resolve(language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.action_close)) }
                },
            )
        }

        is ImportDialogPhase.Completed -> {
            val summary = current.summary
            val titleRes = if (summary.updated) Res.string.playlist_sync_done_title else Res.string.playlist_import_done_title
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(appString(titleRes), modifier = Modifier.semantics { heading() }) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (summary.updated) {
                            val message = if (summary.addedCount > 0) {
                                appPlural(Res.plurals.playlist_sync_added, summary.addedCount, summary.addedCount, summary.playlistName)
                            } else {
                                appString(Res.string.playlist_sync_none, summary.playlistName)
                            }
                            Text(
                                message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Text(
                                summary.playlistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                appPlural(Res.plurals.playlist_import_added_count, summary.addedCount, summary.addedCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (summary.skippedTracks.isNotEmpty()) {
                            Text(
                                appPlural(Res.plurals.playlist_import_skipped_count, summary.skippedTracks.size, summary.skippedTracks.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        summary.partialNote(language)?.let { note ->
                            Text(
                                note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (summary.skippedTracks.isNotEmpty()) {
                            SkippedTracksSection(
                                heading = appString(Res.string.playlist_import_skipped_heading),
                                skippedTracks = summary.skippedTracks,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { onOpenPlaylist(summary.playlistId) },
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.playlist_import_open_button)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minTouchTarget(),
                    ) { Text(appString(Res.string.action_close)) }
                },
            )
        }
    }
}

@Composable
private fun SongListInput(
    text: String,
    order: SongListOrder,
    pickingFile: Boolean,
    hasError: Boolean,
    onTextChange: (String) -> Unit,
    onOrderChange: (SongListOrder) -> Unit,
    onPickFile: () -> Unit,
) {
    Text(
        appString(Res.string.playlist_text_description),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(appString(Res.string.playlist_text_order_label), style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SongListOrder.entries.forEach { option ->
            FilterChip(
                selected = option == order,
                onClick = { onOrderChange(option) },
                label = {
                    Text(appString(if (option == SongListOrder.ArtistFirst) {
                        Res.string.playlist_text_artist_first
                    } else {
                        Res.string.playlist_text_title_first
                    }))
                },
                enabled = !pickingFile,
                modifier = Modifier.minTouchTarget(),
            )
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        maxLines = 5,
        enabled = !pickingFile,
        isError = hasError,
        label = { Text(appString(Res.string.playlist_text_label)) },
    )
    TextButton(
        onClick = onPickFile,
        enabled = !pickingFile,
        modifier = Modifier.minTouchTarget(),
    ) { Text(appString(Res.string.playlist_text_pick_file)) }
}

@Composable
private fun SkippedTracksSection(
    heading: String,
    skippedTracks: List<SkippedImportTrack>,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            heading,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // Dikelompokkan per alasan agar "gagal mencari" (bisa dicoba lagi) terbedakan dari "tidak ada padanan".
        val language = LocalAppLanguage.current
        for ((reason, items) in skippedTracks.groupBy { it.reason(language) }) {
            Text(
                reason,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
            for (item in items) {
                Text(
                    "• ${item.displayLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
