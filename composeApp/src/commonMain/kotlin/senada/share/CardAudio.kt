package senada.share

import coil3.PlatformContext
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import senada.app.SenadaSources
import senada.app.offlineDownloads
import senada.local.LocalAudioFiles
import senada.local.localFileNameOf
import senada.model.Track
import senada.offline.fetchOfflineFile

/** Hasil pencarian file audio untuk klip kartu lirik. */
internal sealed interface CardAudioResult {
    /**
     * File audio siap dibaca di [fileUri] (`file://`). [temporary] terisi bila file diunduh khusus untuk
     * kartu ini; pemanggil wajib menghapusnya setelah selesai. Null untuk file unduhan offline atau impor.
     */
    data class Ready(val fileUri: String, val temporary: Path?) : CardAudioResult

    /** Suara lagu tidak bisa diambil (misalnya offline dan belum diunduh); video dibuat tanpa suara. */
    data object Unavailable : CardAudioResult
}

/**
 * Mencari file audio untuk klip kartu lirik, berurutan: unduhan offline, file impor, lalu unduhan
 * sementara ke [tempDir]. Cache pemutar Android sengaja tidak dipakai karena membaca `SimpleCache`
 * di luar pemutar rumit, sedangkan unduhan sementara beberapa MB sudah cukup.
 */
internal class CardAudio(
    private val offlineUri: suspend (Track) -> String?,
    private val localUri: (Track) -> String?,
    private val download: suspend (Track, Path) -> Unit,
    private val tempDir: Path,
) {
    suspend fun locate(track: Track): CardAudioResult {
        offlineUri(track)?.let { return CardAudioResult.Ready(it, temporary = null) }
        localUri(track)?.let { return CardAudioResult.Ready(it, temporary = null) }
        val target = tempDir / "clip-${randomHex()}.m4a"
        return try {
            FileSystem.SYSTEM.createDirectories(tempDir)
            download(track, target)
            CardAudioResult.Ready(fileUriOf(target), temporary = target)
        } catch (e: CancellationException) {
            deleteQuietly(target)
            throw e
        } catch (_: Exception) {
            // Gagal mengambil suara bukan error buntu: pengekspor membuat video tanpa suara.
            deleteQuietly(target)
            CardAudioResult.Unavailable
        }
    }

    private fun deleteQuietly(target: Path) {
        runCatching { FileSystem.SYSTEM.delete(target, mustExist = false) }
    }
}

/** Menghubungkan [CardAudio] dengan unduhan offline, file impor, dan sumber stream yang nyata. */
internal fun cardAudio(context: PlatformContext, localFiles: LocalAudioFiles): CardAudio {
    val downloads = offlineDownloads(context)
    return CardAudio(
        offlineUri = { track -> downloads.song(track)?.audioUri },
        localUri = { track -> localFileNameOf(track)?.let(localFiles::uriFor) },
        download = { track, target ->
            // Lagu impor yang filenya hilang tidak punya stream untuk diunduh.
            check(localFileNameOf(track) == null)
            val audio = SenadaSources.streams.resolve(track)
            withContext(Dispatchers.IO) {
                fetchOfflineFile(SenadaSources.http, audio.location, target, audio.headers)
            }
        },
        tempDir = lyricCardCacheDir(context),
    )
}

/** Folder `<cache>/lyric-cards/` untuk audio dan video kartu lirik sementara. */
internal expect fun lyricCardCacheDir(context: PlatformContext): Path

internal const val LYRIC_CARD_CACHE_DIRECTORY = "lyric-cards"

private fun randomHex(): String =
    Random.nextBytes(8).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/** URI `file://` untuk path absolut, dengan karakter di luar set aman di-encode persen. */
internal fun fileUriOf(path: Path): String = buildString {
    append("file://")
    path.toString().encodeToByteArray().forEach { byte ->
        val c = (byte.toInt() and 0xff).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "/-._~") {
            append(c)
        } else {
            append('%')
            append((byte.toInt() and 0xff).toString(16).uppercase().padStart(2, '0'))
        }
    }
}
