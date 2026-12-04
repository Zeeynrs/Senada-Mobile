package senada.app

import android.content.Context
import coil3.PlatformContext
import senada.playback.PlaybackSettingsStore

internal actual fun playbackSettingsStore(context: PlatformContext): PlaybackSettingsStore {
    val prefs by lazy { context.applicationContext.getSharedPreferences("playback", Context.MODE_PRIVATE) }
    return PlaybackSettingsStore({ prefs.getString("settings", null) }, { prefs.edit().putString("settings", it).apply() })
}
