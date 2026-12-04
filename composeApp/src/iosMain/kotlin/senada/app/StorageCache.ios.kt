package senada.app

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

internal actual fun artworkCacheDirectory(context: PlatformContext): Path {
    val cacheDir = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return cacheDir.toPath() / ARTWORK_CACHE_DIRECTORY
}

/** AVPlayer tidak menyimpan cache audio yang bisa dipakai ulang; lagu offline memakai Unduh. */
internal actual fun audioCacheControl(context: PlatformContext): AudioCacheControl? = null
