// Copyright 2025, Colin McKee
// SPDX-License-Identifier: Apache-2.0
// Modified for Senada: parameter meanings follow Senada's glass shader.
package senada.liquid

import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * Defines the configuration and visual properties available within the [liquid] effect scope,
 * enabling distortion of the sampled content.
 */
public interface LiquidScope {
  /**
   * Width of the glass bevel, as a fraction of the shorter side. Set to 0 for flat glass
   * (only the center magnification remains).
   *
   * Defaults to 0.22f. No-op on API 32 and lower.
   */
  @setparam:FloatRange(from = 0.0)
  public var refraction: Float

  /**
   * Refraction strength inside the bevel. Content is pulled inward, harder toward the edge,
   * until it mirrors at the outermost edge.
   *
   * Defaults to 0.5f. No-op on API 32 and lower.
   */
  @setparam:FloatRange(from = 0.0)
  public var curve: Float

  /**
   * Brightness of the thin rim highlight. It is brightest on the side facing the top-left light.
   * Set to `0f` to disable it.
   *
   * Defaults to 0.55f. On API 32 and lower, a value > 0f draws a similar effect, and 0f removes it.
   */
  @setparam:FloatRange(from = 0.0)
  public var edge: Float

  /**
   * Optional tint color applied to the liquid effect.
   *
   * This is mainly a convenience property if you want the effect to carry a background color without
   * needing to wrap it in a separate call to [androidx.compose.foundation.background].
   *
   * **Note:** If the alpha of the provided color is 1.0, the liquid effect will be nullified with only
   * the edge lighting being rendered if provided.
   *
   * Defaults to [Color.Unspecified]
   */
  public var tint: Color

  /**
   * Adjusts the color saturation of the content behind the liquid effect.
   *
   * Values greater than 1f create more vivid colors, while values less than 1f
   * decrease create more muted colors. A value of 0f results in grayscale.
   *
   * Defaults to 1f (no saturation change).
   */
  @setparam:FloatRange(from = 0.0)
  public var saturation: Float

  /**
   * How differently each color channel refracts, which creates the rainbow on the bevel strip.
   * Set to 0f to disable it.
   *
   * Defaults to 0.1f. No-op on API 32 and lower.
   */
  @setparam:FloatRange(from = 0.0)
  public var dispersion: Float

  /**
   * Adjusts the contrast of the content behind the liquid effect.
   *
   * Values greater than 1f increase the difference between light and dark areas,
   * while values less than 1f reduce this difference.
   *
   * Defaults to 1f (no contrast change).
   */
  @setparam:FloatRange(from = 0.0)
  public var contrast: Float

  /**
   * The blur radius applied behind the liquid effect, giving the appearance of frost.
   *
   * Useful when your [liquid] composable is expected to display text as the liquid effects alone can
   * diminish legibility.
   *
   * Defaults to 0.dp. No-op on API 30 and lower. Negative values are ignored.
   */
  public var frost: Dp

  /**
   * The shape of the effect area, defining the clipping and outline of the effect.
   *
   * It's recommended to use [CircleShape] or shapes with rounded corners for best liquid effects.
   *
   * Defaults to [CircleShape].
   */
  public var shape: Shape
}
