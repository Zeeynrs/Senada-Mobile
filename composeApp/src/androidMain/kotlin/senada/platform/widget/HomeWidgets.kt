package senada.platform.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import senada.app.AndroidResourceHolder
import senada.playback.PlaybackController
import senada.widget.HomeWidgetSnapshot
import senada.widget.startHomeWidgets

private const val PREFS = "home_widgets"
private const val SNAPSHOT_KEY = "snapshot"
private const val COVER_PX = 240
private const val COVER_RADIUS_PX = 28f
private const val COVER_TIMEOUT_MS = 8_000L

/**
 * Widget layar utama Android. Snapshot disimpan di preferensi agar widget bisa digambar ulang oleh
 * sistem (setelah reboot atau saat widget baru ditambahkan) tanpa menyalakan pemutar.
 */
internal object HomeWidgets {
    private val mutex = Mutex()
    private var started = false

    /** Sampul terakhir per URL; tombol putar/jeda tidak perlu memuat ulang gambar yang sama. */
    private var covers: Map<String, Bitmap> = emptyMap()

    fun start(context: Context, playback: PlaybackController) {
        if (started) return
        started = true
        val app = context.applicationContext
        // Label widget dibaca dari resource Compose; proses bisa mulai dari layanan tanpa UI.
        AndroidResourceHolder.register(app)
        startHomeWidgets(app, playback, MainScope()) { snapshot -> publish(app, snapshot) }
    }

    private suspend fun publish(context: Context, snapshot: HomeWidgetSnapshot) {
        withContext(Dispatchers.IO) {
            prefs(context).edit().putString(SNAPSHOT_KEY, snapshot.toJson()).apply()
        }
        refresh(context, snapshot)
    }

    /** Menggambar ulang semua widget dari snapshot tersimpan; dipakai oleh provider. */
    suspend fun refreshFromStore(context: Context) {
        val stored = withContext(Dispatchers.IO) { prefs(context).getString(SNAPSHOT_KEY, null) }
        refresh(context, stored?.let(HomeWidgetSnapshot::fromJson))
    }

    private suspend fun refresh(context: Context, snapshot: HomeWidgetSnapshot?) = mutex.withLock {
        val manager = AppWidgetManager.getInstance(context)
        val nowPlayingIds = manager.idsOf<NowPlayingWidgetProvider>(context)
        val dailyMixIds = manager.idsOf<DailyMixWidgetProvider>(context)
        if (nowPlayingIds.isEmpty() && dailyMixIds.isEmpty()) return@withLock

        val urls = buildList {
            if (nowPlayingIds.isNotEmpty()) add(snapshot?.nowPlaying?.artworkUrl)
            if (dailyMixIds.isNotEmpty()) snapshot?.dailyMixes?.forEach { add(it.artworkUrl) }
        }.filterNotNull().distinct()
        covers = loadCovers(context, urls)

        if (nowPlayingIds.isNotEmpty()) {
            manager.updateAppWidget(nowPlayingIds, nowPlayingViews(context, snapshot, covers))
        }
        if (dailyMixIds.isNotEmpty()) {
            manager.updateAppWidget(dailyMixIds, dailyMixViews(context, snapshot, covers))
        }
    }

    private suspend fun loadCovers(context: Context, urls: List<String>): Map<String, Bitmap> = coroutineScope {
        val previous = covers
        urls.map { url ->
            async { previous[url]?.let { url to it } ?: loadCover(context, url)?.let { url to it } }
        }.awaitAll().filterNotNull().toMap()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

private inline fun <reified T> AppWidgetManager.idsOf(context: Context): IntArray =
    getAppWidgetIds(ComponentName(context, T::class.java))

private suspend fun loadCover(context: Context, url: String): Bitmap? = try {
    withTimeoutOrNull(COVER_TIMEOUT_MS) {
        val request = ImageRequest.Builder(context).data(url)
            .size(COVER_PX).scale(Scale.FILL).precision(Precision.INEXACT)
            .allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
        (result?.image as? BitmapImage)?.bitmap?.let(::roundedSquare)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    // Sampul hanya hiasan: widget tetap diperbarui dengan gambar bawaan.
    null
}

/** Memotong tengah sampul menjadi persegi bersudut bulat; RemoteViews tidak bisa memotong gambar. */
private fun roundedSquare(source: Bitmap): Bitmap {
    val side = minOf(source.width, source.height, COVER_PX)
    val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val scale = side.toFloat() / minOf(source.width, source.height)
    val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        val matrix = android.graphics.Matrix()
        matrix.setScale(scale, scale)
        matrix.postTranslate(
            (side - source.width * scale) / 2f,
            (side - source.height * scale) / 2f,
        )
        setLocalMatrix(matrix)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    Canvas(output).drawRoundRect(RectF(0f, 0f, side.toFloat(), side.toFloat()), COVER_RADIUS_PX, COVER_RADIUS_PX, paint)
    return output
}
