@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package senada.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeCommaSeparatedText
import platform.UniformTypeIdentifiers.UTTypePlainText
import senada.catalog.external.SONG_LIST_MAX_SIZE
import senada.catalog.external.songListTooLarge

@Composable
internal actual fun rememberSongListFiles(): SongListFiles = remember { IosSongListFiles() }

private class IosSongListFiles : SongListFiles {
    private val picker = DocumentPicker()

    override suspend fun open(): String? {
        val types = listOfNotNull(UTTypeCommaSeparatedText, UTTypePlainText)
        val url = picker.present(UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)) ?: return null
        return withContext(Dispatchers.IO) {
            val files = NSFileManager.defaultManager
            try {
                val path = checkNotNull(url.path)
                val size = (files.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue
                checkNotNull(size)
                if (size > SONG_LIST_MAX_SIZE) throw songListTooLarge()
                checkNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null))
            } finally {
                // Document picker membuat salinan sementara yang bisa dibuang setelah dibaca.
                files.removeItemAtURL(url, null)
            }
        }
    }
}
