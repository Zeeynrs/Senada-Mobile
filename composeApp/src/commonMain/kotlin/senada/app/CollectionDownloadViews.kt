package senada.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import senada.app.glass.GlassKind
import senada.app.glass.GlassPanel
import senada.app.glass.glassIconShadow
import senada.app.shell.SenadaIcons
import senada.model.Track
import senada.offline.CollectionDownloadDecision
import senada.offline.CollectionDownloadPhase
import senada.offline.CollectionDownloadSummary
import senada.offline.OfflineDownloadGateway
import senada.offline.cancelCollectionDownloads
import senada.offline.downloadCollection
import senada.offline.evaluateCollectionDownload
import senada.offline.removeCollectionDownloads
import senada.offline.retryCollectionFailed
import senada.offline.summarizeCollectionDownloads
import senada.resources.Res
import senada.resources.a11y_collection_cancel_downloads_named
import senada.resources.a11y_collection_download_named
import senada.resources.a11y_collection_remove_downloads_named
import senada.resources.action_cancel
import senada.resources.collection_download_all
import senada.resources.collection_download_cancel
import senada.resources.collection_download_datasaver_confirm
import senada.resources.collection_download_datasaver_message
import senada.resources.collection_download_datasaver_title
import senada.resources.collection_download_failed_count
import senada.resources.collection_download_none_supported
import senada.resources.collection_download_progress
import senada.resources.collection_download_remove
import senada.resources.collection_download_remove_action
import senada.resources.collection_download_remove_confirm
import senada.resources.collection_download_remove_title
import senada.resources.collection_download_retry_failed
import senada.resources.collection_download_skipped
import senada.resources.offline_status_downloaded
import senada.resources.song_count

/** Tampilan dan label aksesibilitas tombol unduh bundar pada baris aksi header koleksi. */
internal data class CollectionDownloadButtonState(
    val icon: ImageVector,
    val emphasized: Boolean,
    val enabled: Boolean,
    val accessibilityLabel: String,
    val stateLabel: String?,
)

/** Menyusun ikon, status aktif, dan deskripsi aksesibilitas tombol unduh koleksi sesuai tahapnya. */
internal fun collectionDownloadButtonState(
    title: String,
    summary: CollectionDownloadSummary,
    language: AppLanguage = AppStrings.currentLanguage,
): CollectionDownloadButtonState = when (summary.phase) {
    CollectionDownloadPhase.Empty -> CollectionDownloadButtonState(
        icon = SenadaIcons.Download,
        emphasized = false,
        enabled = false,
        accessibilityLabel = AppStrings.get(Res.string.a11y_collection_download_named, language, title),
        stateLabel = null,
    )
    CollectionDownloadPhase.Downloading -> CollectionDownloadButtonState(
        icon = SenadaIcons.Close,
        emphasized = true,
        enabled = summary.ready,
        accessibilityLabel = AppStrings.get(Res.string.a11y_collection_cancel_downloads_named, language, title),
        stateLabel = AppStrings.get(
            Res.string.collection_download_progress,
            language,
            summary.downloadedCount,
            summary.downloadableCount,
        ),
    )
    CollectionDownloadPhase.Downloaded -> CollectionDownloadButtonState(
        icon = SenadaIcons.Check,
        emphasized = true,
        enabled = summary.ready,
        accessibilityLabel = AppStrings.get(Res.string.a11y_collection_remove_downloads_named, language, title),
        stateLabel = AppStrings.get(Res.string.offline_status_downloaded, language),
    )
    CollectionDownloadPhase.Idle, CollectionDownloadPhase.UnsupportedOnly -> CollectionDownloadButtonState(
        icon = SenadaIcons.Download,
        emphasized = false,
        enabled = summary.ready,
        accessibilityLabel = AppStrings.get(Res.string.a11y_collection_download_named, language, title),
        stateLabel = if (summary.downloadedCount > 0) {
            AppStrings.get(
                Res.string.collection_download_progress,
                language,
                summary.downloadedCount,
                summary.downloadableCount,
            )
        } else {
            null
        },
    )
}

/** State dialog dan aksi unduhan satu koleksi agar mudah diuji tanpa kerangka UI. */
internal class CollectionDownloadDialogState(
    private val downloads: OfflineDownloadGateway,
) {
    internal var latestSummary: CollectionDownloadSummary = CollectionDownloadSummary.loading(0)
    internal var latestTracks: List<Track>? = null
    internal var latestDataSaverActive: Boolean = false

    var skipNoticeRequested by mutableStateOf(false)
        internal set
    var mobileDataPrompt by mutableStateOf<CollectionDownloadDecision.NeedsMobileDataConfirmation?>(null)
        internal set
    var confirmingRemove by mutableStateOf(false)
        internal set

    fun requestDownloadAll() = requestDownload(retryOnly = false)

    fun requestRetryFailed() = requestDownload(retryOnly = true)

    fun onPrimaryButtonClick() {
        when (latestSummary.phase) {
            CollectionDownloadPhase.Empty -> Unit
            CollectionDownloadPhase.Downloading -> cancelDownloads()
            CollectionDownloadPhase.Downloaded -> requestRemoveDownloads()
            CollectionDownloadPhase.UnsupportedOnly -> requestDownloadAll()
            CollectionDownloadPhase.Idle -> {
                if (latestSummary.notDownloadedCount == 0 && latestSummary.failedCount > 0) {
                    requestRetryFailed()
                } else {
                    requestDownloadAll()
                }
            }
        }
    }

    fun cancelDownloads() {
        skipNoticeRequested = false
        val currentTracks = latestTracks ?: return
        downloads.cancelCollectionDownloads(currentTracks)
    }

    fun requestRemoveDownloads() {
        if (latestSummary.ready && latestSummary.downloadedCount > 0) {
            confirmingRemove = true
        }
    }

    fun dismissRemoveConfirmation() {
        confirmingRemove = false
    }

    fun confirmRemoveDownloads() {
        confirmingRemove = false
        skipNoticeRequested = false
        val currentTracks = latestTracks ?: return
        downloads.removeCollectionDownloads(currentTracks)
    }

    fun dismissMobileDataPrompt() {
        mobileDataPrompt = null
    }

    fun confirmMobileDataDownload() {
        val prompt = mobileDataPrompt ?: return
        mobileDataPrompt = null
        executeDownload(retryOnly = prompt.retryOnly)
    }

    private fun requestDownload(retryOnly: Boolean) {
        if (!latestSummary.ready || latestTracks == null) return
        when (val decision = evaluateCollectionDownload(latestSummary, latestDataSaverActive, retryOnly)) {
            is CollectionDownloadDecision.NoDownloadableTracks -> skipNoticeRequested = true
            is CollectionDownloadDecision.NeedsMobileDataConfirmation -> mobileDataPrompt = decision
            is CollectionDownloadDecision.Proceed -> executeDownload(retryOnly)
        }
    }

    private fun executeDownload(retryOnly: Boolean) {
        val currentTracks = latestTracks ?: return
        if (retryOnly) {
            downloads.retryCollectionFailed(currentTracks)
        } else {
            val outcome = downloads.downloadCollection(currentTracks)
            if (outcome.skippedCount > 0) {
                skipNoticeRequested = true
            }
        }
    }
}

/** Pegangan ringan untuk menghubungkan [CollectionHeader] dengan status dan aksi unduhan koleksi. */
internal class CollectionDownloadController(
    val summary: CollectionDownloadSummary,
    internal val state: CollectionDownloadDialogState,
) {
    fun requestDownloadAll() = state.requestDownloadAll()
    fun requestRetryFailed() = state.requestRetryFailed()
    fun cancelDownloads() = state.cancelDownloads()
    fun requestRemoveDownloads() = state.requestRemoveDownloads()
    fun onPrimaryButtonClick() = state.onPrimaryButtonClick()
}

/**
 * Mengamati potret status kasar unduhan ([OfflineDownloadGateway.status]) untuk satu koleksi.
 * Hanya memicu rekomposisi saat tahap lagu pada koleksi ini berubah, bukan pada setiap tick persen.
 */
@Composable
internal fun rememberCollectionDownloadController(
    collectionKey: String,
    tracks: List<Track>?,
    totalTracksHint: Int,
    downloads: OfflineDownloadGateway?,
): CollectionDownloadController? {
    if (downloads == null) return null
    val dataSaverActive = LocalDataSaverActive.current
    val initialSummary = remember(downloads, tracks, totalTracksHint) {
        if (tracks == null) {
            CollectionDownloadSummary.loading(totalTracksHint)
        } else {
            summarizeCollectionDownloads(tracks, downloads.status.value)
        }
    }
    val summary by remember(downloads, tracks, totalTracksHint) {
        if (tracks == null) {
            flowOf(CollectionDownloadSummary.loading(totalTracksHint))
        } else {
            downloads.status
                .map { snapshot -> summarizeCollectionDownloads(tracks, snapshot) }
                .distinctUntilChanged()
        }
    }.collectAsState(initialSummary)

    val state = remember(collectionKey, downloads) { CollectionDownloadDialogState(downloads) }
    state.latestSummary = summary
    state.latestTracks = tracks
    state.latestDataSaverActive = dataSaverActive
    return remember(summary, state) { CollectionDownloadController(summary, state) }
}

/** Tombol bundar 44 dp (target sentuh 48 dp) di samping menu ⋯ untuk aksi unduh koleksi satu ketukan. */
@Composable
internal fun CollectionDownloadIconButton(
    title: String,
    controller: CollectionDownloadController,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
) {
    val language = LocalAppLanguage.current
    val button = remember(title, controller.summary, language) {
        collectionDownloadButtonState(title, controller.summary, language)
    }
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                enabled = button.enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = controller::onPrimaryButtonClick,
            )
            .semantics {
                role = Role.Button
                contentDescription = button.accessibilityLabel
                button.stateLabel?.let { stateDescription = it }
                if (!button.enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (glass) {
            GlassDownloadCircle(button = button, summary = controller.summary)
        } else {
            SolidDownloadCircle(button = button, interactionSource = interactionSource)
        }
    }
}

@Composable
private fun GlassDownloadCircle(
    button: CollectionDownloadButtonState,
    summary: CollectionDownloadSummary,
) {
    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        GlassPanel(shape = CircleShape, modifier = Modifier.fillMaxSize(), kind = GlassKind.Lens) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = button.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { alpha = if (button.enabled) 1f else 0.38f }
                        .glassIconShadow(button.icon),
                )
            }
        }
        if (summary.phase == CollectionDownloadPhase.Downloading) {
            val fraction = summary.progressFraction
            val ringModifier = Modifier.size(44.dp)
            if (fraction == null) {
                CircularProgressIndicator(
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeWidth = 2.dp,
                    modifier = ringModifier,
                )
            } else {
                CircularProgressIndicator(
                    progress = { fraction },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeWidth = 2.dp,
                    modifier = ringModifier,
                )
            }
        }
    }
}

@Composable
private fun SolidDownloadCircle(
    button: CollectionDownloadButtonState,
    interactionSource: MutableInteractionSource,
) {
    val colors = MaterialTheme.colorScheme
    val containerColor = if (button.emphasized) colors.onSurface else colors.surfaceContainerHigh
    val iconTint = if (button.emphasized) colors.background else colors.onSurface
    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { alpha = if (button.enabled) 1f else 0.38f }
            .clip(CircleShape)
            .background(containerColor)
            .indication(interactionSource, LocalIndication.current),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = button.icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Panel ringkas progres, status terunduh, kegagalan, dan catatan lagu dilewati di dalam [CollectionHeader]. */
@Composable
internal fun CollectionDownloadStatusCard(controller: CollectionDownloadController) {
    val summary = controller.summary
    val skipRequested = controller.state.skipNoticeRequested
    val showSkippedNote = summary.skippedCount > 0 && (
        skipRequested ||
            summary.phase == CollectionDownloadPhase.Downloading ||
            summary.phase == CollectionDownloadPhase.Downloaded ||
            summary.downloadedCount > 0 ||
            summary.failedCount > 0
        )
    val visible = summary.phase == CollectionDownloadPhase.Downloading ||
        summary.phase == CollectionDownloadPhase.Downloaded ||
        summary.failedCount > 0 ||
        summary.downloadedCount > 0 ||
        showSkippedNote
    if (!visible) return

    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                summary.phase == CollectionDownloadPhase.Downloaded -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = SenadaIcons.Check,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = appString(Res.string.offline_status_downloaded),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                summary.phase == CollectionDownloadPhase.Downloading || summary.downloadedCount > 0 -> {
                    Text(
                        text = appString(
                            Res.string.collection_download_progress,
                            summary.downloadedCount,
                            summary.downloadableCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            if (summary.phase == CollectionDownloadPhase.Downloading) {
                val fraction = summary.progressFraction
                if (fraction == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (summary.failedCount > 0) {
                Text(
                    text = appPlural(Res.plurals.collection_download_failed_count, summary.failedCount, summary.failedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (showSkippedNote) {
                val skipText = if (summary.downloadableCount == 0) {
                    appPlural(Res.plurals.collection_download_none_supported, summary.skippedCount, summary.skippedCount)
                } else {
                    appPlural(Res.plurals.collection_download_skipped, summary.skippedCount, summary.skippedCount)
                }
                Text(
                    text = skipText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            CollectionDownloadStatusActions(controller)
        }
    }
}

@Composable
private fun CollectionDownloadStatusActions(controller: CollectionDownloadController) {
    val summary = controller.summary
    val showCancel = summary.phase == CollectionDownloadPhase.Downloading
    val showRetry = summary.failedCount > 0
    val showDownloadAll = summary.notDownloadedCount > 0 &&
        (summary.phase == CollectionDownloadPhase.Downloading || summary.phase == CollectionDownloadPhase.Idle)
    val showRemove = summary.downloadedCount > 0 && summary.phase != CollectionDownloadPhase.Downloading
    if (!showCancel && !showRetry && !showDownloadAll && !showRemove) return

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showRetry) {
            TextButton(
                onClick = controller::requestRetryFailed,
                enabled = summary.ready,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.collection_download_retry_failed)) }
        }
        if (showDownloadAll) {
            TextButton(
                onClick = controller::requestDownloadAll,
                enabled = summary.ready,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.collection_download_all)) }
        }
        if (showCancel) {
            TextButton(
                onClick = controller::cancelDownloads,
                enabled = summary.ready,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.collection_download_cancel)) }
        }
        if (showRemove) {
            TextButton(
                onClick = controller::requestRemoveDownloads,
                enabled = summary.ready,
                modifier = Modifier.minTouchTarget(),
            ) { Text(appString(Res.string.collection_download_remove)) }
        }
    }
}

/** Dialog konfirmasi Hemat data (data seluler) dan konfirmasi hapus unduhan koleksi. */
@Composable
internal fun CollectionDownloadDialogs(
    title: String,
    controller: CollectionDownloadController,
) {
    val state = controller.state
    state.mobileDataPrompt?.let { prompt ->
        val countText = appPlural(Res.plurals.song_count, prompt.tracksToQueue, prompt.tracksToQueue)
        AlertDialog(
            onDismissRequest = state::dismissMobileDataPrompt,
            title = {
                Text(
                    appString(Res.string.collection_download_datasaver_title),
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = { Text(appString(Res.string.collection_download_datasaver_message, countText)) },
            confirmButton = {
                TextButton(
                    onClick = state::confirmMobileDataDownload,
                    modifier = Modifier.minTouchTarget(),
                ) { Text(appString(Res.string.collection_download_datasaver_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = state::dismissMobileDataPrompt,
                    modifier = Modifier.minTouchTarget(),
                ) { Text(appString(Res.string.action_cancel)) }
            },
        )
    }
    if (state.confirmingRemove) {
        val count = controller.summary.downloadedCount
        val countText = appPlural(Res.plurals.song_count, count, count)
        AlertDialog(
            onDismissRequest = state::dismissRemoveConfirmation,
            title = {
                Text(
                    appString(Res.string.collection_download_remove_title),
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = { Text(appString(Res.string.collection_download_remove_confirm, countText, title)) },
            confirmButton = {
                TextButton(
                    onClick = state::confirmRemoveDownloads,
                    modifier = Modifier.minTouchTarget(),
                ) { Text(appString(Res.string.collection_download_remove_action)) }
            },
            dismissButton = {
                TextButton(
                    onClick = state::dismissRemoveConfirmation,
                    modifier = Modifier.minTouchTarget(),
                ) { Text(appString(Res.string.action_cancel)) }
            },
        )
    }
}
