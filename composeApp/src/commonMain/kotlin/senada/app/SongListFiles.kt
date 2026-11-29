package senada.app

import androidx.compose.runtime.Composable

/** Memilih file CSV atau TXT dan membaca isinya sebagai UTF-8, atau null bila dibatalkan. */
internal fun interface SongListFiles {
    suspend fun open(): String?
}

@Composable
internal expect fun rememberSongListFiles(): SongListFiles
