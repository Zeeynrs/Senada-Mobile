package senada.platform

import android.content.Context
import android.net.Uri
import java.io.File
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import kotlinx.coroutines.MainScope
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import senada.app.SenadaSources
import senada.db.SenadaDatabase
import senada.download.DownloadFiles
import senada.download.DownloadManager
import senada.download.SenadaDownloads
import senada.library.LibraryRepository
import senada.library.recordHistoryTo
import senada.library.recordListeningTo

/** Library hidup selama proses aplikasi, sama seperti pemutar. */
internal object AndroidLibrary {
    private var library: LibraryRepository? = null

    fun get(context: Context): LibraryRepository = library ?: create(context.applicationContext).also { library = it }

    private fun create(context: Context): LibraryRepository {
        val library = LibraryRepository(libraryDriver(context))
        val playback = AndroidPlayback.get(context)
        val scope = MainScope()
        playback.controller.recordHistoryTo(library, scope)
        playback.controller.recordListeningTo(library, scope, playback.position)
        SenadaDownloads.manager = DownloadManager(
            library = library,
            files = DownloadFiles(File(context.filesDir, "downloads").toOkioPath()) { Uri.fromFile(it.toFile()).toString() },
            resolve = { track -> SenadaSources.streams.resolve(track, saveData = false) },
            http = SenadaSources.http,
            scope = scope,
            fileSystem = FileSystem.SYSTEM,
        )
        return library
    }
}

/** Database library di penyimpanan privat aplikasi. */
private fun libraryDriver(context: Context): SqlDriver =
    AndroidSqliteDriver(SenadaDatabase.Schema, context, LIBRARY_DATABASE)

private const val LIBRARY_DATABASE = "senada.db"
