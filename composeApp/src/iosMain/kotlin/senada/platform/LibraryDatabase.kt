package senada.platform

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.MainScope
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import senada.app.SenadaSources
import senada.db.SenadaDatabase
import senada.download.DownloadFiles
import senada.download.DownloadManager
import senada.download.SenadaDownloads
import senada.library.LibraryRepository
import senada.library.recordHistoryTo
import senada.library.recordListeningTo

/** Library hidup selama proses aplikasi; database di Application Support milik aplikasi. */
internal object IosLibrary {
    val library: LibraryRepository by lazy {
        LibraryRepository(NativeSqliteDriver(SenadaDatabase.Schema, LIBRARY_DATABASE)).also {
            val scope = MainScope()
            IosPlayback.controller.recordHistoryTo(it, scope)
            IosPlayback.controller.recordListeningTo(it, scope, IosPlayback::position)
            SenadaDownloads.manager = DownloadManager(
                library = it,
                files = DownloadFiles(downloadsDirectory().toPath()) { path ->
                    checkNotNull(NSURL.fileURLWithPath(path.toString()).absoluteString)
                },
                resolve = { track -> SenadaSources.streams.resolve(track, saveData = false) },
                http = SenadaSources.http,
                scope = scope,
                fileSystem = FileSystem.SYSTEM,
            )
        }
    }
}

/**
 * Unduhan di Application Support agar tidak dibersihkan sistem seperti Caches, tetapi dikecualikan dari
 * cadangan iCloud karena bisa besar dan dapat diunduh ulang.
 */
@OptIn(ExperimentalForeignApi::class)
private fun downloadsDirectory(): String {
    val base = checkNotNull(
        NSFileManager.defaultManager.URLForDirectory(
            NSApplicationSupportDirectory,
            NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )?.path,
    )
    val path = "$base/downloads"
    NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
    NSURL.fileURLWithPath(path).setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
    return path
}

private const val LIBRARY_DATABASE = "senada.db"
