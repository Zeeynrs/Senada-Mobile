package senada.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import senada.app.theme.AccentChoice
import senada.app.theme.SenadaPalette
import senada.app.theme.SenadaShapes
import senada.app.theme.senadaColorScheme
import senada.app.theme.senadaTypography

private val artworkColors = ArtworkAccentCache()
private const val ACCENT_FADE_MS = 700

/** Aksen sampul asli untuk Sedang diputar, terlepas dari pilihan aksen aplikasi. */
internal val LocalArtworkAccent = compositionLocalOf<Color?> { null }

internal class AppearancePreferences(private val store: AppearanceStore) {
    var settings by mutableStateOf<Appearance?>(null)
        private set

    suspend fun restore() {
        settings = withContext(Dispatchers.Default) { store.load() }
    }

    fun selectMode(mode: ThemeMode) = update { it.copy(mode = mode) }
    fun selectAccent(accent: AccentChoice) = update { it.copy(accent = accent) }
    fun saveMobileData(enabled: Boolean) = update { it.copy(saveMobileData = enabled) }

    private fun update(change: (Appearance) -> Appearance) {
        val previous = settings ?: return
        val next = change(previous)
        if (next == previous) return
        store.save(next)
        settings = next
    }
}

@Composable
internal fun SenadaTheme(artworkUrl: String?, visible: Boolean, content: @Composable (AppearancePreferences) -> Unit) {
    val context = LocalPlatformContext.current
    val preferences = remember(context) { AppearancePreferences(appearanceStore(context)) }
    LaunchedEffect(preferences) { preferences.restore() }
    val settings = preferences.settings ?: Appearance()
    val dark = when (settings.mode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        else -> isSystemInDarkTheme()
    }
    val url = artworkUrl?.takeIf { it.isNotBlank() }
    var cover by remember(url) { mutableStateOf<Color?>(null) }
    LaunchedEffect(url, visible) {
        if (url != null && visible) cover = artworkColors.get(url) { loadArtworkAccent(context, url) }
    }
    val source = settings.accent.source(cover)
    // Warna berpindah halus saat lagu berganti, alih-alih melompat ke sampul baru.
    val fallback = if (dark) SenadaPalette.AccentDark else SenadaPalette.AccentLight
    val accent by animateColorAsState(source ?: fallback, animationSpec = tween(ACCENT_FADE_MS), label = "accent")
    val colors = remember(dark, accent) { senadaColorScheme(dark, accent) }
    CompositionLocalProvider(LocalArtworkAccent provides cover) {
        MaterialTheme(colorScheme = colors, typography = senadaTypography(), shapes = SenadaShapes) { content(preferences) }
    }
}
