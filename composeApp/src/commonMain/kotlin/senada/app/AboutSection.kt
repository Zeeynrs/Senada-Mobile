package senada.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsInfoRow
import senada.app.settings.SettingsPillButton
import senada.app.settings.SettingsRadioRow
import senada.app.settings.SettingsSwitchRow
import senada.app.theme.MonoLabel
import senada.resources.Res
import senada.resources.offline_cancel_download
import senada.resources.settings_group_automatic
import senada.resources.updater_action_check
import senada.resources.updater_action_checking
import senada.resources.updater_action_dismiss
import senada.resources.updater_action_github
import senada.resources.updater_action_permissions
import senada.resources.updater_applying_delta
import senada.resources.updater_asset
import senada.resources.updater_asset_with_delta
import senada.resources.updater_auto_check
import senada.resources.updater_auto_check_description
import senada.resources.updater_build_info
import senada.resources.updater_downloading_delta
import senada.resources.updater_downloading_full
import senada.resources.updater_downloading_full_progress
import senada.resources.updater_install_channel
import senada.resources.updater_release_beta
import senada.resources.updater_release_channel
import senada.resources.updater_release_stable
import senada.resources.updater_title
import senada.resources.updater_verifying
import senada.updater.TransferMode
import senada.updater.UpdateActionPresentation
import senada.updater.UpdateCandidate
import senada.updater.UpdateChannel
import senada.updater.UpdateCheckResult
import senada.updater.UpdateController
import senada.updater.UpdateInstallState
import senada.updater.UpdateUiState
import senada.updater.describeCheckStatus
import senada.updater.describeUpdateActions
import senada.updater.formatTransferBytes

private val MutedTextColor = Color.White.copy(alpha = 0.55f)
private val StatusTextColor = Color.White.copy(alpha = 0.75f)

/** Halaman Tentang Senada: identitas versi, kanal distribusi, pemeriksaan rilis, dan alur pembaruan. */
@Composable
internal fun AboutSection(controller: UpdateController) {
    val state by controller.state.collectAsState()
    val presentation = describeUpdateActions(state)
    val language = LocalAppLanguage.current
    val installChannel = appString(state.buildInfo.installChannel.label)

    Column(modifier = Modifier.fillMaxWidth()) {
        AboutIdentityCard(versionName = state.buildInfo.versionName, packageId = state.buildInfo.packageId)
        AboutUpdatesGroup(state = state, presentation = presentation, language = language, controller = controller)
        AboutChannelGroup(state = state, controller = controller)
        SettingsGroup(
            label = appString(Res.string.settings_group_automatic),
            footer = appString(Res.string.updater_build_info, state.buildInfo.buildNumber, installChannel),
        ) {
            SettingsSwitchRow(
                title = appString(Res.string.updater_auto_check),
                description = appString(Res.string.updater_auto_check_description),
                checked = state.preferences.autoCheckEnabled,
                onChange = controller::setAutoCheck,
            )
            SettingsInfoRow(
                title = appString(Res.string.updater_install_channel, installChannel),
                description = presentation.channelExplanation.resolve(language),
            )
        }
    }
}

@Composable
private fun AboutIdentityCard(versionName: String, packageId: String) {
    SettingsGroup {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenadaMark(Modifier.size(48.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Senada $versionName",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
                Text(
                    packageId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedTextColor,
                )
            }
        }
    }
}

@Composable
private fun AboutUpdatesGroup(
    state: UpdateUiState,
    presentation: UpdateActionPresentation,
    language: AppLanguage,
    controller: UpdateController,
) {
    val statusColor = if (state.checkResult is UpdateCheckResult.Error) MaterialTheme.colorScheme.error else StatusTextColor
    SettingsGroup(label = appString(Res.string.updater_title)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = describeCheckStatus(state).resolve(language),
                style = MaterialTheme.typography.bodyMedium,
                color = statusColor,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (state.checkResult is UpdateCheckResult.Checking) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        state.availableCandidate?.let { available ->
            AboutAvailableCandidate(
                available = available,
                presentation = presentation,
                language = language,
                canDismiss = state.hasUndismissedUpdate && !state.isBusy,
                onDismiss = controller::dismissUpdateBanner,
            )
        }
        if (state.installState !is UpdateInstallState.Idle) {
            InstallStatePanel(
                installState = state.installState,
                onCancel = controller::cancelTransfer,
                onOpenPermissionSettings = controller::openInstallPermissionSettings,
            )
        }
        AboutUpdateActionsRow(state = state, presentation = presentation, language = language, controller = controller)
        state.notice?.let { notice ->
            Text(
                text = notice.resolve(language),
                style = MaterialTheme.typography.bodySmall,
                color = StatusTextColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun AboutAvailableCandidate(
    available: UpdateCandidate,
    presentation: UpdateActionPresentation,
    language: AppLanguage,
    canDismiss: Boolean,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isBeta = available.release.isPrerelease || available.version.isPrerelease
        val releaseLabel = if (isBeta) Res.string.updater_release_beta else Res.string.updater_release_stable
        MonoLabel(appString(releaseLabel, available.release.tagName))
        Text(
            available.release.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
        available.primaryAsset?.let { asset ->
            val assetLabel = if (available.deltaManifestAsset != null && presentation.supportsInAppInstall) {
                Res.string.updater_asset_with_delta
            } else {
                Res.string.updater_asset
            }
            Text(
                appString(assetLabel, asset.name, formatTransferBytes(asset.sizeBytes, language)),
                style = MaterialTheme.typography.bodySmall,
                color = MutedTextColor,
            )
        }
        if (available.release.body.isNotBlank()) {
            val notes = available.release.body.let {
                if (it.length > 600) it.take(600).trimEnd() + "…" else it
            }
            Text(notes, style = MaterialTheme.typography.bodySmall, color = MutedTextColor)
        }
        if (canDismiss) {
            SettingsPillButton(text = appString(Res.string.updater_action_dismiss), onClick = onDismiss)
        }
    }
}

@Composable
private fun AboutUpdateActionsRow(
    state: UpdateUiState,
    presentation: UpdateActionPresentation,
    language: AppLanguage,
    controller: UpdateController,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presentation.primaryLabel?.let { label ->
            SettingsPillButton(
                text = label.resolve(language),
                primary = true,
                enabled = presentation.primaryEnabled,
                onClick = {
                    if (state.installState is UpdateInstallState.PermissionRequired) {
                        controller.resumePendingInstall()
                    } else {
                        controller.startUpdateAction()
                    }
                },
            )
        }
        val checkLabel = if (state.checkResult is UpdateCheckResult.Checking) {
            Res.string.updater_action_checking
        } else {
            Res.string.updater_action_check
        }
        SettingsPillButton(
            text = appString(checkLabel),
            primary = presentation.primaryLabel == null,
            enabled = !state.isBusy,
            onClick = { controller.checkForUpdates(manual = true) },
        )
        val showGithubFallback = presentation.showSecondaryReleaseLink ||
            state.installState is UpdateInstallState.IncompatiblePackage ||
            state.installState is UpdateInstallState.Failed
        if (showGithubFallback) {
            SettingsPillButton(
                text = appString(Res.string.updater_action_github),
                enabled = !state.isBusy,
                onClick = controller::openReleasePage,
            )
        }
    }
}

@Composable
private fun AboutChannelGroup(state: UpdateUiState, controller: UpdateController) {
    SettingsGroup(
        label = appString(Res.string.updater_release_channel),
        modifier = Modifier.selectableGroup(),
    ) {
        for (channel in UpdateChannel.entries) {
            SettingsRadioRow(
                title = appString(channel.label),
                description = appString(channel.description),
                selected = state.preferences.channel == channel,
                enabled = !state.isBusy,
                onSelect = { controller.setChannel(channel) },
            )
        }
    }
}

@Composable
private fun InstallStatePanel(
    installState: UpdateInstallState,
    onCancel: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
) {
    val language = LocalAppLanguage.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (installState) {
            UpdateInstallState.Idle -> Unit
            is UpdateInstallState.Preparing -> ProgressMessage(null, installState.message.resolve(language))
            is UpdateInstallState.Downloading -> DownloadProgressContent(installState, language, onCancel)
            is UpdateInstallState.ApplyingDelta -> ProgressMessage(
                progress = null,
                message = appString(
                    Res.string.updater_applying_delta,
                    formatTransferBytes(installState.mode.patchBytes, language),
                    installState.mode.savedPercent,
                ),
            )
            is UpdateInstallState.Verifying -> ProgressMessage(null, appString(Res.string.updater_verifying))
            is UpdateInstallState.PermissionRequired -> PermissionRequiredContent(
                message = installState.message.resolve(language),
                onOpenPermissionSettings = onOpenPermissionSettings,
            )
            is UpdateInstallState.InstallerLaunched -> LiveNoticeText(installState.message.resolve(language), Color.White)
            is UpdateInstallState.IncompatiblePackage -> ErrorBannerText(installState.message.resolve(language))
            is UpdateInstallState.Failed -> LiveNoticeText(
                installState.message.resolve(language),
                MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun ProgressMessage(progress: Float?, message: String) {
    if (progress != null) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    LiveNoticeText(message, StatusTextColor)
}

@Composable
private fun DownloadProgressContent(
    installState: UpdateInstallState.Downloading,
    language: AppLanguage,
    onCancel: () -> Unit,
) {
    val downloaded = formatTransferBytes(installState.downloadedBytes, language)
    val summary = when (val mode = installState.mode) {
        is TransferMode.Delta -> appString(
            Res.string.updater_downloading_delta,
            downloaded,
            formatTransferBytes(mode.patchBytes, language),
            mode.savedPercent,
            formatTransferBytes(mode.fullBytes, language),
        )
        is TransferMode.Full -> {
            val total = installState.totalBytes
            val progressText = if (total != null) {
                appString(Res.string.updater_downloading_full_progress, downloaded, formatTransferBytes(total, language))
            } else {
                appString(Res.string.updater_downloading_full, downloaded)
            }
            val fallback = mode.fallbackReason?.resolve(language)
            if (fallback == null) progressText else "$progressText\n$fallback"
        }
    }
    ProgressMessage(installState.percent?.div(100f), summary)
    SettingsPillButton(text = appString(Res.string.offline_cancel_download), onClick = onCancel)
}

@Composable
private fun PermissionRequiredContent(message: String, onOpenPermissionSettings: () -> Unit) {
    LiveNoticeText(message, StatusTextColor)
    SettingsPillButton(
        text = appString(Res.string.updater_action_permissions),
        onClick = onOpenPermissionSettings,
    )
}

@Composable
private fun LiveNoticeText(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ErrorBannerText(text: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onErrorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
