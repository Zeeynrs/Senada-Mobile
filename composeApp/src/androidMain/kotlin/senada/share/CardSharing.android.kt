package senada.share

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path

/**
 * Bagikan lewat chooser `ACTION_SEND` dan simpan ke galeri lewat `MediaStore`. File dibagikan dari
 * `<cache>/lyric-cards/` melalui FileProvider updater yang sudah ada (`res/xml/updater_file_paths.xml`).
 */
@Composable
internal actual fun rememberCardSharing(): CardSharing {
    val context = LocalContext.current.applicationContext
    val pending = remember { PendingCardResults() }
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pending.share?.complete(Unit)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending.permission?.complete(granted)
    }
    return remember(shareLauncher, permissionLauncher) {
        object : CardSharing {
            override suspend fun share(file: Path, mimeType: String, text: String) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.$FILE_PROVIDER_SUFFIX", file.toFile())
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, text)
                    // ClipData membuat izin baca ikut diteruskan ke aplikasi yang dipilih dari chooser.
                    clipData = ClipData.newRawUri(null, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val result = CompletableDeferred<Unit>().also { pending.share = it }
                shareLauncher.launch(Intent.createChooser(send, null))
                result.await()
            }

            override suspend fun saveToGallery(file: Path, mimeType: String): Boolean {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !context.canWriteLegacyStorage()) {
                    val result = CompletableDeferred<Boolean>().also { pending.permission = it }
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    if (!result.await()) return false
                }
                return withContext(Dispatchers.IO) {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            saveWithMediaStore(context, file.toFile(), mimeType)
                        } else {
                            saveToLegacyStorage(context, file.toFile(), mimeType)
                        }
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                }
            }
        }
    }
}

/** Hasil launcher yang sedang ditunggu; launcher Compose hanya memberi callback. */
private class PendingCardResults {
    var share: CompletableDeferred<Unit>? = null
    var permission: CompletableDeferred<Boolean>? = null
}

/** Android 10+: tulis ke `Pictures/Senada` atau `Movies/Senada`, tersembunyi selama `IS_PENDING`. */
private fun saveWithMediaStore(context: Context, source: File, mimeType: String) {
    val video = mimeType.startsWith("video/")
    val collection = if (video) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${galleryDirectory(video)}/$GALLERY_FOLDER")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = checkNotNull(resolver.insert(collection, values))
    try {
        val output = checkNotNull(resolver.openOutputStream(uri))
        output.use { out -> source.inputStream().use { it.copyTo(out) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        // Jangan tinggalkan entri galeri kosong yang tertunda.
        runCatching { resolver.delete(uri, null, null) }
        throw e
    }
}

/** Android 8–9: salin ke folder publik lalu minta pemindai media mendaftarkannya. */
@Suppress("DEPRECATION")
private fun saveToLegacyStorage(context: Context, source: File, mimeType: String) {
    val directory = File(Environment.getExternalStoragePublicDirectory(galleryDirectory(mimeType.startsWith("video/"))), GALLERY_FOLDER)
    check(directory.isDirectory || directory.mkdirs())
    val target = File(directory, source.name)
    try {
        source.copyTo(target, overwrite = true)
    } catch (e: Exception) {
        target.delete()
        throw e
    }
    MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mimeType), null)
}

private fun galleryDirectory(video: Boolean): String =
    if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES

private fun Context.canWriteLegacyStorage(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

internal actual fun encodePng(image: ImageBitmap): ByteArray {
    val out = ByteArrayOutputStream()
    check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out))
    return out.toByteArray()
}

/** Otoritas FileProvider updater, yang juga melayani `<cache>/lyric-cards/`. */
private const val FILE_PROVIDER_SUFFIX = "updater.fileprovider"

private const val GALLERY_FOLDER = "Senada"
