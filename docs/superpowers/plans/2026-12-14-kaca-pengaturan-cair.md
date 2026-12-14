# Settings glass uses the dock's liquid shader (PR 3) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On the settings and Audio Lab pages, the glass panels, pills and tiles use the same liquid glass shader as the dock and the mini player. Today they use a flat 6% white fill with a gradient rim.

**Why:** the user saw that the settings glass does not look like the navbar glass.
- **Today:** the spec (`docs/superpowers/specs/2026-12-14-pengaturan-audio-lab-design.md`, "Kaca tanpa pembiasan") turned refraction off inside the list. Two reasons were given:
  - the list is the dock's glass source, so a panel inside it can't refract it;
  - refraction over a dark background made panels vanish.
- **The second reason is outdated:** #137 fixed it. `LiquidShader` now draws the tint and the specular rim over an empty backdrop.
- **The first reason is solved by a second source:** the page background behind the list.
- **A side effect:** `GlassSwitch` activates its lens only when `LocalLiquidState` is set. Settings currently provides `null`, so its switches show no lens. With this PR they behave like switches elsewhere.

**Architecture:**
- **The second source:** `AppShell` creates a second `LiquidState`, the settings backdrop. On settings routes it draws a full-size background layer (the page colour plus `SettingsHaze`) marked `liquefiable` for that state, behind the `LazyColumn`.
- **`settingsItem` provides the backdrop** as `LocalLiquidState`, replacing `null`.
- **`SettingsGlassSurface` picks one of three looks:**
  - **Liquid:** the same shader modifier as `GlassPanel`, kind Panel;
  - **Frosted:** today's fill and rim;
  - **Solid:** Kurangi transparansi.
- **The dock is unchanged.** It still refracts the list, which now contains the shaded panels.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, `senada.liquid`, kotlin.test.

**Approaches considered:**
1. **A second backdrop source with the real shader (chosen by the user).** It looks the same as the dock. It costs one shader pass per visible panel.
2. **Painting a static imitation of the rim.** It is cheap, but it would still not match the dock.
3. **Using the list's own state.** The library excludes the nearest ancestor source, so a panel would have nothing to refract. This works by accident rather than by design.

## Global Constraints

**Branch and commits**
- Branch `feat/settings-liquid-glass` from `origin/main`, after PR 2 (#142) is merged.
- The first commit adds this plan.
- Conventional commits, no Co-Authored-By.
- PR title `feat: settings glass uses the liquid shader`. Never merge.

**Build**
- `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If missing, create `local.properties` with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`.
- Full: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.

**Don't change**
- `LiquidShader`, `GlassStyle` values, the dock, `GlassTabBar` and the mini player;
- `SettingsSliderRow`'s own `rememberLiquidState()` lens;
- `GlassSheet` (it keeps `LocalLiquidState provides null`);
- the chip colours (`SettingsChip` is not glass).

**Looks**
- **Liquid** uses exactly `GlassStyle.values(GlassKind.Panel)` (refraction 0.2, curve 0.5, dispersion 0.1, edge 1.0), with `backdropSaturation` 1.4 and `frost` 0 dp. There is no text shadow inside settings panels.
- **Frosted** is today's look: fill white 0.06, and a 1 dp 135° rim from white 0.55 through 0.10 to 0.35. It is used when glass is on but the shader is unsupported (`!supportsLiquidShader()`) or no backdrop is present.
- **Solid** is unchanged: `GlassStyle.solidFill` and `solidBorder`, used when `look.glass == false`.

**Size limits:** `AppShell.kt` must not grow by more than 10 lines; put the backdrop composable in `app/settings/`. Files under 800 lines, functions under 50.

**Performance budget**
- Measure frame stats on emulator-5554 before and after, on Pemutaran and Audio Lab: `adb -s emulator-5554 shell dumpsys gfxinfo <package> reset`, then 10 full scroll flings, then read the janky frames and the 90th percentile.
- If janky frames rise by more than 5 percentage points or the 90th percentile by more than 4 ms, stop and report with the numbers instead of opening the PR.

## Review Focus

1. **Kurangi transparansi on.** Everything is solid as before, and no shader runs.
   - Test: `settingsGlassLookSolidWhenGlassOff` (Task 1).
2. **A device without the shader** (Android below 13). It keeps today's frosted look rather than `backupTint` black 45%, which would darken every panel.
   - Test: `settingsGlassLookFrostedWithoutShader` (Task 1).
3. **Text readability over the shaded panels.** Values, descriptions and the mono labels stay readable, and the rim must not cover the first or last row's text.
   - Checked on the emulator in Task 2.
4. **Scrolling cost with several panels on screen.**
   - Checked with the performance budget in Task 2.
5. **Leaving and re-entering settings.** The backdrop source is created only on settings routes, and it detaches cleanly without leaving a stale layer when going back to Profile.
   - Checked in Task 2 by switching tabs and routes 10 times with no crash and no blank panels.

---

### Task 1: Backdrop source and the three-way settings glass

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsBackdrop.kt`
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassPanel.kt`: make the private `liquidPanel` reusable as `internal fun Modifier.liquidGlassSurface(state: LiquidState, shape: Shape, kind: GlassKind = GlassKind.Panel): Modifier`. `GlassPanel` calls it, so its behaviour is unchanged.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsGroup.kt`: `SettingsGlassSurface` picks its look with the rule below.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsChrome.kt`: `settingsItem` provides `LocalSettingsBackdrop.current` as `LocalLiquidState`. `SettingsHaze` moves inside the backdrop.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`:
    - add `val settingsBackdropState = rememberLiquidState()`, called unconditionally;
    - when `showSettingsHaze`, draw `SettingsBackdrop(listState, state)` where `SettingsHaze` is drawn today;
    - provide `LocalSettingsBackdrop` with the state when `look.glass && showSettingsHaze`, otherwise `null`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/settings/SettingsGlassLookTest.kt`

**Interfaces:**
- Produces:
  - `internal enum class SettingsGlassLook { Liquid, Frosted, Solid }`
  - `internal fun settingsGlassLook(glassOn: Boolean, hasBackdrop: Boolean, shaderSupported: Boolean): SettingsGlassLook`: Solid when `!glassOn`; Liquid when `hasBackdrop && shaderSupported`; Frosted otherwise.
  - `internal val LocalSettingsBackdrop = staticCompositionLocalOf<LiquidState?> { null }`
  - `@Composable internal fun SettingsBackdrop(listState: LazyListState, state: LiquidState?)`: a `fillMaxSize` box filled with `MaterialTheme.colorScheme.background`, containing `SettingsHaze(listState)`, and marked `liquefiable(state)` when `state != null`.

- [ ] **Step 1: Write the failing tests** in `SettingsGlassLookTest`:
  - `settingsGlassLookSolidWhenGlassOff`: `(false, true, true)` gives Solid, and `(false, false, false)` gives Solid.
  - `settingsGlassLookLiquidWithBackdropAndShader`: `(true, true, true)` gives Liquid.
  - `settingsGlassLookFrostedWithoutShader`: `(true, true, false)` gives Frosted.
  - `settingsGlassLookFrostedWithoutBackdrop`: `(true, false, true)` gives Frosted.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.settings.SettingsGlassLookTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the rule, `liquidGlassSurface`, `SettingsBackdrop` and the wiring.**
  - `SettingsGlassSurface` reads `LocalLiquidState.current` as the backdrop and `supportsLiquidShader()`.
  - In Liquid it applies `clip(shape)` plus `liquidGlassSurface(state, shape)`.
  - In Frosted and Solid it keeps today's code.
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL. The existing settings tests (`SettingsChromeTest` and the others) pass unchanged.
- [ ] **Step 5: Commit.** `feat: settings glass refracts a backdrop with the dock shader`

### Task 2: Emulator check, performance and PR

- [ ] **Step 1: Record the before numbers.** On main, before your change, measure the performance budget numbers on Pemutaran and Audio Lab. Write them down.
- [ ] **Step 2: Check the pages with your change.**
  - Install and open Pemutaran, Tampilan, Lirik, Penyimpanan, Audio Lab, Equalizer and Efek suara.
  - Every group, pill and tile shows the same bevelled specular rim as the dock and mini player at the bottom of the same screen.
  - Take one screenshot per page where a group and the mini player are both visible.
  - Switches show their lens while dragged.
- [ ] **Step 3: Check the states.**
  - With Kurangi transparansi on, everything is solid.
  - At font 200%, nothing is clipped and text is readable.
  - Back to Profile and into settings 10 times: no crash and no blank panels.
- [ ] **Step 4: Record the after numbers** with the same method. If they are over the budget, stop and report.
- [ ] **Step 5: Push and open the PR.**
  - Push and open `feat: settings glass uses the liquid shader`.
  - Include small WebP screenshots (about 540 px, at most 150 KB, no PNGs) under `docs/superpowers/evidence/settings-liquid-glass/`: Pemutaran, Audio Lab, and one solid view.
  - Put the before and after frame numbers in the description.
  - Wait for CI to be green on android and ios, then report with worker_done. Never merge.
