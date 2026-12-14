# Audio Lab: curve, presets and glass tiles (PR 2) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Audio Lab, Equalizer and Efek suara move to the approved pattern:
- a large draggable equalizer curve and preset chips on the Audio Lab page, with glass tiles below for effects, speed, timer and quality;
- the Equalizer page built around the same curve instead of ten vertical sliders;
- Efek suara as labelled glass groups.

Tapping a preset or dragging a band now turns the equalizer on.

**Architecture:**
- **Pure rules carry the tests:** curve geometry, the gesture decision, preset chip items, effect tile rows, and the auto-on rule in `AudioLabFormat.kt`.
- **One `EqualizerCurve` composable** serves both pages.
- **Shared pieces from PR 1:** all pages are built from `app/settings/` (#141).
- **Routing:** the three Audio Lab routes move from `AppShell.kt` into `ShellSettingsRoutes.kt`, next to the other settings routes.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-14-pengaturan-audio-lab-design.md` (Indonesian, already on main). This plan covers the section "Audio Lab (PR 2)", plus the Audio Lab lines in "Teks baru", "Font besar", "Tes" and "Risiko". Approved mockup: `.superpowers/brainstorm/1128-1797248850/content/pengaturan-v2.html` (the middle phone).

## Global Constraints

**Branch and commits**
- Branch `feat/audio-lab-curve` from `origin/main`.
- The first commit adds this plan. The spec is already on main.
- Conventional commits, no Co-Authored-By.
- PR title `feat: audio lab curve, presets and glass tiles`. Never merge.

**Build**
- `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If missing, create `local.properties` with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`.
- Test: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS is checked by CI on the PR.

**Hard rules**
- Use PR 1's pieces: `SettingsGroup`, the `Settings*Row`s, `SettingsPillButton`, `SettingsGlassSurface`, `SettingsBackPill`, `settingsItem` and `MonoLabel`. Every Audio Lab list item goes through `settingsItem`, so there is no refraction inside the list.
- Don't change:
  - `AudioEffects`, `AudioEffectsStore`, `AudioEffectsController`, the audio engines and `PlaybackController`;
  - the sleep timer logic (`SleepTimerMenu` is reused as is);
  - the settings pages from PR 1, beyond making `SettingsChoiceChip` reusable (Task 2).
- **The only behaviour change:** `selectPreset` and `updateBandGain` set `equalizer.enabled = true`. Turning the equalizer off is only possible with its switch.
- **Chip selection stays as today.** It follows `equalizer.presetId` through `activePreset()`. When it is `null`, a selected "Kustom" chip comes after all presets. Gains are not matched back to presets.
- **Speed stays as chips** from `SpeedChoices` (0.75, 1.0, 1.25, 1.5). There is no slider.
- **Samakan volume stays usable without full effects,** as today (the `audioEffects` controller, through `loudnessMatch`).
- **Files and functions:** files under 800 lines, and `AppShell.kt` must shrink. Functions under 50 lines.
- **Strings:** EN and ID. Delete `audiolab_title_multiline`, `audiolab_fx_multiline` and `audiolab_platform_subtitle` (nothing outside `app/audiolab/` uses them).
- **Accessibility:** touch targets at least 48 dp.
- **No debug logging.** Commit no PNGs. Screenshots are small JPEG/WebP only (about 540 px, at most 150 KB).

**Values from the spec**
- **Audio Lab page, top to bottom:**
  1. **Top row:** the back pill on the left. On the right, a "now playing" glass pill:
     - a 26 dp round cover and the title, cut to 12 characters with "…" (`truncateTitle(title, 12)`);
     - shown only when a track is current;
     - a tap calls `navigator.openNowPlaying()`;
     - its description is "Sedang diputar: <title>".
  2. **Title row:** "Audio Lab" on one line at 40 sp, as a heading. On its right, aligned to the title's bottom: a mono label "EQUALIZER" and a `GlassSwitch` that sets `equalizer.enabled`.
  3. **Unavailable notice:** `AudioLabUnavailableNotice()` when full effects are unavailable.
  4. **The curve:** edge to edge (outside the 16 dp side padding), 150 dp tall.
  5. **Preset chips:** a horizontally scrolling row. Built-ins first, then custom presets, then "Kustom" when `activePreset() == null`, then a "⋯" chip that opens Equalizer. There is no long-press delete here.
  6. **Tiles:** two columns with a 10 dp gap, radius 18 dp, on `SettingsGlassSurface`.
     - **Efek suara**, on the left and two tiles tall:
       - a mono label and a chevron; tapping the label row opens Efek suara;
       - four mini switch rows of at least 48 dp each: Bass boost, Reverb, Samakan volume, and Lewati senyap (only when `supportsSkipSilence`).
     - **Kecepatan**, top right:
       - a mono label;
       - `formatSpeed` at 24 sp ExtraBold;
       - "Nada terkunci" or "Nada ikut" (`audiolab_pitch_locked`/`audiolab_pitch_follows`);
       - a tap opens Efek suara focused on speed.
     - **Timer tidur**, bottom right: a mono label and `sleepTimerStatus(...).text`. A tap opens `SleepTimerMenu`.
     - **Kualitas audio**, full width below:
       - a Wi-Fi icon, the title and `audioQualityStatus(...).text`, plus a chevron;
       - a tap opens Playback.
  7. **Effects unavailable:**
     - the curve, the chips and the Kecepatan tile are at alpha 0.38 and disabled;
     - in the Efek suara tile only Samakan volume stays enabled;
     - Timer and Kualitas stay enabled.
- **`EqualizerCurve`**
  - **Bands:** the ten `EqPreset.FrequenciesHz`, evenly spaced. The first and last points sit 20 dp from the curve's edges.
  - **Gain range:** −12 dB at the bottom of the plot, +12 dB at the top.
  - **Drawing:**
    - guides at +6, 0 and −6 dB, white 0.08;
    - a smooth curve through the 10 points that never overshoots ±12, drawn as a 2.5 dp white line;
    - a fill under the curve from white 0.30 to 0.
  - **Points:** white circles of 10 dp. The dragged one grows to 14 dp with a white 0.35 halo.
  - **Labels:** 9 sp mono, alpha 0.5, under the bands at indices 0, 2, 4, 6 and 8 (`EqFrequencyLabels`: 31, 125, 500, 2k, 8k).
  - **Dragging:**
    - a touch picks the nearest band by x;
    - vertical movement changes its gain, snapped with `snapHalfDb`, through `updateBandGain`;
    - the curve claims the gesture only after vertical movement passes the touch slop and is larger than the horizontal movement;
    - horizontal-first gestures are left to `BackSwipe` and the list;
    - a touch that starts within 24 dp of the curve's left edge is ignored.
  - **Equalizer off:** the curve is drawn at alpha 0.45. Dragging still works and turns it on.
  - **Accessibility:** one node per band, in band order.
    - The description is `bandContentDescription(index, gain, language)`.
    - `progressBarRangeInfo(gain, -12f..12f, steps = 47)`.
    - `setProgress` snaps with `snapHalfDb` and calls `updateBandGain`.
- **Equalizer page:**
  1. The back pill (label "Audio Lab"), then the title "Equalizer" at 40 sp with a `GlassSwitch` on its right.
  2. The unavailable notice, when needed.
  3. `EqualizerCurve`, 200 dp tall.
  4. Wrapping preset chips, with a long press to delete a custom preset (the same dialog as today).
  5. Group "Preamp": a `SettingsSliderRow` from −12 to +6, step 0.5, valued with `formatDb`, and the footer `eq_preamp_hint`.
  6. A row of pills: Atur ulang (glass, `action_reset`) and Simpan preset (primary, `eq_save_preset`, with the same name dialog as today).

  `EqualizerBandCard`, `VerticalBandSlider` and `EqualizerPreampCard` are deleted.
- **Efek suara page:** the back pill (label "Audio Lab") and the title "Efek suara" (`audiolab_fx_label`) on one line at 40 sp. Then the unavailable notice, then these groups:
  1. **Reverb:** a switch; room chips Kamar/Studio/Aula/Katedral; sliders Campuran and Ukuran ruang. These controls dim when reverb is off, with today's `rememberEffectControlAlpha` rule.
  2. **Bass boost:** a switch and the slider Kekuatan.
  3. **Kecepatan & nada:** a `SettingsChoiceRow` over `SpeedChoices`, labelled with `formatSpeed`, and the Kunci nada switch with its description.
  4. **Lainnya:** Samakan volume (always enabled), and Lewati senyap (when `supportsSkipSilence`).
  - **List items:** header (index 0), then the notice when unavailable, then reverb, bass, speed, and the others. So `soundFxSpeedItemIndex(true) == 3` and `soundFxSpeedItemIndex(false) == 4`.
- **Font scale ≥ 1.5:** the tiles become one column, and the Audio Lab title and the Equalizer switch stack vertically.

## Review Focus

1. **A user who had switched the equalizer off taps a preset or drags a band.**
   - Expected: it turns on and is audible, and the switches on both pages show "on".
   - Tests: `selectPresetTurnsEqualizerOn` and `updateBandGainTurnsEqualizerOn` (Task 1). Checked in Task 5.
2. **Scrolling the Audio Lab page with a finger that starts on the curve.** A mostly vertical, slow drag edits a band (as designed). A quick fling is the risk. Swiping right from the left edge must still go back.
   - Tests: `gestureClaimsOnlyVerticalPastSlop` and `leftEdgeIsIgnored` (Task 1). Checked on the emulator in Task 5, step 2.
3. **Full effects unavailable** (an iPhone or a device without effects).
   - Expected: the notice shows, and the curve, chips and Kecepatan are dimmed and inert, but Samakan volume, Timer and Kualitas still work.
   - Test: `fxTileRowsWhenUnavailable` (Task 3). Checked in Task 5 if a device without effects is available; otherwise through the test only, and said so in the PR.
4. **No track playing.**
   - Expected: no "now playing" pill and no empty space where it was, and the rest of the page works.
   - Checked in Task 5, step 3.
5. **Coming from the Kecepatan tile.**
   - Expected: Efek suara opens scrolled to Kecepatan & nada, with and without the notice.
   - Test: `speedItemIndexMatchesLayout` (Task 4). Checked in Task 5, step 2.

---

### Task 1: Auto-on rule, preset chip items, curve geometry and gesture rules

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/audiolab/EqualizerCurveRules.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/audiolab/AudioLabFormat.kt`. `selectPreset` and `updateBandGain` also set `enabled = true`. Add the preset chip items.
- Test:
  - `composeApp/src/commonTest/kotlin/senada/app/audiolab/AudioLabFormatTest.kt` (add tests);
  - `composeApp/src/commonTest/kotlin/senada/app/audiolab/EqualizerCurveRulesTest.kt` (new).

**Interfaces:**
- Produces in `AudioLabFormat.kt`:
  - `internal data class PresetChipItem(val id: String, val label: String, val selected: Boolean, val custom: Boolean, val deletable: Boolean)`. `custom` marks the synthetic "Kustom" chip; `deletable` marks user presets.
  - `internal fun presetChipItems(effects: AudioEffects, language: AppLanguage): List<PresetChipItem>`. The order is built-ins, then `customPresets`, then the "Kustom" item (id `EqPreset.CustomId`, label `eq_preset_custom`, selected) only when `effects.activePreset() == null`.
- Produces in `EqualizerCurveRules.kt` (pixels in, pixels out):
  - `internal const val EQ_MIN_DB = -12f`
  - `internal const val EQ_MAX_DB = 12f`
  - `internal val EqCurveLabelIndices = listOf(0, 2, 4, 6, 8)`
  - `internal fun eqBandX(index: Int, widthPx: Float, edgePx: Float): Float`: `edgePx + index × (widthPx − 2·edgePx) / 9`.
  - `internal fun eqBandAt(x: Float, widthPx: Float, edgePx: Float, deadZonePx: Float): Int?`: `null` when `x < deadZonePx`, otherwise the nearest band, clamped to `0..9`.
  - `internal fun eqGainToY(gainDb: Float, plotTop: Float, plotBottom: Float): Float`
  - `internal fun eqYToGain(y: Float, plotTop: Float, plotBottom: Float): Float`: clamped to ±12 and snapped with `snapHalfDb`.
  - `internal fun curveGestureClaim(dx: Float, dy: Float, touchSlop: Float): Boolean?`
    - `true` when `|dy| > touchSlop` and `|dy| > |dx|`;
    - `false` when `|dx| > touchSlop` and `|dx| >= |dy|`;
    - otherwise `null` (undecided).

- [ ] **Step 1: Write the failing tests.**
  - In `AudioLabFormatTest`:
    - `selectPresetTurnsEqualizerOn`: from `AudioEffects()` (equalizer off), `selectPreset(..., bass)` gives `enabled == true`, `presetId == "bass"` and `gains == bass.gains`.
    - `updateBandGainTurnsEqualizerOn`: from `AudioEffects()`, `updateBandGain(it, 3, 4.3f)` gives `enabled == true`, `presetId == EqPreset.CustomId` and `gains[3] == 4.5f`.
    - `autoOnKeepsOtherEffects`: reverb, bass boost, speed, pitch lock, loudness and preamp are unchanged by both functions.
    - `presetChipsDefaultSelectsFlat`: `AudioEffects()` gives 6 items, the first is "flat" and selected, and none is `custom`.
    - `presetChipsAddCustomLastWhenEdited`: after `updateBandGain`, the last item is `custom` and selected, and no other item is selected.
    - `presetChipsListUserPresetsAsDeletable`: after `saveCustomPreset(effects, "Mine")`, a "Mine" item comes after the built-ins with `deletable == true`.
  - In `EqualizerCurveRulesTest` (tolerance 0.01):
    - `bandXSpreadsEvenly`: width 300 and edge 20 give band 0 at 20, band 9 at 280, and band 1 at 48.89.
    - `bandAtPicksNearest`: with width 300, edge 20 and dead zone 24, x 30 gives 0, x 152 gives 5, x 290 gives 9.
    - `leftEdgeIsIgnored`: x 10 with dead zone 24 gives `null`.
    - `gainAndYRoundTrip`: with plot 0..120, +12 gives 0, −12 gives 120, and 0 gives 60. `eqYToGain(33f, 0f, 120f)` gives 5.5, and y −40 gives 12.
    - `gestureClaimsOnlyVerticalPastSlop`: with slop 8, `(0, 9)` gives true, `(9, 2)` gives false, `(3, 5)` gives null, and `(10, 10)` gives false.
    - `labelIndicesAreEveryOtherBand`: the label indices are `[0, 2, 4, 6, 8]`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.audiolab.AudioLabFormatTest" --tests "senada.app.audiolab.EqualizerCurveRulesTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the rules and the auto-on change.** The existing `AudioLabFormatTest` tests must pass without edits (they start with the equalizer on).
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: equalizer turns on from presets and bands, curve rules`

### Task 2: `EqualizerCurve`, shared preset chips, the Equalizer page and the route move

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/EqualizerCurve.kt`
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/EqualizerPresetChips.kt`, holding the chips and the delete dialog moved from `EqualizerScreen.kt`.
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/AudioLabPageHeader.kt`
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsRows.kt`: rename the private `SettingsChoiceChip` to `internal fun SettingsChip(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, locked: Boolean = false, lockedDescription: String? = null, onLongClick: (() -> Unit)? = null, onLongClickLabel: String? = null)`. `SettingsChoiceRow` keeps working unchanged.
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/EqualizerScreen.kt`: the page is rebuilt as in Global Constraints. Delete `EqualizerBandCard`, `VerticalBandSlider` and `EqualizerPreampCard`. The actions row moves to `SettingsPillButton`s.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellSettingsRoutes.kt`:
    - add `internal class AudioLabRouteDeps(val effects: AudioEffects, val fullEffects: AudioEffectsController?, val loudness: AudioEffectsController?, val effectsAvailable: Boolean, val saveMobileData: Boolean, val sleepTimerState: SleepTimerState, val canStopAfterTrack: Boolean, val playback: PlaybackController, val currentTrack: Track?, val previousLabel: String, val onBack: () -> Unit, val onOpenRoute: (ProfileRoute) -> Unit, val onOpenSoundFx: (focusSpeed: Boolean) -> Unit, val onOpenNowPlaying: () -> Unit)`;
    - add `internal fun LazyListScope.audioLabRoutes(route: ProfileRoute, deps: AudioLabRouteDeps)`, which renders AudioLab, Equalizer and SoundFx (calling today's `audioLabScreen`/`soundFxScreen` until Tasks 3 and 4).
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`: replace the three Audio Lab branches with `audioLabRoutes`.
  - Strings: none new in this task.

**Interfaces:**
- Consumes: Task 1's rules and `presetChipItems`. From PR 1: `SettingsBackPill`, `settingsItem`, `SettingsGroup`, `SettingsSliderRow`, `SettingsPillButton`.
- Produces:
  - `@Composable internal fun EqualizerCurve(gains: List<Float>, equalizerOn: Boolean, enabled: Boolean, height: Dp, onBandChange: (index: Int, gainDb: Float) -> Unit, modifier: Modifier = Modifier)`
    - constants: edge 20 dp, dead zone 24 dp;
    - the gesture uses `curveGestureClaim` and consumes changes only after the claim;
    - accessibility as in Global Constraints.
  - `@Composable internal fun EqualizerPresetChips(effects: AudioEffects, enabled: Boolean, onSelect: (EqPreset) -> Unit, scrollable: Boolean, onDeleteCustom: ((String) -> Unit)? = null, onMore: (() -> Unit)? = null)`
    - `scrollable = true` gives a single scrolling row (Audio Lab); `false` gives a `FlowRow` (Equalizer);
    - long-press delete exists only when `onDeleteCustom != null`;
    - the "⋯" chip exists only when `onMore != null`, with the description `eq_more_a11y`;
    - the "Kustom" item is selected and does nothing on tap.
  - `internal fun LazyListScope.audioLabPageHeader(key: String, title: String, previousLabel: String, onBack: () -> Unit, topTrailing: (@Composable () -> Unit)? = null, titleTrailing: (@Composable () -> Unit)? = null)`
    - one `settingsItem` holding the back pill (with `topTrailing` on the right) and the 40 sp heading (with `titleTrailing` aligned to its bottom right);
    - they stack when `fontScale >= 1.5`.
- Strings (EN / ID): `eq_more_a11y`: "More equalizer settings" / "Pengaturan equalizer lainnya".

- [ ] **Step 1: Make `SettingsChip` reusable, then build `EqualizerCurve`, `EqualizerPresetChips` and `audioLabPageHeader`.**
- [ ] **Step 2: Rebuild the Equalizer page.**
  - The switch sets `enabled` as today.
  - Chips call `selectPreset`, and long press opens the existing delete dialog.
  - The curve calls `updateBandGain`.
  - Preamp uses `snapHalfDb(value, -12f, 6f)`.
  - Atur ulang calls `resetEqualizer`, and Simpan opens the existing name dialog and calls `saveCustomPreset`.
- [ ] **Step 3: Move the routes.** `AppShell` builds `AudioLabRouteDeps` and calls `audioLabRoutes`. The Audio Lab and Efek suara pages render as before (still the old screens).
- [ ] **Step 4: Run the full check.** Expected: PASS and BUILD SUCCESSFUL. `AppShell.kt` is shorter than before.
- [ ] **Step 5: Commit.** `feat: equalizer page around the draggable curve`

### Task 3: The Audio Lab page

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/audiolab/AudioLabTiles.kt`, holding the tiles and their pure row rules.
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/AudioLabScreen.kt`: `audioLabScreen(deps: AudioLabRouteDeps)` is rebuilt as in Global Constraints. Delete `AudioLabHeader`, `AudioLabEqualizerCard`, `AudioLabSoundFxCard`, `AudioLabGridCard`, `AudioLabSleepTimerCard` and `BottomAlignedAdaptiveRow`.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellSettingsRoutes.kt`: AudioLab calls the new `audioLabScreen(deps)`.
  - Strings (EN / ID): `audiolab_now_playing_a11y`: "Now playing: %1$s" / "Sedang diputar: %1$s". Delete `audiolab_title_multiline` and `audiolab_platform_subtitle`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/audiolab/AudioLabTilesTest.kt`

**Interfaces:**
- Consumes: Task 2's `EqualizerCurve`, `EqualizerPresetChips`, `audioLabPageHeader` and `AudioLabRouteDeps`; `SettingsGlassSurface` and `GlassSwitch`; `SleepTimerMenu`.
- Produces:
  - `internal enum class FxTileEffect { BassBoost, Reverb, Loudness, SkipSilence }`
  - `internal data class FxTileRow(val effect: FxTileEffect, val checked: Boolean, val enabled: Boolean)`
  - `internal fun fxTileRows(effects: AudioEffects, effectsAvailable: Boolean, skipSilenceSupported: Boolean): List<FxTileRow>`
    - the order is BassBoost, Reverb, Loudness, then SkipSilence (only when supported);
    - Loudness is always enabled; the others are enabled only when `effectsAvailable`.
  - `internal fun toggleFxTileEffect(effects: AudioEffects, effect: FxTileEffect, on: Boolean): AudioEffects`. It sets `bassBoost.enabled`, `reverb.enabled`, `loudnessMatch` or `skipSilence`. In the page, Loudness writes through `deps.loudness`, and the others through `deps.fullEffects`.

- [ ] **Step 1: Write the failing tests** in `AudioLabTilesTest`:
  - `fxTileRowsOrderAndState`: with bass boost on and the rest off, available, and skip silence supported, the rows are BassBoost (checked), Reverb, Loudness, SkipSilence, all enabled.
  - `fxTileRowsHideSkipSilence`: unsupported gives 3 rows.
  - `fxTileRowsWhenUnavailable`: `effectsAvailable = false` gives only Loudness enabled.
  - `toggleFxTileEffectChangesOnlyItsEffect`: each effect flips only its own field.
- [ ] **Step 2: Run them to see them fail.** Expected: compile FAIL.
- [ ] **Step 3: Implement the rules and the tiles.**
  - The tile surface is `SettingsGlassSurface(RoundedCornerShape(18.dp))`.
  - The Timer tile hosts `SleepTimerMenu`, the same way today's card does.
  - The tiles become one column at `fontScale >= 1.5`.
- [ ] **Step 4: Rebuild the page** in the order given in Global Constraints.
  - **Curve:** edge to edge, using a negative horizontal layout offset equal to the side padding, so it isn't clipped by the list padding.
  - **Dimming:** when effects are unavailable, the curve, the chips and the Kecepatan tile are dimmed and disabled.
  - **The "⋯" chip** opens `ProfileRoute.Equalizer`.
- [ ] **Step 5: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: audio lab page with curve, presets and glass tiles`

### Task 4: The Efek suara page and cleanup

**Files:**
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/SoundFxScreen.kt`:
    - rebuilt as groups, as in Global Constraints;
    - `soundFxSpeedItemIndex` returns 3 or 4;
    - delete `SwitchCard`, `ReverbCard`, `BassBoostCard`, `SpeedAndPitchCard` and `PercentSliderBlock` once replaced. Keep `rememberEffectControlAlpha`.
  - `composeApp/src/commonMain/kotlin/senada/app/audiolab/AudioLabComponents.kt`: delete `AudioLabBackButton`, `AudioLabTopBar`, `AudioLabStatusLabel`, `AudioLabChip` and `AudioLabHorizontalSlider` when unused. Keep `AudioLabMoonIcon` and `AudioLabUnavailableNotice`.
  - Strings: delete `audiolab_fx_multiline`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/audiolab/SoundFxLayoutTest.kt`

**Interfaces:**
- Consumes: Task 2's `audioLabPageHeader` and `AudioLabRouteDeps`; PR 1's group and rows.

- [ ] **Step 1: Write the failing test.** `speedItemIndexMatchesLayout`: `soundFxSpeedItemIndex(true) == 3` and `soundFxSpeedItemIndex(false) == 4`.
- [ ] **Step 2: Run it to see it fail.** Expected: FAIL (4 != 3).
- [ ] **Step 3: Rebuild the page** with items in the order header, notice (when unavailable), reverb, bass, speed, others. Each group is one `settingsItem`, so the index rule holds.
  - **Reverb:** room chips use `SettingsChoiceRow`. The sliders use `SettingsSliderRow` with `snapPercent` and `formatPercent`, keeping today's descriptions (`fx_reverb_mix_a11y` and `fx_reverb_room_a11y`).
  - **Bass boost:** the slider Kekuatan is a `SettingsSliderRow` the same way (`fx_bass_strength_a11y`).
  - **Speed:** a `SettingsChoiceRow` over `SpeedChoices`, labelled with `formatSpeed`.
  - **Samakan volume:** writes through `deps.loudness` and is always enabled.
- [ ] **Step 4: Delete the unused components and strings.**
- [ ] **Step 5: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: sound effects page in glass groups`

### Task 5: Emulator check and PR

- [ ] **Step 1: Check the pages on the `senada_jank` AVD.**
  - Ask the coordinator for a free emulator serial first, and always use `adb -s <serial>`.
  - Audio Lab shows the top row, the title with the switch, the curve edge to edge, the chips and the tiles as in the mockup.
  - Turn the equalizer off, then tap "Bass+": the switch turns on, here and on the Equalizer page.
  - Drag a band: the "Kustom" chip appears selected at the end.
  - "⋯" opens Equalizer: the curve is 200 dp tall, long press deletes a custom preset, Preamp, Atur ulang and Simpan preset work, and the switch works.
- [ ] **Step 2: Check the gestures and navigation.**
  - Scrolling the page with a finger starting on the curve: a fast vertical fling scrolls or edits, and you note in the PR which. A horizontal swipe from the left edge goes back.
  - The Kecepatan tile opens Efek suara scrolled to Kecepatan & nada.
  - Each mini switch in the Efek suara tile toggles its effect, and the Efek suara page shows the same state.
  - The Timer tile opens the timer menu and sets a timer, and the tile shows the remaining time.
  - Kualitas opens Pemutaran.
  - The "now playing" pill opens Now Playing.
- [ ] **Step 3: Check the states.**
  - With no track playing, there is no pill.
  - Turn Kurangi transparansi on: the tiles and pills are solid.
  - Font 200%: the tiles are in one column and nothing is clipped.
  - TalkBack (or a `uiautomator` dump): each band is its own adjustable node with "31 Hz, +2 dB" style text.
- [ ] **Step 4: Push and open the PR.**
  - Push and open `feat: audio lab curve, presets and glass tiles` with small screenshots: Audio Lab, Equalizer, Efek suara, and one solid view.
  - The PR description states the behaviour change: a preset or a band turns the equalizer on.
  - Wait for CI to be green (android and ios).
  - Report with worker_done. Never merge.
