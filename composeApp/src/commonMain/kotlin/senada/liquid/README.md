# senada.liquid

A copy of [fletchmckee/liquid](https://github.com/fletchmckee/liquid) 1.1.0 (Apache-2.0, Copyright 2025 Colin McKee).
The license is in `LICENSE-liquid.txt`.

Changes for Senada:
- The package is renamed from `io.github.fletchmckee.liquid` to `senada.liquid`.
- `internal/LiquidShader.kt` is replaced with Senada's own glass shader: a rounded bevel that pulls the content inward and mirrors it at the outer edge, a slightly magnified center, rainbow only on the edge strip, and a rim lit from the top-left.
- The meaning and defaults of `refraction`, `curve`, `edge`, and `dispersion` are changed to fit that shader (see `LiquidScope`).
- The Android fallback uses a fixed 1 dp rim stroke when `edge` is positive.
