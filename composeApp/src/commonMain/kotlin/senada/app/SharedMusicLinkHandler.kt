package senada.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.StringResource
import senada.catalog.SharedMusicLink
import senada.catalog.TrackLink
import senada.catalog.external.resolveMusicShortLink
import senada.catalog.parseSharedMusicLink
import senada.resources.Res
import senada.resources.action_close
import senada.resources.error_catalog_unavailable
import senada.resources.share_link_failed
import senada.resources.share_link_no_match
import senada.resources.share_link_short_unavailable
import senada.resources.share_link_unsupported

/** Menangani tautan berbagi dari platform dan memakai dialog impor yang sama dengan Library. */
@Composable
internal fun SharedMusicLinkHandler(
    incomingLinks: IncomingMusicLinks,
    actions: LibraryActions,
    onOpenPlaylist: (String) -> Unit,
) {
    var importUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<StringResource?>(null) }

    LaunchedEffect(incomingLinks, actions) {
        incomingLinks.pending.collectLatest { request ->
            if (request == null) return@collectLatest
            importUrl = null
            message = null
            try {
                val shared = parseSharedMusicLink(request.text)
                val resolved = if (shared is SharedMusicLink.Short) {
                    resolveMusicShortLink(SenadaSources.http, shared.url)
                } else shared
                when (resolved) {
                    is SharedMusicLink.Import -> importUrl = resolved.url
                    is SharedMusicLink.Track -> {
                        val track = SenadaSources.sharedTrackResolver.resolve(resolved.link)
                        if (track != null) {
                            actions.playAll(listOf(track))
                        } else {
                            message = if (resolved.link is TrackLink.YouTube) {
                                Res.string.error_catalog_unavailable
                            } else Res.string.share_link_no_match
                        }
                    }
                    else -> message = if (shared is SharedMusicLink.Short) {
                        Res.string.share_link_short_unavailable
                    } else Res.string.share_link_unsupported
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = Res.string.share_link_failed
            }
            incomingLinks.consume(request)
        }
    }

    importUrl?.let { url ->
        key(url) {
            PlaylistImportDialog(
                importer = remember(actions) { actions.createPlaylistImporter() },
                initialLink = url,
                onDismiss = { importUrl = null },
                onOpenPlaylist = { id ->
                    importUrl = null
                    onOpenPlaylist(id)
                },
            )
        }
    }

    message?.let { notice ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(appString(notice)) },
            confirmButton = {
                TextButton(onClick = { message = null }, modifier = Modifier.minTouchTarget()) {
                    Text(appString(Res.string.action_close))
                }
            },
        )
    }
}
