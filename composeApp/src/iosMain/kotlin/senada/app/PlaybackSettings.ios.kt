package senada.app

import coil3.PlatformContext
import platform.Foundation.NSUserDefaults
import senada.playback.PlaybackSettingsStore

internal actual fun playbackSettingsStore(context: PlatformContext): PlaybackSettingsStore {
    val prefs = NSUserDefaults.standardUserDefaults
    val key = "senada.playback"
    return PlaybackSettingsStore({ prefs.stringForKey(key) }, { prefs.setObject(it, forKey = key) })
}
