package senada.platform.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import senada.platform.MainActivity
import senada.platform.R
import senada.widget.HomeWidgetSnapshot
import senada.widget.NOW_PLAYING_LINK
import senada.widget.WidgetCommand
import senada.widget.WidgetDailyMix

private const val LINK_REQUEST_BASE = 100
private const val COMMAND_REQUEST_BASE = 200

/** Lebar minimum (dp) tata letak lengkap; di bawahnya widget memakai versi kecil (sampul + putar). */
private const val FULL_LAYOUT_MIN_WIDTH_DP = 220f
private const val SMALL_LAYOUT_MIN_WIDTH_DP = 100f
private const val LAYOUT_MIN_HEIGHT_DP = 40f

/** Android 12+ memilih tata letak sesuai ukuran widget; versi lama selalu memakai yang lengkap. */
internal fun nowPlayingViews(context: Context, snapshot: HomeWidgetSnapshot?, covers: Map<String, Bitmap>): RemoteViews {
    val full = nowPlayingLayout(context, R.layout.widget_now_playing, snapshot, covers)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return full
    val small = nowPlayingLayout(context, R.layout.widget_now_playing_small, snapshot, covers)
    return RemoteViews(
        mapOf(
            SizeF(SMALL_LAYOUT_MIN_WIDTH_DP, LAYOUT_MIN_HEIGHT_DP) to small,
            SizeF(FULL_LAYOUT_MIN_WIDTH_DP, LAYOUT_MIN_HEIGHT_DP) to full,
        ),
    )
}

private fun nowPlayingLayout(
    context: Context,
    layout: Int,
    snapshot: HomeWidgetSnapshot?,
    covers: Map<String, Bitmap>,
): RemoteViews = RemoteViews(context.packageName, layout).apply {
    val track = snapshot?.nowPlaying
    setOnClickPendingIntent(R.id.widget_root, openLink(context, NOW_PLAYING_LINK, requestCode = 0))
    setCover(R.id.widget_cover, track?.artworkUrl?.let(covers::get))
    if (track == null) {
        setTextViewText(R.id.widget_title, snapshot?.labels?.nothingPlaying ?: context.getString(R.string.widget_app_name))
        setTextViewText(R.id.widget_subtitle, snapshot?.labels?.openApp ?: context.getString(R.string.widget_open_app))
        setViewVisibility(R.id.widget_controls, View.GONE)
        return@apply
    }
    val labels = snapshot.labels
    setTextViewText(R.id.widget_title, track.title)
    setTextViewText(R.id.widget_subtitle, track.artist)
    setViewVisibility(R.id.widget_controls, View.VISIBLE)
    setImageViewResource(R.id.widget_toggle, if (track.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play)
    setContentDescription(R.id.widget_toggle, if (track.isPlaying) labels.pause else labels.play)
    setOnClickPendingIntent(R.id.widget_toggle, command(context, WidgetCommand.Toggle))
    setContentDescription(R.id.widget_previous, labels.previous)
    setOnClickPendingIntent(R.id.widget_previous, command(context, WidgetCommand.Previous))
    setContentDescription(R.id.widget_next, labels.next)
    setOnClickPendingIntent(R.id.widget_next, command(context, WidgetCommand.Next))
    setButtonEnabled(R.id.widget_next, track.canNext)
}

private val mixTiles = listOf(
    MixTile(R.id.widget_mix_1, R.id.widget_mix_1_cover, R.id.widget_mix_1_title, R.id.widget_mix_1_subtitle),
    MixTile(R.id.widget_mix_2, R.id.widget_mix_2_cover, R.id.widget_mix_2_title, R.id.widget_mix_2_subtitle),
    MixTile(R.id.widget_mix_3, R.id.widget_mix_3_cover, R.id.widget_mix_3_title, R.id.widget_mix_3_subtitle),
)

private class MixTile(val root: Int, val cover: Int, val title: Int, val subtitle: Int)

internal fun dailyMixViews(context: Context, snapshot: HomeWidgetSnapshot?, covers: Map<String, Bitmap>): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_daily_mix).apply {
        val mixes = snapshot?.dailyMixes.orEmpty()
        setTextViewText(R.id.widget_title, snapshot?.labels?.dailyMixes ?: context.getString(R.string.widget_daily_mix_label))
        setOnClickPendingIntent(R.id.widget_root, openApp(context))
        val empty = mixes.isEmpty()
        setViewVisibility(R.id.widget_mixes, if (empty) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
        setTextViewText(R.id.widget_empty, snapshot?.labels?.noDailyMixes ?: context.getString(R.string.widget_open_app))
        mixTiles.forEachIndexed { index, tile -> bindMix(context, tile, mixes.getOrNull(index), covers) }
    }

private fun RemoteViews.bindMix(context: Context, tile: MixTile, mix: WidgetDailyMix?, covers: Map<String, Bitmap>) {
    if (mix == null) {
        setViewVisibility(tile.root, View.INVISIBLE)
        return
    }
    setViewVisibility(tile.root, View.VISIBLE)
    setCover(tile.cover, mix.artworkUrl?.let(covers::get))
    setTextViewText(tile.title, mix.title)
    setTextViewText(tile.subtitle, mix.subtitle)
    setContentDescription(tile.root, "${mix.title}, ${mix.subtitle}")
    setOnClickPendingIntent(tile.root, openLink(context, mix.url, requestCode = mix.number))
}

private fun RemoteViews.setCover(view: Int, cover: Bitmap?) {
    if (cover != null) setImageViewBitmap(view, cover) else setImageViewResource(view, R.drawable.widget_cover_placeholder)
}

/** Tombol nonaktif tetap terlihat (redup) agar susunan tombol tidak bergeser. */
private fun RemoteViews.setButtonEnabled(view: Int, enabled: Boolean) {
    setBoolean(view, "setEnabled", enabled)
    setInt(view, "setImageAlpha", if (enabled) 255 else 90)
}

private fun openApp(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(context, LINK_REQUEST_BASE - 1, intent, PendingIntent.FLAG_IMMUTABLE)
}

private fun openLink(context: Context, link: String, requestCode: Int): PendingIntent {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(
        context, LINK_REQUEST_BASE + requestCode, intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

private fun command(context: Context, command: WidgetCommand): PendingIntent {
    val intent = Intent(context, WidgetCommandReceiver::class.java).setAction(widgetCommandAction(command))
    return PendingIntent.getBroadcast(
        context, COMMAND_REQUEST_BASE + command.ordinal, intent, PendingIntent.FLAG_IMMUTABLE,
    )
}
