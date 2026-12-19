package senada.app.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.dp
import senada.app.theme.SenadaPalette

internal enum class GlassKind { Panel, Lens, Sheet }

internal data class GlassValues(
    val refraction: Float,
    val curve: Float,
    val dispersion: Float,
    val edge: Float,
    val tint: Color,
)

internal object GlassStyle {
    private val panel = GlassValues(0.26f, 0.5f, 0.1f, 1.0f, Color.Black.copy(alpha = 0.12f))
    private val lens = GlassValues(0.22f, 0.6f, 0.12f, 1.0f, Color.Unspecified)
    private val sheet = GlassValues(0.12f, 0.45f, 0.08f, 0.55f, Color.Black.copy(alpha = 0.6f))

    // Thin frost and a light dark tint, like Apple Music: colour from behind fills the glass,
    // refracted text behind it stays readable, and white text on top keeps its contrast.
    val frost = 2.dp
    val backdropSaturation = 1.6f
    val solidFill = SenadaPalette.DarkSurfaceHigh
    val solidBorder = Color.White.copy(alpha = 0.08f)
    val solidBorderWidth = 1.dp
    val solidSheetFill = solidFill.copy(alpha = 0.92f)
    val sheetCorner = 32.dp
    val sheetHandleColor = Color.White.copy(alpha = 0.4f)
    val backupTint = Color.Black.copy(alpha = 0.45f)
    val contentShadow = Shadow(color = Color.Black.copy(alpha = 0.35f), blurRadius = 6f)
    val solidLensFill = Color.White.copy(alpha = 0.12f)
    val lensOverflow = 3.dp
    val lensInset = 5.dp
    val lensPressScale = 1.3f
    val lensPressSpring = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
    val lensFollowSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 900f)
    val lensSettleSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
    val lensReleaseSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 320f)
    val lensLiquidFadeMillis = 260
    val lensMaxStretch = 0.28f
    val lensStretchVelocity = 2600f
    val lensHeightStretchFactor = 0.25f
    val lensSpring = spring<Float>(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
    val lensFadeMillis = 120
    val lensRefractsOnlyWhileMoving = true
    val iconPressScale = 1.06f
    val iconPressSpring = spring<Float>(dampingRatio = 0.6f)
    val switchTrackOff = Color.White.copy(alpha = 0.16f)
    val switchLensWidthScale = 1.3f
    val sliderTrack = Color.White.copy(alpha = 0.2f)
    val sliderLensWidthScale = 1.2f

    fun values(kind: GlassKind): GlassValues = when (kind) {
        GlassKind.Panel -> panel
        GlassKind.Lens -> lens
        GlassKind.Sheet -> sheet
    }
}

internal enum class GlassRendering { Liquid, Solid }

internal fun glassRendering(transparencyOn: Boolean, hasLiquidState: Boolean): GlassRendering =
    if (transparencyOn && hasLiquidState) GlassRendering.Liquid else GlassRendering.Solid
