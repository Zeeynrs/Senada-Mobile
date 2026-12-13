package senada.app.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import senada.app.LocalDataSaverActive
import senada.liquid.LiquidState
import senada.liquid.liquefiable

private const val FALLBACK_ICON_ALPHA = 0.5f
private const val TINT_TOP_ALPHA = 0.55f
private const val WIDE_WING_ACCENT_ALPHA = 0.25f
private val FALLBACK_ICON_SIZE = 96.dp

@Composable
internal fun HeroBackdrop(
    artworkUrl: String?,
    placeholderUrl: String?,
    fallbackIcon: ImageVector,
    height: Dp,
    wide: Boolean,
    accent: Color?,
    tint: Color? = null,
    imageAlignment: Alignment = Alignment.Center,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val background = colors.background
    val dataSaver = LocalDataSaverActive.current
    val resolvedPlaceholder = remember(placeholderUrl) { placeholderUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val resolvedUrl = remember(artworkUrl, resolvedPlaceholder, dataSaver) {
        heroArtworkUrl(artworkUrl ?: resolvedPlaceholder, dataSaver)
    }
    val hasImage = resolvedUrl != null || resolvedPlaceholder != null
    var imageLoaded by remember(resolvedUrl, resolvedPlaceholder) { mutableStateOf(false) }
    val bottomFade = remember(background) { heroBottomFadeBrush(background) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .then(if (liquidState != null) Modifier.liquefiable(liquidState) else Modifier)
            .background(background),
    ) {
        HeroBackdropBase(hasImage, imageLoaded, wide, accent, tint, colors.surfaceContainerHigh, background, fallbackIcon)
        if (hasImage) {
            HeroBackdropImages(resolvedUrl, resolvedPlaceholder, height, wide, imageAlignment) { imageLoaded = true }
        }
        Box(Modifier.fillMaxSize().background(bottomFade))
    }
}

private fun heroBottomFadeBrush(background: Color): Brush = Brush.verticalGradient(
    0.55f to Color.Transparent,
    0.78f to background.copy(alpha = 0.68f),
    0.92f to background.copy(alpha = 0.94f),
    1f to background,
)

@Composable
private fun BoxScope.HeroBackdropBase(
    hasImage: Boolean,
    imageLoaded: Boolean,
    wide: Boolean,
    accent: Color?,
    tint: Color?,
    surfaceFallback: Color,
    background: Color,
    fallbackIcon: ImageVector,
) {
    val brush = remember(hasImage, wide, accent, tint, surfaceFallback, background) {
        when {
            hasImage && wide && accent != null ->
                Brush.verticalGradient(0f to accent.copy(alpha = WIDE_WING_ACCENT_ALPHA), 1f to background)
            hasImage ->
                Brush.verticalGradient(0f to surfaceFallback, 1f to background)
            else -> {
                val top = tint?.copy(alpha = TINT_TOP_ALPHA) ?: surfaceFallback
                Brush.verticalGradient(0f to top, 1f to background)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(brush))
    if (!hasImage || !imageLoaded) {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = Color.White.copy(alpha = FALLBACK_ICON_ALPHA),
            modifier = Modifier.align(Alignment.Center).size(FALLBACK_ICON_SIZE),
        )
    }
}

@Composable
private fun BoxScope.HeroBackdropImages(
    resolvedUrl: String?,
    placeholderUrl: String?,
    height: Dp,
    wide: Boolean,
    imageAlignment: Alignment,
    onImageLoaded: () -> Unit,
) {
    val boxModifier = if (wide) {
        Modifier.size(height).align(Alignment.Center)
    } else {
        Modifier.fillMaxSize()
    }
    Box(modifier = boxModifier) {
        if (placeholderUrl != null && placeholderUrl != resolvedUrl) {
            AsyncImage(
                model = placeholderUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = imageAlignment,
                onSuccess = { onImageLoaded() },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (resolvedUrl != null) {
            AsyncImage(
                model = resolvedUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = imageAlignment,
                onSuccess = { onImageLoaded() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
