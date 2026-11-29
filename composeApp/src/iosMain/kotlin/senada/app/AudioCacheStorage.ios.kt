package senada.app

import coil3.PlatformContext

// AVPlayer tidak punya cache disk bawaan; stream iOS belum di-cache.
internal actual fun audioCacheBytes(context: PlatformContext): Long? = null

internal actual fun clearAudioCache(context: PlatformContext) = Unit
