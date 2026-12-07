package senada.share

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toOkioPath

internal actual fun lyricCardCacheDir(context: PlatformContext): Path =
    context.cacheDir.toOkioPath() / LYRIC_CARD_CACHE_DIRECTORY
