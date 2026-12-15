package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import senada.app.LibraryActions
import senada.app.LocalAppLanguage
import senada.app.NameDialog
import senada.app.OverflowActionItem
import senada.app.OverflowActionSheet
import senada.app.PlaylistCover
import senada.app.PlaylistImportDialog
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.playlistRowSubtitle
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.catalog.youtube.resizeGoogleArtwork
import senada.library.PlaylistSummary
import senada.resources.Res
import senada.resources.action_cancel
import senada.resources.action_rename
import senada.resources.action_save
import senada.resources.playlist_delete_confirm
import senada.resources.playlist_delete_title
import senada.resources.playlist_sync_action

/** Menu sinkronisasi, ganti nama, dan hapus playlist; dipakai bersama tombol ⋯ di daftar dan tekan lama di rak. */
@Composable
internal fun PlaylistMenu(
    playlist: PlaylistSummary,
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: LibraryActions,
    cover: PlaylistCover = PlaylistCover.Placeholder,
    onOpenPlaylist: (() -> Unit)? = null,
) {
    var syncing by remember(playlist.id) { mutableStateOf(false) }
    var renaming by remember(playlist.id) { mutableStateOf(false) }
    var deleting by remember(playlist.id) { mutableStateOf(false) }
    if (expanded) {
        val rowSubtitle = playlistRowSubtitle(playlist.trackCount, LocalAppLanguage.current)
        OverflowActionSheet(
            title = playlist.name,
            subtitle = rowSubtitle,
            artwork = { PlaylistRowCover(cover, size = 48.dp) },
            onDismiss = onDismiss,
        ) { select ->
            if (playlist.source.isNotBlank()) {
                OverflowActionItem(appString(Res.string.playlist_sync_action), SenadaIcons.Import) {
                    select { syncing = true }
                }
            }
            OverflowActionItem(appString(Res.string.action_rename), SenadaIcons.Edit) { select { renaming = true } }
            OverflowActionItem(
                appString(Res.string.playlist_delete_title).removeSuffix("?"),
                SenadaIcons.Trash,
            ) { select { deleting = true } }
        }
    }
    if (syncing) {
        PlaylistImportDialog(
            importer = remember(actions) { actions.createPlaylistImporter() },
            onDismiss = { syncing = false },
            onOpenPlaylist = {
                syncing = false
                onOpenPlaylist?.invoke()
            },
            syncPlaylistId = playlist.id,
        )
    }
    if (renaming) {
        RenamePlaylistDialog(
            currentName = playlist.name,
            onDismiss = { renaming = false },
            onRename = { name ->
                renaming = false
                actions.renamePlaylist(playlist.id, name)
            },
        )
    }
    if (deleting) {
        DeletePlaylistDialog(
            playlistName = playlist.name,
            onDismiss = { deleting = false },
            onDelete = {
                deleting = false
                actions.deletePlaylist(playlist.id)
            },
        )
    }
}

@Composable
internal fun PlaylistRowCover(
    cover: PlaylistCover,
    size: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(LocalSenadaLook.current.listCoverRadius),
    imageSize: Int = 120,
    iconSize: Dp = 24.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when (cover) {
            PlaylistCover.Placeholder -> Icon(
                imageVector = SenadaIcons.Library,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(iconSize),
            )
            is PlaylistCover.Single -> {
                CoverArtworkImage(
                    url = cover.artworkUrl,
                    imageSize = imageSize,
                    modifier = Modifier.matchParentSize(),
                )
            }
            is PlaylistCover.Mosaic -> {
                val tileSize = (imageSize / 2).coerceAtLeast(120)
                Column(modifier = Modifier.matchParentSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CoverArtworkImage(cover.artworkUrls[0], tileSize, Modifier.weight(1f).fillMaxHeight())
                        CoverArtworkImage(cover.artworkUrls[1], tileSize, Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CoverArtworkImage(cover.artworkUrls[2], tileSize, Modifier.weight(1f).fillMaxHeight())
                        CoverArtworkImage(cover.artworkUrls[3], tileSize, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArtworkImage(url: String, imageSize: Int = 120, modifier: Modifier = Modifier) {
    AsyncImage(
        model = remember(url, imageSize) { resizeGoogleArtwork(url, imageSize) },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
internal fun RenamePlaylistDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    NameDialog(
        title = appString(Res.string.action_rename),
        initial = currentName,
        confirmLabel = appString(Res.string.action_save),
        onDismiss = onDismiss,
        onConfirm = onRename,
    )
}

@Composable
internal fun DeletePlaylistDialog(
    playlistName: String,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val deleteTitle = appString(Res.string.playlist_delete_title)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(deleteTitle, modifier = Modifier.semantics { heading() }) },
        text = { Text(appString(Res.string.playlist_delete_confirm, playlistName)) },
        confirmButton = {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.minTouchTarget(),
            ) { Text(deleteTitle.removeSuffix("?")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minTouchTarget()) { Text(appString(Res.string.action_cancel)) }
        },
    )
}
