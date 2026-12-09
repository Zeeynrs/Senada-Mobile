# Fondasi Liquid Glass Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Senada dark-only with white as its only marker color, replace Haze with Senada's own liquid-glass engine (`senada.liquid`), add shared glass components, and move the dock, mini player, switches, Audio Lab sliders, and sheets onto them. No screen layout changes.

**Architecture:**
- **Engine.** `senada.liquid` is a vendored copy of fletchmckee/liquid 1.1.0 with Senada's AGSL/SkSL shader. It is taken from the local spike branch.
- **Components.** `senada.app.glass` holds:
  - `GlassStyle`, the only place glass numbers live;
  - `LocalLiquidState`, provided by `AppShell` over the tab content;
  - `GlassPanel`, `GlassIconButton`, `GlassTabBar` (sliding lens), `GlassSwitch`, `GlassSlider`, and `GlassSheet`.
- **Solid mode.** Every component falls back to a solid panel when "Kurangi transparansi" is on or no `LocalLiquidState` is present.
- **Now Playing.** It provides `LocalLiquidState = null`, so sheets opened from it are solid.
- **Theme.** It loses `ThemeMode` and `AccentChoice`. The app scheme is fixed: `primary` white. Only Now Playing still passes the cover color.

**Tech Stack:** Kotlin Multiplatform 2.2.21, Compose Multiplatform 1.9.3, Material 3, AGSL `RuntimeShader` (Android 13+), Skia `RuntimeEffect` (iOS), kotlinx.serialization.json, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-fondasi-liquid-glass-design.md`

## Global Constraints

**Branch and commits**
- Work on a new branch `feat/liquid-glass-foundation` from `origin/main`, in a separate worktree. The first commit adds the spec and this plan.
- Commits use the conventional format (`feat:`, `refactor:`, `test:`, `chore:`), with no Co-Authored-By.

**Local build environment**
- System Java 27 crashes the Kotlin compiler. Run Gradle with `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If the worktree has no `local.properties`, create it with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Use forward slashes.
- Test command from the repo root: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`. Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS sources can't be compiled on Windows. CI on the PR is the iOS check.

**Glass values (from the spec), defined in `GlassStyle` only**

| Kind | `refraction` | `curve` | `dispersion` | `edge` | `tint` |
|---|---|---|---|---|---|
| `Panel` | 0.2 | 0.5 | 0.1 | 0.55 | none |
| `Lens` | 0.22 | 0.6 | 0.12 | 0.7 | none |
| `Sheet` | 0.12 | 0.45 | 0.08 | 0.55 | black 60% |

`frost` is always 0.

**Solid mode**
- Panel `#1D1F23` (`SenadaPalette.DarkSurfaceHigh`), border white 8%, no shader.
- Sheets in solid mode use `#1D1F23` at 92%.

**Lens**
- Width 90 dp. Height is the bar height + 6 dp.
- Motion: `spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)`.
- Stretch: `stretch = min(0.28, |velocity| / 2600 dp/s)`. Width becomes `× (1 + stretch)`, height becomes `× (1 − stretch × 0.25)`.
- Its edge goes at most 3 dp outside the bar.

**Other values**
- `GlassIconButton` press scale: 1.06 with `dampingRatio` 0.6. Touch target ≥ 48 dp.
- Text shadow on glass: black 35%, blur 6 dp, no offset.
- Sheet top corners 32 dp. Handle white 40%.
- `Favorite` stays `#FF5A6E`. The teal `#67CDB1` must not appear anywhere.

**Copy and code rules**
- Every user-facing string goes in both `composeResources/values/strings.xml` (EN) and `values-id/strings.xml` (ID).
- Files under 800 lines, functions under 50 lines.
- Keep the Apache-2.0 headers in every `senada.liquid` file. Files Senada changes carry a `// Modified for Senada: …` line.

**Emulator**
- Use the AVD `senada_jank` (Android 14). Start it only if no emulator is running. Don't restart a running one.
- In Git Bash, set `MSYS_NO_PATHCONV=1` before running `adb` with `/sdcard` paths.

## Review Focus

1. **Settings saved by the current release**: version 3 JSON with `"mode":"Light"` and `"accent":"rose"`. Expected: the app opens dark, and crossfade, lyrics, language, cover radius, full-view theme, and `glass` keep their values. Test in Task 2: `versionThreeSettingsWithLightModeKeepEveryOtherSetting`.
2. **Very old settings** (version 1 with `followCover`, version 2 with an accent key that no longer exists). Expected: they still load, and `saveMobileData` is kept. Test in Task 2: `versionOneAndTwoSettingsStillLoad`.
3. **A glass component with no `LocalLiquidState`** (sheet opened from Now Playing, previews). Expected: a solid panel, never a crash or an empty or transparent box. Test in Task 3: `missingLiquidStateRendersSolid`.
4. **Search active, or the dock collapsed.** Expected: the lens is invisible and never drawn on a 56 dp circle. Test in Task 4: `lensHiddenWhenNothingSelectedOrCompact`.
5. **Text or icons drawn on `primary` with a hard-coded white color** become invisible now that `primary` is white. Expected: content on `primary` uses `onPrimary` (black). Test in Task 2: `contentOnPrimaryHasContrast`, plus the grep step in Task 2.

---

### Task 1: Bring in `senada.liquid` and record the baseline

**Files:**
- Create, copied from commit `8c75e96` (local branch `spike/liquid-glass-dock`):
  - `composeApp/src/commonMain/kotlin/senada/liquid/**`, including `LICENSE-liquid.txt` and `README.md`;
  - `composeApp/src/androidMain/kotlin/senada/liquid/internal/LiquidBackupElement.android.kt`;
  - `composeApp/src/androidMain/kotlin/senada/liquid/internal/LiquidElement.android.kt`;
  - `composeApp/src/iosMain/kotlin/senada/liquid/internal/LiquidElement.ios.kt`.
- Modify: `LiquidBackupElement.android.kt`, so the rim stays about 1 dp whatever `edge` is.
- Test: `composeApp/src/commonTest/kotlin/senada/liquid/LiquidDefaultsTest.kt`

**Interfaces:**
- Produces:
  - `senada.liquid.rememberLiquidState(): LiquidState`;
  - `Modifier.liquefiable(state: LiquidState)`;
  - `Modifier.liquid(state: LiquidState, block: LiquidScope.() -> Unit = {})`;
  - `LiquidScope` with `refraction`, `curve`, `dispersion`, `edge`, `tint`, `saturation`, `contrast`, `frost`, and `shape`.

- [ ] **Step 0: Prepare the branch.**
  - `git worktree add ../Senada-Mobile-glass -b feat/liquid-glass-foundation origin/main`.
  - Copy the spec and this plan from `C:/Users/adity/orca/Senada-Mobile/docs/superpowers/` into the worktree.
  - Commit: `docs: spec and plan for liquid glass foundation`.
- [ ] **Step 1: Record the baseline before any change.**
  1. Build and install the debug APK from this untouched branch.
  2. Open Home with a song in the mini player.
  3. Run `adb shell dumpsys gfxinfo io.github.zeeynrs.senada reset`.
  4. Do 6 swipes up and down: `adb shell input swipe 540 1700 540 600 400`, then the reverse.
  5. Save `adb shell dumpsys gfxinfo io.github.zeeynrs.senada` to `docs/superpowers/plans/liquid-glass-baseline.txt` (not committed; keep it for Task 8).
- [ ] **Step 2: Copy the files.** Use `git checkout 8c75e96 -- <paths>`, with only the paths listed above. Do not take `senada/spike/**` or the `AndroidManifest.xml` change.
- [ ] **Step 3: Write the failing test** `LiquidDefaultsTest.defaultsMatchSenadaShader`. It builds the internal scope implementation with its default constructor, then asserts:
  - `refraction == 0.22f`;
  - `curve == 0.5f`;
  - `dispersion == 0.1f`;
  - `edge == 0.55f`;
  - `frost == 0.dp`.

  Run it. It must fail until the copy compiles in this worktree.
- [ ] **Step 4: Fix the backup rim.** Wherever `LiquidBackupElement` turns `edge` into a stroke width, use a fixed 1 dp stroke when `edge > 0f`. Add `// Modified for Senada: …` to the file.
- [ ] **Step 5: Run the tests and the build.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.liquid.*" :composeApp:assembleDebug`. Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: add senada.liquid glass engine (Liquid 1.1.0 with Senada shader)`

### Task 2: Dark-only theme, white marker, and settings migration

**Files:**
- Modify:
  - `app/theme/SenadaTokens.kt`
  - `app/Theme.kt`
  - `app/AppearanceStore.kt`
  - `app/AppearanceViews.kt`
  - `app/nowplaying/NowPlayingTheme.kt`
  - `app/nowplaying/NowPlayingSheets.kt` (around line 114)
  - `app/nowplaying/VinylNowPlaying.kt` (around line 74)
  - `app/nowplaying/SleepTimerButton.kt` (around line 64)
  - `values/strings.xml`, `values-id/strings.xml`
- Delete: `app/theme/AccentChoice.kt`, `app/AccentPicker.kt`, `commonTest/.../theme/AccentChoiceTest.kt`
- Test (modify):
  - `commonTest/.../app/AppearanceTest.kt`
  - `commonTest/.../theme/SenadaTokensTest.kt`
  - `SenadaSwitchTest.kt`, `CollectionHeaderTest.kt`, `AppLanguageTest.kt`, `nowplaying/VinylTest.kt`, `nowplaying/NowPlayingTest.kt`

All paths are under `composeApp/src/commonMain/kotlin/senada/` unless they start with `commonTest` or `values`.

**Interfaces:**
- Produces:
  - `internal fun senadaColorScheme(accent: Color? = null): ColorScheme`;
  - `Appearance` without `mode` or `accent`;
  - `AppearancePreferences` without `selectMode`, `selectAccent`, or `setFollowCover`;
  - `AppearanceStore.save()` writes `"version": 4`.
- Unchanged and still provided by `SenadaTheme`: `LocalArtworkAccent` (the cover color).

- [ ] **Step 1: Write the failing tests.**

  In `AppearanceTest`:
  - `versionThreeSettingsWithLightModeKeepEveryOtherSetting`: version 3 JSON with `mode:"Light"`, `accent:"rose"`, `crossfadeSeconds:7`, `language:"id"`, `coverRadius:20`, `glass:false`, and `fullViewTheme:"vinyl"`. Assert that every one of those non-theme fields round-trips into `Appearance`.
  - `versionOneAndTwoSettingsStillLoad`: v1 `{"version":1,"mode":"Dark","followCover":true,"saveMobileData":true}`, and v2 with `"accent":"no-such-key"`. Both give `saveMobileData == true`.
  - `versionFourWithoutModeOrAccentLoads`: JSON written by the new `save()` loads back equal to the original `Appearance`.
  - `saveWritesNoThemeKeys`: the saved JSON has no `mode`, `accent`, or `followCover`, and has `"version":4`.
  - `corruptSettingsFallBackToDefaults`: `"{not json"` gives `Appearance()`.

  In `SenadaTokensTest`:
  - `appSchemeIsDarkWithWhiteMarker`: `senadaColorScheme()` gives `primary == Color.White`, `onPrimary == Color.Black`, `background == SenadaPalette.DarkBackground`, and `secondary == Color.White.copy(alpha = 0.7f)`.
  - `contentOnPrimaryHasContrast`: `contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f`.
  - `nowPlayingFallsBackToWhiteNotTeal`: `nowPlayingColorScheme(null).primary == Color.White`. With a cover, `primary == accessibleAccent(cover, DarkBackground)`.
  - `noTealAnywhere`: neither scheme contains `Color(0xFF67CDB1)` in `primary`, `secondary`, or `tertiary`.
- [ ] **Step 2: Run them to see them fail.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.AppearanceTest" --tests "senada.app.theme.SenadaTokensTest"`. Expected: compile FAIL.
- [ ] **Step 3: Change the scheme.**
  - Remove the `Light*` and `AccentLight` palette entries.
  - `senadaColorScheme(accent: Color? = null)`:
    - `primary` is `accent?.let { accessibleAccent(it, DarkBackground) } ?: Color.White`;
    - `onPrimary` is `textOnAccent(primary)`;
    - `secondary` and `tertiary` are white 70%;
    - the dark surfaces and text stay as today.
  - `nowPlayingColorScheme(accent)` calls `senadaColorScheme(accent)`.
- [ ] **Step 4: Simplify `SenadaTheme`.**
  - Drop `dark`, `isSystemInDarkTheme`, `settings.accent`, and the accent animation.
  - Keep loading `cover` into `LocalArtworkAccent`.
  - The scheme is `remember { senadaColorScheme() }`.
- [ ] **Step 5: Migrate the store.**
  - `load()` reads `version`:
    - 1 or 2 gives `Appearance(saveMobileData = …)`;
    - 3 or 4 parses every field as today, without `mode` or `accent`;
    - anything else gives `Appearance()`.
  - `mode`, `accent`, and `followCover` are never required. When present, they are ignored.
  - `save()` writes version 4 without those keys.
  - Delete `ThemeMode`, `AccentChoice`, `AccentPicker`, and the preference methods.
- [ ] **Step 6: Settings UI.**
  - In `AppearanceViews`, remove the theme and accent sections.
  - The existing glass switch becomes **"Reduce transparency" / "Kurangi transparansi"**, with the subtitle **"Glass becomes solid panels" / "Kaca menjadi panel padat"**. It shows `checked = !settings.glass` and calls `setGlass(!it)`.
  - Remove the now-unused strings `appearance_theme_*`, `appearance_accent_*`, and the `ThemeMode` labels from both string files.
- [ ] **Step 7: Now Playing "on" icons.** At the three sites listed in Files, when the icon is in its active state and `MaterialTheme.colorScheme.primary == Color.White`, draw a 20% white circle behind it, the size of the existing touch area.
- [ ] **Step 8: Fix the remaining callers and tests.**
  - Update every `senadaColorScheme(dark = …, accent = …)` call in tests to the new signature.
  - Delete the light-theme and accent-choice cases.
  - Grep `commonMain` for `Color.White` or `Color(0xFFFFFFFF)` used as content color inside a `background(...primary...)` or a `Button` with primary container colors, and switch those to `onPrimary`.
- [ ] **Step 9: Run all tests and the build.** `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: PASS and BUILD SUCCESSFUL. Then `git grep -n "67CDB1\|ThemeMode\|AccentChoice" -- composeApp/src` must return nothing.
- [ ] **Step 10: Commit.** `feat: dark-only theme with white marker, drop accent picker`

### Task 3: `GlassStyle`, `LocalLiquidState`, and `GlassPanel`

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassStyle.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassPanel.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassPlatform.kt` (expect)
  - `composeApp/src/androidMain/kotlin/senada/app/glass/GlassPlatform.android.kt`
  - `composeApp/src/iosMain/kotlin/senada/app/glass/GlassPlatform.ios.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/glass/GlassStyleTest.kt`

**Interfaces:**
- Consumes: `senada.liquid.*` (Task 1), `LocalSenadaLook.current.glass` (existing).
- Produces:
  - `internal enum class GlassKind { Panel, Lens, Sheet }`.
  - `internal data class GlassValues(val refraction: Float, val curve: Float, val dispersion: Float, val edge: Float, val tint: Color)`.
  - `internal object GlassStyle`, with:
    - `fun values(kind: GlassKind): GlassValues`;
    - `val solidFill`, `val solidBorder`, `val solidSheetFill`;
    - `val backupTint: Color`: black 45% (Android 12 and below);
    - `val contentShadow: Shadow`.
  - `internal enum class GlassRendering { Liquid, Solid }`.
  - `internal fun glassRendering(transparencyOn: Boolean, hasLiquidState: Boolean): GlassRendering`.
  - `internal val LocalLiquidState: ProvidableCompositionLocal<LiquidState?>`, defaulting to `null`.
  - `internal expect fun supportsLiquidShader(): Boolean`: Android `SDK_INT >= 33`, iOS `true`.
  - `@Composable internal fun GlassPanel(shape: Shape, modifier: Modifier = Modifier, kind: GlassKind = GlassKind.Panel, content: @Composable BoxScope.() -> Unit)`.

- [ ] **Step 1: Write the failing tests.**
  - `panelLensSheetValuesMatchSpec`: assert the exact table values from Global Constraints for each `GlassKind`.
  - `missingLiquidStateRendersSolid`: `glassRendering(transparencyOn = true, hasLiquidState = false) == Solid`.
  - `reduceTransparencyRendersSolid`: `glassRendering(false, true) == Solid`.
  - `liquidWhenAllowed`: `glassRendering(true, true) == Liquid`.
- [ ] **Step 2: Run them to see them fail.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.glass.GlassStyleTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement `GlassStyle`, `glassRendering`, `LocalLiquidState`, and the expect/actual.**
- [ ] **Step 4: Implement `GlassPanel`.**
  - **Liquid:** `Modifier.liquid(state) { shape; refraction; curve; dispersion; edge; tint = if (supportsLiquidShader()) values.tint else GlassStyle.backupTint; frost = 0.dp }`, then the content.
  - **Solid:** `clip(shape)`, a `background` of `solidFill` (or `solidSheetFill` for `Sheet`), and a 1 dp `solidBorder`.
  - **Both modes:** provide `LocalContentColor = Color.White`, and merge `LocalTextStyle` with `shadow = GlassStyle.contentShadow`.
- [ ] **Step 5: Run the tests and the build.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.glass.*" :composeApp:assembleDebug`. Expected: PASS.
- [ ] **Step 6: Commit.** `feat: add GlassStyle, LocalLiquidState and GlassPanel`

### Task 4: Lens geometry, `GlassTabBar`, and `GlassIconButton`

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/glass/LensGeometry.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassTabBar.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassIconButton.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/glass/LensGeometryTest.kt`

**Interfaces:**
- Consumes: `GlassPanel`, `GlassKind`, `GlassStyle`, `LocalLiquidState` (Task 3).
- Produces:
  - `internal fun lensStretch(velocityDpPerSecond: Float): Float`.
  - `internal fun lensSize(baseWidth: Dp, baseHeight: Dp, stretch: Float): DpSize`.
  - `internal fun lensCenterX(target: Dp, lensWidth: Dp, barWidth: Dp, overflow: Dp = 3.dp): Dp`. The bar starts at 0.
  - `internal fun lensAlphaTarget(selectedIndex: Int?, compact: Boolean): Float`.
  - `@Composable internal fun GlassTabBar(tabCount: Int, selectedIndex: Int?, onSelect: (Int) -> Unit, compact: Boolean, modifier: Modifier = Modifier, tab: @Composable (index: Int, selected: Boolean) -> Unit)`.
  - `@Composable internal fun GlassIconButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier, selected: Boolean = false, size: Dp = 64.dp, content: @Composable () -> Unit)`. When selected it uses `GlassKind.Lens`; otherwise `Panel`.

- [ ] **Step 1: Write the failing tests.**
  - `stretchIsZeroAtRest`: `lensStretch(0f) == 0f`.
  - `stretchGrowsWithSpeedInBothDirections`: `lensStretch(520f) == 0.2f` and `lensStretch(-520f) == 0.2f`, from `min(0.28, |v| / 2600)`.
  - `stretchIsCappedAt028`: `lensStretch(100_000f) == 0.28f`.
  - `lensSizeFollowsStretch`: `lensSize(90.dp, 70.dp, 0.2f) == DpSize(108.dp, 66.5.dp)`.
  - `lensClampedAtBothEnds`: `lensCenterX(target = 10.dp, lensWidth = 90.dp, barWidth = 300.dp) == 42.dp`, and `lensCenterX(295.dp, 90.dp, 300.dp) == 258.dp`.
  - `lensHiddenWhenNothingSelectedOrCompact`: `lensAlphaTarget(null, false) == 0f`, `lensAlphaTarget(1, true) == 0f`, `lensAlphaTarget(1, false) == 1f`.
- [ ] **Step 2: Run them to see them fail.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.glass.LensGeometryTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement `LensGeometry.kt`.**
- [ ] **Step 4: Implement `GlassTabBar`.**
  - **Bar:** a `GlassPanel(CircleShape)` that is also `Modifier.liquefiable(LocalLiquidState)`, ordered liquefiable first, then liquid, exactly as in spike `LiquidLibrarySpike.kt`.
  - **Tabs:** `tab(index, selected)` slots in equal-weight cells with `Role.Tab` semantics.
  - **Lens:**
    - a sibling drawn above the bar with `GlassKind.Lens`;
    - its position comes from an `Animatable` in dp, animated with the lens spring;
    - its size comes from `lensSize(…, lensStretch(velocity))`, read in a `layout {}` block so that motion doesn't recompose;
    - its alpha comes from `animateFloatAsState(lensAlphaTarget(selectedIndex, compact))`.
  - When `LocalLiquidState` is null or the rendering is Solid, the lens is a solid pill at white 12%.
- [ ] **Step 5: Implement `GlassIconButton`.** A circular `GlassPanel` with press feedback: scale 1.06 while pressed, using the spring from Global Constraints. It has `Role.Button` and `selected` semantics, and a minimum touch target of 48 dp.
- [ ] **Step 6: Run the tests and the build.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.glass.*" :composeApp:assembleDebug`. Expected: PASS.
- [ ] **Step 7: Commit.** `feat: add GlassTabBar with sliding lens and GlassIconButton`

### Task 5: Move the shell onto glass and remove Haze

**Files:**
- Modify:
  - `app/shell/AppShell.kt` (around lines 479, 512, 781)
  - `app/shell/FloatingNavBar.kt`
  - `app/shell/MiniPlayer.kt` (around line 66)
  - `app/tabs/HomeHeroCard.kt` (around lines 289 and 533)
  - `app/nowplaying/NowPlayingScreen.kt` (around line 250)
  - `composeApp/build.gradle.kts`
  - `gradle/libs.versions.toml`
- Delete:
  - `app/shell/GlassSurface.kt`
  - `androidMain/.../shell/GlassSurface.android.kt`
  - `iosMain/.../shell/GlassSurface.ios.kt`

**Interfaces:**
- Consumes: `GlassPanel`, `GlassTabBar`, `GlassIconButton`, and `LocalLiquidState` (Tasks 3–4).
- Produces: no new API. `LocalGlassState` and `GlassSurface` no longer exist.

- [ ] **Step 1: `AppShell`.**
  - Replace `HazeState` with `rememberLiquidState()`.
  - Replace `hazeSource` with `Modifier.liquefiable(state)`.
  - Use it only when `look.glass` is true; otherwise provide `null`.
  - Provide it through `LocalLiquidState`.
- [ ] **Step 2: `FloatingNavBar`.**
  - **Expanded:** `GlassTabBar(tabCount = 3, selectedIndex = PrimaryTabs.indexOf(current).takeIf { it >= 0 }, compact = false, …)`. Tabs are icon-only, with the avatar for Profile.
    - The active tab's icon is pure white (`HomeFilled` for Home); the others are white 60%.
    - Remove `dockTabBackground`.
  - **Compact:** render the existing circle content inside `GlassPanel(CircleShape)`, with no lens.
  - `DockSearchButton` becomes `GlassIconButton(selected = selected, …)` with the Search icon, pure white when selected and white 60% when not.
- [ ] **Step 3: `MiniPlayer`.** Replace `GlassSurface(shape = CircleShape)` with `GlassPanel(CircleShape)`.
- [ ] **Step 4: `HomeHeroCard`.**
  - Give the hero its own `rememberLiquidState()`.
  - The hero image becomes `liquefiable(heroState)` when `glassEnabled`.
  - Wrap the pill in `CompositionLocalProvider(LocalLiquidState provides heroState) { GlassPanel(pillShape) { … } }`.
- [ ] **Step 5: `NowPlayingScreen`.** Wrap its content in `CompositionLocalProvider(LocalLiquidState provides null)`, so its sheets render solid (spec §3, GlassSheet).
- [ ] **Step 6: Remove Haze.**
  - Delete the GlassSurface files.
  - Remove `implementation(libs.haze)`, and the `haze` version and library entries.
  - `git grep -n "haze\|Haze\|GlassSurface\|LocalGlassState" -- composeApp gradle` must return nothing.
- [ ] **Step 7: Run all tests and the build.** `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: PASS. `DockScrollStateTest` is unchanged and still passes.
- [ ] **Step 8: Check on the emulator.**
  - The dock and mini player refract the covers while scrolling Home.
  - The lens slides between Home, Library, and Profile.
  - The lens fades when Search is active and when the dock collapses.
  - Turning on "Kurangi transparansi" makes all of them solid.

  Take screenshots for the PR.
- [ ] **Step 9: Commit.** `feat: move dock, mini player and hero pill onto liquid glass; remove Haze`

### Task 6: `GlassSwitch` and `GlassSlider`

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassSwitch.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassSlider.kt`
- Modify:
  - `app/SenadaSwitch.kt`
  - `app/audiolab/AudioLabComponents.kt` (`AudioLabHorizontalSlider`, line 252)
  - `app/audiolab/EqualizerScreen.kt` (`VerticalBandSlider`, line 319: colors only)
- Test: `commonTest/.../app/SenadaSwitchTest.kt`, `commonTest/.../app/glass/GlassControlsTest.kt`

**Interfaces:**
- Consumes: `GlassPanel`, `GlassKind.Lens`, and `LocalLiquidState` (Task 3), plus the lens spring.
- Produces:
  - `@Composable internal fun GlassSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true)`.
  - `@Composable internal fun GlassSlider(value: Float, valueRange: ClosedFloatingPointRange<Float>, step: Float, enabled: Boolean, contentDescription: String, stateDescription: String, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier)`. Same parameters as `AudioLabHorizontalSlider`.
  - `internal fun senadaSwitchColors(checked: Boolean): SenadaSwitchColors`.

- [ ] **Step 1: Write the failing tests.**
  - `switchOnIsWhiteTrackDarkThumb`: `senadaSwitchColors(true) == SenadaSwitchColors(track = Color.White, thumb = SenadaPalette.DarkBackground)`. A white thumb on a white track would be invisible, so the "on" thumb stays dark, as today.
  - `switchOffIsFaintTrackWhiteThumb`: `senadaSwitchColors(false) == SenadaSwitchColors(track = Color.White.copy(alpha = 0.16f), thumb = Color.White)`.
  - `sliderFillIsWhiteOnFaintTrack`, in `GlassControlsTest`: `glassSliderColors().fill == Color.White` and `.track == Color.White.copy(alpha = 0.2f)`.
- [ ] **Step 2: Run them to see them fail.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.SenadaSwitchTest" --tests "senada.app.glass.GlassControlsTest"`. Expected: FAIL.
- [ ] **Step 3: Implement `GlassSwitch`.**
  - Keep the current geometry: track 56×32 dp, thumb 26 dp, padding 3 dp.
  - While pressed or dragged, the thumb is drawn as a `GlassPanel(CircleShape, kind = Lens)` that is 1.3× wider, over a `liquefiable` track, with the lens spring. On release it springs back to the solid thumb color.
  - `SenadaSwitch` delegates to it.
- [ ] **Step 4: Implement `GlassSlider`.**
  - Keep the semantics and step snapping of `AudioLabHorizontalSlider`.
  - **Fill:** white. **Track:** white 20%, over a `liquefiable` track.
  - **Thumb:** a white pill 28×18 dp at rest, which becomes a `Lens` `GlassPanel` while dragged.
  - Delete `AudioLabHorizontalSlider`'s own drawing and call `GlassSlider` from it.
- [ ] **Step 5: EQ bands.** In `VerticalBandSlider`, the colors become fill white and track white 20%, with no lens.
- [ ] **Step 6: Run all tests and the build.** `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: PASS.
- [ ] **Step 7: Check on the emulator.**
  - The crossfade, Audio Lab preamp, and Sound FX sliders, and the switches in Settings, show the lens thumb while dragged.
  - The EQ bands are white.
- [ ] **Step 8: Commit.** `feat: glass switch and slider with lens thumb`

### Task 7: `GlassSheet` and the six sheets

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/glass/GlassSheet.kt`
- Modify, replacing the `ModalBottomSheet(` call:
  - `app/OverflowActionSheet.kt`
  - `app/nowplaying/FullViewThemePicker.kt`
  - `app/tabs/EditProfileSheet.kt`
  - `lyrics/LyricsOffsetSheet.kt`
  - `lyrics/LyricsSettings.kt`
  - `share/LyricCardSheet.kt`
- Test: none new. The sheet behavior is covered by `glassRendering` (Task 3) and the emulator check.

**Interfaces:**
- Consumes: `GlassPanel(kind = GlassKind.Sheet)` and `LocalLiquidState` (Task 3).
- Produces: `@Composable internal fun GlassSheet(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, sheetState: SheetState = rememberModalBottomSheetState(), content: @Composable ColumnScope.() -> Unit)`.

- [ ] **Step 1: Implement `GlassSheet`.** A `ModalBottomSheet` with:
  - `containerColor = Color.Transparent`;
  - its content wrapped in `GlassPanel(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), kind = GlassKind.Sheet)`;
  - a drag handle, white 40%;
  - the scrim unchanged.

  Read `LocalLiquidState` at the call site, before the sheet's window, and provide it again inside the content.
- [ ] **Step 2: Replace the six call sites.** Keep each sheet's existing `sheetState`, `skipPartiallyExpanded`, and `onDismissRequest` exactly as they are.
- [ ] **Step 3: Run all tests and the build.** `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: PASS.
- [ ] **Step 4: Check on the emulator.**
  - Open the ⋯ menu over Home: the sheet must refract the tab content behind it, or, if the separate window prevents that, look solid. It must never be blank or wrongly placed.
  - Open the lyrics settings sheet from Now Playing: it must be solid.

  If the sheet over Home renders wrong, make `GlassSheet` always provide `LocalLiquidState = null` (solid everywhere), and write in the PR that it was done and why (spec, Risiko).
- [ ] **Step 5: Commit.** `feat: glass bottom sheets`

### Task 8: Performance and the PR

**Files:**
- Modify only if the budget is missed: `GlassStyle.kt` and `GlassTabBar.kt`.

- [ ] **Step 1: Measure.** Repeat Task 1 Step 1 on this branch's debug APK, on the same emulator, and compare the 90th-percentile frame time with the baseline file.
- [ ] **Step 2: If p90 is more than 10% worse, step down and measure after each step.**
  1. The lens refracts only while it moves, and is a plain `Panel` pill at rest. Add `val lensRefractsOnlyWhileMoving = true` to `GlassStyle`.
  2. `Panel` `dispersion = 0f`.

  Stop at the first step that meets the budget. If it's still missed, leave the values at step 2 and report it.
- [ ] **Step 3: Verify.** Run `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: PASS.
- [ ] **Step 4: Push and open the PR.**
  - Title: `feat: liquid glass foundation`.
  - The body includes:
    - a summary;
    - the baseline and new p90/p50 numbers;
    - which degrade step was used, if any;
    - the sheet outcome from Task 7;
    - screenshots;
    - a test plan with "iPhone fisik" left unchecked, listing what to check on iOS: dock lens, sheets, switches, and Android 12 fallback if available.
  - Do not merge. The user merges after approval.
- [ ] **Step 5: Wait for CI.** Fix iOS compile failures in `senada.liquid` or `GlassPlatform.ios.kt` if CI reports them.
