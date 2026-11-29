package senada.app

import coil3.PlatformContext
import senada.platform.AudioCache

internal actual fun audioCacheBytes(context: PlatformContext): Long? = AudioCache.sizeBytes(context)

internal actual fun clearAudioCache(context: PlatformContext) = AudioCache.clear(context)
