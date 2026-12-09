package senada.playback

import coil3.PlatformContext
import platform.Foundation.NSUserDefaults

internal actual fun outroKeepStore(context: PlatformContext): OutroKeepStore {
    val prefs = NSUserDefaults.standardUserDefaults
    val key = "senada.outroKeep"
    return OutroKeepStore({ prefs.stringForKey(key) }, { prefs.setObject(it, forKey = key) })
}
