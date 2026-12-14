package senada.app

import androidx.compose.runtime.compositionLocalOf
import coil3.PlatformContext
import kotlinx.coroutines.flow.StateFlow

/** Satu pemantau untuk layar dan pemutar latar belakang. Status awal dianggap tidak berbayar. */
internal expect fun meteredNetwork(context: PlatformContext): StateFlow<Boolean>

internal fun dataSaverActive(enabled: Boolean, metered: Boolean) = enabled && metered

/** Menandakan mode Hemat data sedang aktif pada jaringan berbayar saat ini. */
internal val LocalDataSaverActive = compositionLocalOf { false }
