package senada.catalog.dailymix

import coil3.PlatformContext
import platform.Foundation.NSUserDefaults

internal actual fun dailyMixStore(context: PlatformContext): DailyMixStore {
    val prefs = NSUserDefaults.standardUserDefaults
    val key = "senada.dailyMix"
    return DailyMixStore({ prefs.stringForKey(key) }, { prefs.setObject(it, forKey = key) })
}
