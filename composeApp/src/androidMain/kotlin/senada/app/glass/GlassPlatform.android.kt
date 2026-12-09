package senada.app.glass

import android.os.Build

internal actual fun supportsLiquidShader(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
