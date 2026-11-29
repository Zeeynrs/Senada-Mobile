package senada.lyrics

import coil3.PlatformContext
import platform.Foundation.NSUserDefaults

internal actual fun lyricsSourceStore(context: PlatformContext): LyricsSourceStore {
    val prefs = NSUserDefaults.standardUserDefaults
    val key = "senada.lyricsSources"
    return LyricsSourceStore({ prefs.stringForKey(key) }, { prefs.setObject(it, forKey = key) })
}
