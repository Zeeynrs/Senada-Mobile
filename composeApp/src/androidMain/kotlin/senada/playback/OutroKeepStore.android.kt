package senada.playback

import android.content.Context
import coil3.PlatformContext

internal actual fun outroKeepStore(context: PlatformContext): OutroKeepStore {
    val prefs by lazy { context.applicationContext.getSharedPreferences("outro_keep", Context.MODE_PRIVATE) }
    return OutroKeepStore({ prefs.getString("tracks", null) }, { prefs.edit().putString("tracks", it).apply() })
}
