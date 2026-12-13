package senada.app.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.catalog.youtube.resizeGoogleArtwork

internal val HeroMinHeight: Dp = 200.dp
internal val HeroWideWidth: Dp = 600.dp

private const val COVER_HEIGHT_SCREEN_FRACTION = 0.52f
private const val ARTIST_HEIGHT_WIDTH_FACTOR = 1.05f
private const val ARTIST_HEIGHT_SCREEN_FRACTION = 0.55f
private const val FAVORITES_HEIGHT_WIDTH_FACTOR = 0.6f
private const val HERO_ARTWORK_FULL_PX = 1080
private const val HERO_ARTWORK_DATA_SAVER_PX = 544

internal fun coverHeroHeight(width: Dp, screenHeight: Dp): Dp =
    minOf(width, screenHeight * COVER_HEIGHT_SCREEN_FRACTION).coerceAtLeast(HeroMinHeight)

internal fun artistHeroHeight(width: Dp, screenHeight: Dp): Dp =
    minOf(width * ARTIST_HEIGHT_WIDTH_FACTOR, screenHeight * ARTIST_HEIGHT_SCREEN_FRACTION)
        .coerceAtLeast(HeroMinHeight)

internal fun favoritesHeroHeight(width: Dp): Dp = width * FAVORITES_HEIGHT_WIDTH_FACTOR

internal fun heroIsWide(width: Dp, screenHeight: Dp): Boolean =
    width >= HeroWideWidth || width > screenHeight

internal fun heroArtworkUrl(url: String?, dataSaver: Boolean): String? {
    val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val size = if (dataSaver) HERO_ARTWORK_DATA_SAVER_PX else HERO_ARTWORK_FULL_PX
    return resizeGoogleArtwork(clean, size)
}

internal fun detailTitleBarVisible(
    heroVisible: Boolean,
    heroScrollPx: Int,
    titleBottomPx: Int,
    barBottomPx: Int,
): Boolean = !heroVisible || (titleBottomPx > 0 && titleBottomPx - heroScrollPx <= barBottomPx)
