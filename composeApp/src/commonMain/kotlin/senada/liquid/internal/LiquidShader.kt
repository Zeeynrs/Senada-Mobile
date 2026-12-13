// Copyright 2025, Colin McKee
// SPDX-License-Identifier: Apache-2.0
// Modified for Senada: replaced the lens shader with Senada's bevel glass shader.
package senada.liquid.internal

/**
 * Clear glass with a rounded bevel. Coordinates are in pixels, local to the element.
 *
 * - `refraction`: bevel width as a fraction of the shorter side.
 * - `curve`: refraction strength in the bevel. Content is pulled inward, harder toward the edge,
 *   until it mirrors at the outermost edge.
 * - `dispersion`: how differently each color channel refracts (rainbow on the edge strip).
 * - `edge`: rim highlight strength, brightest on the side facing the top-left light.
 * - The tint and the rim cover the whole panel, so the glass stays visible over an empty background.
 * - The center is slightly magnified (`MAGNIFY`).
 */
internal const val LiquidShader = """
  uniform shader content;
  uniform float2 size;
  uniform float4 cornerRadii;
  uniform float refraction;
  uniform float curve;
  uniform float edge;
  layout(color) uniform half4 tint;
  uniform float saturation;
  uniform float dispersion;
  uniform float contrast;

  const float MAGNIFY = 0.05;
  const float SLOPE_CAP = 3.2;
  const float GRAD_STEP = 0.75;
  const float RIM_WIDTH = 3.5;
  const float BEVEL_GLOW = 0.12;

  // cornerRadii: x = bottom right, y = top right, z = bottom left, w = top left.
  float computeSdf(float2 p, float2 b, float4 r) {
    r.xy = (p.x > 0.0) ? r.xy : r.zw;
    r.x = (p.y > 0.0) ? r.x : r.y;
    float2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
  }

  half3 applyColorAdjustments(half3 color) {
    float lum = dot(color, half3(0.2126, 0.7152, 0.0722));
    color = saturate(mix(half3(lum), color, saturation));
    return saturate((color - 0.5) * contrast + 0.5);
  }

  half4 main(float2 fragCoord) {
    float minDimension = min(size.x, size.y);
    float2 halfSize = size * 0.5;
    float2 p = fragCoord - halfSize;
    float4 radii = min(cornerRadii * minDimension, float4(minDimension * 0.5));
    float sd = computeSdf(p, halfSize, radii);
    if (sd > 1.0) {
      return half4(0.0);
    }

    float2 grad = float2(
      computeSdf(p + float2(GRAD_STEP, 0.0), halfSize, radii) - computeSdf(p - float2(GRAD_STEP, 0.0), halfSize, radii),
      computeSdf(p + float2(0.0, GRAD_STEP), halfSize, radii) - computeSdf(p - float2(0.0, GRAD_STEP), halfSize, radii));
    float gradLength = length(grad);
    float2 normal = gradLength > 0.0001 ? grad / gradLength : float2(0.0, 1.0);

    float depth = max(-sd, 0.0);
    float bezel = max(refraction * minDimension, 1.0);
    float2 offset = -p * MAGNIFY;
    if (depth < bezel) {
      float z = 1.0 - depth / bezel;
      float slope = min(SLOPE_CAP, z / sqrt(max(0.0001, 1.0 - z * z)));
      offset -= normal * curve * bezel * slope;
    }

    half4 colorG = content.eval(fragCoord + offset);
    half4 colorR = content.eval(fragCoord + offset * (1.0 - dispersion));
    half4 colorB = content.eval(fragCoord + offset * (1.0 + dispersion));
    half4 fragColor = half4(colorR.r, colorG.g, colorB.b, colorG.a);

    fragColor.rgb = applyColorAdjustments(fragColor.rgb);
    fragColor = half4(fragColor.rgb * (1.0 - tint.a) + tint.rgb * tint.a, fragColor.a * (1.0 - tint.a) + tint.a);

    float light = pow(abs(dot(normal, normalize(float2(-0.6, -1.0)))), 1.5);
    float rim = 1.0 - smoothstep(0.0, RIM_WIDTH, depth);
    float band = 1.0 - smoothstep(0.0, bezel, depth);
    half glow = half(rim * edge * (0.25 + 0.75 * light) + band * BEVEL_GLOW * light);
    fragColor.rgb += glow;
    fragColor.a = min(1.0, fragColor.a + glow);

    float aaAlpha = clamp(0.5 - sd, 0.0, 1.0);
    return fragColor * aaAlpha;
  }
"""
