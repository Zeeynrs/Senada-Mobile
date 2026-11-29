package senada.lyrics

import android.content.Context
import coil3.PlatformContext

internal actual fun lyricsSourceStore(context: PlatformContext): LyricsSourceStore {
    val prefs by lazy { context.applicationContext.getSharedPreferences("lyrics_sources", Context.MODE_PRIVATE) }
    return LyricsSourceStore({ prefs.getString("sources", null) }, { prefs.edit().putString("sources", it).apply() })
}
