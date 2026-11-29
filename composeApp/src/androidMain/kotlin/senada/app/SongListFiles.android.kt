package senada.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import senada.catalog.external.SONG_LIST_MAX_SIZE
import senada.catalog.external.songListTooLarge

@Composable
internal actual fun rememberSongListFiles(): SongListFiles {
    val context = LocalContext.current.applicationContext
    val pending = remember { PendingSongListFile() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pending.result?.complete(uri)
    }
    return remember(context, launcher) {
        SongListFiles {
            val result = CompletableDeferred<Uri?>().also { pending.result = it }
            val uri = try {
                launcher.launch(arrayOf("text/plain", "text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel"))
                result.await()
            } finally {
                pending.result = null
            }
            uri?.let {
                withContext(Dispatchers.IO) {
                    val input = checkNotNull(context.contentResolver.openInputStream(it))
                    val bytes = input.use { it.readNBytesCompat(SONG_LIST_MAX_SIZE + 1) }
                    if (bytes.size > SONG_LIST_MAX_SIZE) throw songListTooLarge()
                    bytes.decodeToString(throwOnInvalidSequence = true)
                }
            }
        }
    }
}

private class PendingSongListFile {
    var result: CompletableDeferred<Uri?>? = null
}
