package senada.catalog.dailymix

import android.content.Context
import coil3.PlatformContext

internal actual fun dailyMixStore(context: PlatformContext): DailyMixStore {
    val prefs by lazy { context.applicationContext.getSharedPreferences("daily_mix", Context.MODE_PRIVATE) }
    return DailyMixStore(
        read = { prefs.getString("cache", null) },
        write = { check(prefs.edit().putString("cache", it).commit()) },
    )
}
