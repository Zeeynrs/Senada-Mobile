package senada.platform.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import senada.platform.PlaybackService
import senada.widget.WidgetCommand
import kotlin.coroutines.resume

private const val COMMAND_ACTION_PREFIX = "senada.widget.command."
private const val CONNECT_TIMEOUT_MS = 5_000L
private const val RELEASE_DELAY_MS = 500L

internal fun widgetCommandAction(command: WidgetCommand) = COMMAND_ACTION_PREFIX + command.id

/** Menggambar ulang dari snapshot tersimpan saat sistem meminta (widget baru, reboot, ubah ukuran). */
internal abstract class HomeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        redraw(context)

    private fun redraw(context: Context) {
        val pending = goAsync()
        MainScope().launch {
            try {
                HomeWidgets.refreshFromStore(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

internal class NowPlayingWidgetProvider : HomeWidgetProvider()

internal class DailyMixWidgetProvider : HomeWidgetProvider()

/**
 * Tombol widget dikirim lewat sesi media, sama seperti tombol notifikasi. Dengan begitu Media3 yang
 * menyalakan layanan pemutaran di latar depan, termasuk saat proses baru dimulai dari widget.
 */
internal class WidgetCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.action?.removePrefix(COMMAND_ACTION_PREFIX)?.let(WidgetCommand::parse) ?: return
        val pending = goAsync()
        val app = context.applicationContext
        MainScope().launch {
            try {
                withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connect(app) }?.let { controller ->
                    controller.send(command)
                    // Perintah dikirim tanpa menunggu balasan; beri waktu sampai sesi menerimanya.
                    delay(RELEASE_DELAY_MS)
                    controller.release()
                }
            } finally {
                pending.finish()
            }
        }
    }
}

private suspend fun connect(context: Context): MediaController? {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    return try {
        suspendCancellableCoroutine { continuation ->
            future.addListener(
                { continuation.resume(runCatching { future.get() }.getOrNull()) },
                ContextCompat.getMainExecutor(context),
            )
            continuation.invokeOnCancellation { MediaController.releaseFuture(future) }
        }
    } catch (e: CancellationException) {
        MediaController.releaseFuture(future)
        throw e
    }
}

private fun MediaController.send(command: WidgetCommand) {
    when (command) {
        WidgetCommand.Toggle -> if (playWhenReady) pause() else play()
        WidgetCommand.Play -> play()
        WidgetCommand.Pause -> pause()
        WidgetCommand.Next -> seekToNext()
        WidgetCommand.Previous -> seekToPrevious()
    }
}
