package senada.platform

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import senada.playback.SampleAudioSelection

/**
 * Cache disk untuk stream YouTube Music: lagu yang diulang tidak diunduh lagi, dan awal lagu berikutnya
 * sudah tersedia sebelum diputar. Ukurannya dibatasi; lagu yang paling lama tidak diputar dihapus lebih dulu.
 * Satu [SimpleCache] per proses, karena foldernya dikunci oleh instance yang membukanya.
 */
@OptIn(UnstableApi::class)
internal object AudioCache {
    private const val MAX_BYTES = 512L * 1024 * 1024

    /** Sekitar satu menit audio Opus/AAC biasa: cukup untuk mulai instan tanpa membuang banyak kuota. */
    private const val PRELOAD_BYTES = 1_536L * 1024
    private const val DIRECTORY = "audio_cache"
    private const val TAG = "SenadaAudioCache"

    @Volatile
    private var cache: SimpleCache? = null
    private val preloadExecutor = Executors.newSingleThreadExecutor { Thread(it, "senada-audio-preload") }
    @Volatile
    private var preloading: CacheWriter? = null

    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, DIRECTORY),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { cache = it }
    }

    /** Membaca dari cache bila ada; kegagalan cache tidak menggagalkan pemutaran, cukup baca dari jaringan. */
    fun dataSourceFactory(context: Context): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache(context))
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context.applicationContext))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Membuka cache di latar belakang saat aplikasi mulai, agar lagu pertama tidak menunggu pemindaian folder. */
    fun warmUp(context: Context) {
        preloadExecutor.execute {
            try {
                cache(context)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Audio cache unavailable", e)
            }
        }
    }

    /** Mengisi awal [selection] ke cache di latar belakang; preload sebelumnya dibatalkan. Dipanggil dari main thread. */
    fun preload(context: Context, selection: SampleAudioSelection) {
        val key = selection.cacheKey ?: return
        preloading?.cancel()
        val spec = DataSpec.Builder().setUri(selection.uri).setKey(key).setLength(PRELOAD_BYTES).build()
        val writer = CacheWriter(dataSourceFactory(context).createDataSource(), spec, null, null)
        preloading = writer
        preloadExecutor.execute {
            try {
                writer.cache()
            } catch (e: IOException) {
                // Termasuk pembatalan; lagu tetap bisa diputar langsung dari jaringan.
                Log.d(TAG, "Preload stopped: ${e.message}")
            } catch (e: RuntimeException) {
                Log.w(TAG, "Preload failed", e)
            }
        }
    }

    fun sizeBytes(context: Context): Long = cache(context).cacheSpace

    /** Dijalankan di antrean preload, jadi preload yang sedang menulis selesai atau batal lebih dulu. */
    fun clear(context: Context) {
        preloading?.cancel()
        preloadExecutor.submit {
            val opened = cache(context)
            opened.keys.toList().forEach(opened::removeResource)
        }.get()
    }
}
