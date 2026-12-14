# Pengaturan: grup kaca dan pratinjau (PR 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every settings page under Profile, and the settings list on Profile itself, moves to the new pattern:
- a neutral grey haze behind the page and a glass back pill;
- a live preview at the top where there is something to preview (Pemutaran, Tampilan, Lirik);
- the rest as labelled glass card groups.

**Architecture:**
- Shared pieces live in a new `app/settings/` package: group, rows, preview panel, back pill, haze, and the pure preview rules that carry the tests.
- The settings route `when` block moves out of `AppShell.kt` (787 lines) into a new shell file.
- Each page is then rebuilt from the shared pieces. Saved settings and behaviour do not change.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-14-pengaturan-audio-lab-design.md` (Indonesian). This plan covers only PR 1 (sections "Pola bersama" and "Halaman (PR 1)"). Approved mockup: `.superpowers/brainstorm/1128-1797248850/content/pengaturan-v2.html`.

## Global Constraints

**Branch and commits**
- Branch `feat/settings-glass-groups` from `origin/main`.
- The first commit adds the spec and this plan.
- Conventional commits, no Co-Authored-By.
- PR title `feat: settings glass groups and previews`. Never merge.

**Build**
- `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If missing, create `local.properties` with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`.
- Test: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS is checked by CI on the PR.

**Hard rules**
- **Out of scope (PR 2):** Audio Lab, Equalizer and Efek suara (`app/audiolab/*`). The only exception is that their routes are included in the haze rule.
- **Saved settings:** don't change `AppearanceStore`, `Appearance` fields, `AudioEffectsStore`, or any setter on `AppearancePreferences`. Existing tests must pass unchanged.
- **Stats and Most Played** change only by getting the new back pill through the shared `profileHeader`. They get no haze.
- **No refraction inside the list.**
  - Every settings item, the header and the Profile settings list are wrapped so `LocalLiquidState` is `null`. Use `settingsItem` from Task 1.
  - `GlassSwitch` and `GlassSlider` keep their own press lens.
  - The dock is unchanged.
- **Dark only.** No teal, no accent. Selected chips are white with black text.
- **Files and functions**
  - Files under 800 lines. `AppShell.kt` must shrink, not grow.
  - Functions under 50 lines.
- **Strings:** EN in `composeResources/values/strings.xml` and ID in `values-id/strings.xml`, read through `appString`/`AppStrings.get`.
- **Accessibility:** touch targets at least 48 dp. Each switch row is one `toggleable` with `Role.Switch` and an on/off state.
- **No debug logging.** Commit no PNGs. Screenshots are small JPEG/WebP only (about 540 px, at most 150 KB).

**Values from the spec**
- **Haze**
  - Radial white, alpha 0.09.
  - Centre at top-centre, slightly above the screen.
  - Radius 120% of width horizontally, 50% of height vertically. It fades to 0 at 70% of the radius.
  - It scrolls with the content.
  - Shown only on the settings routes: Appearance, Lyrics, Language, Playback, Backup, Storage, Developer, About, AudioLab, Equalizer, SoundFx.
- **Back pill**
  - Chevron-left and the previous page label in a glass pill, 44 dp tall (48 dp target), `RoundedCornerShape(50)`.
  - Built like the pill in `app/detail/HeroGlassButtons.kt`.
  - Description `profile_back_to`. The title stays 40 sp, as a heading.
- **Group**
  - Optional `MonoLabel` above (inset 4 dp, 18 dp above it, 8 dp to the panel).
  - Panel radius 22 dp, fill white 0.06, and a 1 dp border with a 135° gradient: white 0.55 at top-left, 0.10 in the middle, 0.35 at bottom-right.
  - Optional footer below: 12 sp, alpha 0.55, inset 4 dp.
  - With `look.glass == false`, the panel uses `GlassStyle.solidFill` and `GlassStyle.solidBorder`.
- **Rows**
  - Minimum height 56 dp, padding 16 dp horizontal and 12 dp vertical.
  - Dividers are white 0.07 and run edge to edge.
  - Title 15 sp SemiBold, description 12 sp alpha 0.55, value 13 sp ExtraBold.
  - Chips are 32 dp tall with a 48 dp target. Selected chips are white with black text; others are white 0.08. Chips wrap to a new line.
  - The nav row icon sits in a 30 dp box (radius 10 dp, white 0.10). The chevron is alpha 0.45.
  - The radio row shows a white check on the selected row.
  - Action pills are 44 dp tall. The primary pill is white with black text; the others are glass.
- **Preview panel:** looks like a group panel, padding 12 dp. Top line: mono `lyrics_preview_heading` on the left, a mono caption on the right. The preview is one semantics node with a summary.
- **Crossfade preview**
  - The window is 30 s. All positions are fractions of the content width.
  - Song A runs from 0 to 0.72.
  - The crossfade ends at `e`: 0.72 with trim off, 0.62 with trim on and seconds > 0.
  - The overlap is `w = seconds / 30`. Song B starts at `e − w` and runs to 1.0.
  - The overlap box runs from `e − w` to `e`, over both lanes: white 0.14, a white 0.5 border, radius 6 dp.
  - The hatch is drawn on lane A from 0.62 to 0.72, only when trim is on and seconds > 0.
  - Lanes are 30 dp tall, 10 dp apart. Covers are 22 dp with radius 6 dp.
  - Wave bars are 1.5 dp wide with 1.5 dp gaps, white 0.55.
  - Caption: `title A → title B`, each cut to 14 characters with "…". It falls back to "Lagu ini → berikutnya".
- **Cover preview**
  - A 92 dp cover with radius `coverRadius` and a shadow.
  - Two list rows with 30 dp covers using `listCoverRadiusDp(coverRadius)`.
  - Covers come from the last 3 distinct history tracks. With an empty history, use grey gradients and the sample title.
  - The radius animates with `CoverPreviewTransitionMs`.
- **Lyrics preview:** the existing three sample lines. The caption is the current `highlight` label. The summary reads: size, font, alignment.

## Review Focus

1. **A page opened with no song playing and an empty history.**
   - Expected: both previews draw with grey gradients, the fallback caption and the sample title, and nothing crashes.
   - Tests: `captionFallsBackWithoutTracks` (Task 3) and `coverPreviewEmptyHistory` (Task 4). Checked in Task 7.
2. **Crossfade at 0 with "Pangkas outro" saved as on.**
   - Expected: no overlap, no hatch, B starts at 0.72, and the switch is disabled.
   - Test: `zeroSecondsIgnoresTrim` (Task 3).
3. **"Kurangi transparansi" switched on while a settings page is open.**
   - Expected: groups, the pill and the previews turn solid at once, and the text stays readable.
   - Checked in Task 7, step 2.
4. **Font scale 200%.**
   - Expected: row text wraps, the slider value moves under the title, and nothing is clipped or overlaps.
   - Checked in Task 7, step 3.
5. **Opening the lyrics sheet from Now Playing after the change.**
   - Expected: the sheet shows the same preview and groups, scrolls, and its changes apply to the live lyrics.
   - Checked in Task 7, step 2.

---

### Task 1: Shared settings pieces, haze, back pill and the route file

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsGroup.kt`: `SettingsGroup` and the panel surface.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsRows.kt`: all row kinds and the pill button.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsPreview.kt`: the preview panel.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/SettingsChrome.kt`: back pill, haze, `settingsItem`, and the haze rules.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellSettingsRoutes.kt`: the settings route `when` block moved out of `AppShell`.
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTab.kt`: `profileHeader` uses `SettingsBackPill` and `settingsItem`.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`:
    - call `settingsRoutes`;
    - draw `SettingsHaze` behind the `LazyColumn` when `settingsHazeRoute(profileRoute)`;
    - remove the 12 dp Audio Lab padding branch, so all pages use `DetailPagePadding`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/settings/SettingsChromeTest.kt`

**Interfaces:**
- Produces:
  - `@Composable internal fun SettingsGroup(label: String? = null, footer: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)`. It inserts the dividers between direct row children; rows don't draw their own.
  - `@Composable internal fun SettingsSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null, enabled: Boolean = true)`
  - `@Composable internal fun SettingsSliderRow(title: String, valueLabel: String, value: Float, valueRange: ClosedFloatingPointRange<Float>, step: Float, onChange: (Float) -> Unit, description: String? = null, enabled: Boolean = true)`. It uses `GlassSlider`, with `contentDescription = title` and `stateDescription = valueLabel`. At `fontScale >= 1.5` the value moves under the title.
  - `@Composable internal fun <T> SettingsChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, description: String? = null, enabled: Boolean = true, locked: (T) -> Boolean = { false }, lockedDescription: String? = null)`. Chips use `Role.RadioButton` inside a `selectableGroup`.
  - `@Composable internal fun SettingsNavRow(title: String, onClick: () -> Unit, value: String? = null, icon: ImageVector? = null)`
  - `@Composable internal fun SettingsRadioRow(title: String, selected: Boolean, onSelect: () -> Unit, description: String? = null, enabled: Boolean = true)`
  - `@Composable internal fun SettingsInfoRow(title: String, value: String? = null, description: String? = null)`. This is a read-only row.
  - `@Composable internal fun SettingsPillButton(text: String, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier)`
  - `@Composable internal fun SettingsPreview(caption: String?, summary: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit)`
  - `@Composable internal fun SettingsBackPill(label: String, onClick: () -> Unit)`
  - `@Composable internal fun SettingsHaze(listState: LazyListState, modifier: Modifier = Modifier)`
  - `internal fun LazyListScope.settingsItem(key: Any? = null, content: @Composable LazyItemScope.() -> Unit)`. It wraps the content in `CompositionLocalProvider(LocalLiquidState provides null)`.
  - `internal fun settingsHazeRoute(route: ProfileRoute?): Boolean`
  - `internal fun settingsHazeTranslation(firstVisibleIndex: Int, firstVisibleOffsetPx: Int): Float?`. It returns `-firstVisibleOffsetPx` while item 0 is visible, and `null` (haze hidden) otherwise.
  - `internal fun settingsHorizontalPadding(widthDp: Float): Float`. It returns `max(16, (widthDp − 640) / 2)`, so content is at most 640 dp wide and centred. `AppShell` uses it as `horizontalPadding` on the settings routes (`settingsHazeRoute(profileRoute)`).
  - `internal fun LazyListScope.settingsRoutes(route: ProfileRoute, deps: SettingsRouteDeps)`, where `internal class SettingsRouteDeps(...)` holds what the moved branches need: appearance, library, playback, updater, full effects, history, and playback state. Stats, Most Played and the Audio Lab routes stay in `AppShell` for now.

- [ ] **Step 1: Write the failing tests** in `SettingsChromeTest`:
  - `hazeOnSettingsRoutes`: every one of the 11 settings routes gives true.
  - `noHazeOnStatsOrRoot`: Stats, MostPlayed and `null` give false.
  - `hazeFollowsFirstItem`: `(0, 120)` gives `-120f`, and `(0, 0)` gives `0f`.
  - `hazeHiddenAfterFirstItem`: `(1, 0)` gives `null`.
  - `narrowWidthKeepsSixteen`: 390 and 672 give 16.
  - `wideWidthCentresContent`: 800 gives 80, and 1000 gives 180.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.settings.SettingsChromeTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the haze rules, `settingsItem`, `SettingsBackPill` and `SettingsHaze`.** The haze is a `Box` behind the `LazyColumn` (outside the liquefiable list) that draws the radial gradient and translates by `settingsHazeTranslation`.
- [ ] **Step 4: Implement `SettingsGroup`, the rows, `SettingsPillButton` and `SettingsPreview`** with the Global Constraints values. Each row's whole surface is the click target with the right role.
- [ ] **Step 5: Move the settings routes into `settingsRoutes`.**
  - Every branch still calls today's section, wrapped in `settingsItem`.
  - Switch `profileHeader` to the pill.
  - Add the haze in `AppShell`, drop the 12 dp Audio Lab padding, and use `settingsHorizontalPadding` on the settings routes.
- [ ] **Step 6: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL. `AppShell.kt` is shorter than 787 lines.
- [ ] **Step 7: Commit.** `feat: shared settings groups, back pill and haze`

### Task 2: Profile settings list, Bahasa, Cadangan, Developer

**Files:**
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTab.kt`:
    - the settings groups and the version card use `SettingsGroup` and `SettingsNavRow`;
    - delete `SettingRow`;
    - the Audio Lab icon gets no special tint.
  - `composeApp/src/commonMain/kotlin/senada/app/LanguageViews.kt`: one unlabelled group of two `SettingsRadioRow`s. The description is `language_section_description` as the group footer. Remove `language_active_label` and the M3 `RadioButton`.
  - `composeApp/src/commonMain/kotlin/senada/app/SettingsViews.kt`:
    - `BackupSection` becomes a group labelled `backup_title`, with the footer `backup_desc`;
    - Export is a primary `SettingsPillButton` and Import a glass one;
    - the status text sits under them as a polite live region;
    - the dialogs are unchanged;
    - delete `SettingsCard` once nothing uses it (after Task 6).
  - `composeApp/src/commonMain/kotlin/senada/app/DeveloperSection.kt`: one group labelled `developer_title`, with the sample label as a `SettingsInfoRow` and the test buttons as pills.
  - `composeResources/values*/strings.xml`: delete `language_active_label`.

**Interfaces:**
- Consumes: Task 1's `SettingsGroup`, `SettingsNavRow`, `SettingsRadioRow`, `SettingsInfoRow` and `SettingsPillButton`.

- [ ] **Step 1: Rebuild the four surfaces.**
  - Settings search, About and Developer during search, the version card tap, and the developer unlock behave as today.
  - Changing the language still applies instantly.
- [ ] **Step 2: Run the full check.** Expected: PASS and BUILD SUCCESSFUL. `BackupSummaryTest` and `AppLanguageTest` pass unchanged.
- [ ] **Step 3: Commit.** `feat: profile settings list, language, backup and developer in glass groups`

### Task 3: Pemutaran with the crossfade preview

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/settings/CrossfadePreview.kt`: the geometry and summary rules, and the `CrossfadePreview` composable.
  - `composeApp/src/commonMain/kotlin/senada/app/settings/PlaybackSettingsPage.kt`
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/AutoplaySettings.kt`: delete `AutoplaySection`, `CrossfadeSection` and the private `SettingsSwitchRow`. Delete the file if it ends up empty.
  - `composeApp/src/commonMain/kotlin/senada/app/DataSaver.kt`: delete `DataSection`. Keep `LocalDataSaverActive`, `dataSaverActive` and `meteredNetwork`.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellSettingsRoutes.kt`: Playback renders `PlaybackSettingsPage`.
  - Strings (EN / ID):
    - `settings_group_flow`: "Flow" / "Mengalir"
    - `settings_group_availability_data`: "Availability & data" / "Ketersediaan & data"
    - `preview_tracks_fallback`: "This song → next" / "Lagu ini → berikutnya"
    - `preview_crossfade_caption`: "⟷ crossfade %1$s" / "⟷ crossfade %1$s"
    - `preview_crossfade_off`: "Crossfade off" / "Crossfade mati"
    - `preview_outro_trimmed`: "outro trimmed" / "outro dipangkas"
    - `preview_crossfade_a11y`: "Preview: the next song comes in with a %1$s crossfade" / "Pratinjau: lagu berikutnya masuk dengan crossfade %1$s"
    - `preview_crossfade_off_a11y`: "Preview: the next song starts without a crossfade" / "Pratinjau: lagu berikutnya mulai tanpa crossfade"
    - `preview_outro_trimmed_a11y`: ", long outro trimmed" / ", outro panjang dipangkas"
- Test: `composeApp/src/commonTest/kotlin/senada/app/settings/CrossfadePreviewTest.kt`

**Interfaces:**
- Consumes: Task 1's group, rows and `SettingsPreview`, and `SettingsRouteDeps` (playback state).
- Produces:
  - `internal data class CrossfadeGeometry(val nextStart: Float, val overlapStart: Float, val overlapEnd: Float, val trimStart: Float?, val trimEnd: Float?)`
  - `internal fun crossfadeGeometry(seconds: Int, trimLongOutros: Boolean): CrossfadeGeometry`. Seconds are clamped to `0..MAX_CROSSFADE_SECONDS`. Constants: `PREVIEW_WINDOW_SECONDS = 30`, `SONG_A_END = 0.72f`, `TRIMMED_END = 0.62f`.
  - `internal fun previewTrackCaption(current: String?, next: String?, language: AppLanguage): String`
  - `internal fun truncateTitle(title: String, max: Int = 14): String`. It cuts to `max − 1` characters plus "…" when longer than `max`.
  - `internal fun crossfadeSummary(seconds: Int, trimLongOutros: Boolean, language: AppLanguage): String`
  - `internal fun waveformHeights(count: Int, seed: Int): List<Float>`. Each value is `max(0.12, (0.35 + 0.65 × r) × (0.3 + 0.7 × sin(π(i+1)/(count+1))))`, where `r` in `[0, 1)` comes from `kotlin.random.Random(seed)`.
  - `@Composable internal fun PlaybackSettingsPage(preferences: AppearancePreferences, current: Track?, next: Track?)`. In `settingsRoutes`, `current` is `state.currentEntry?.track` and `next` is `state.queue.adjacentTo(state.audio.selection?.queueEntryId, 1)?.track`.

- [ ] **Step 1: Write the failing tests** in `CrossfadePreviewTest` (geometry values with a tolerance of 0.001):
  - `sixSecondsTrimOff`: `nextStart` 0.52, overlap 0.52–0.72, no trim.
  - `sixSecondsTrimOn`: `nextStart` 0.42, overlap 0.42–0.62, trim 0.62–0.72.
  - `twelveSecondsTrimOn`: overlap 0.22–0.62.
  - `twelveSecondsTrimOff`: overlap 0.32–0.72.
  - `zeroSecondsIgnoresTrim`: `(0, true)` gives `nextStart` 0.72, an empty overlap (start == end == 0.72), and no trim.
  - `secondsAreClamped`: 20 behaves like 12, and −3 like 0.
  - `captionTruncatesTitles`: `("Bara", "Langit Kota")` gives "Bara → Langit Kota". A 20-character title becomes 13 characters plus "…".
  - `captionFallsBackWithoutTracks`: `(null, "X")` and `("X", null)` give "Lagu ini → berikutnya" in Indonesian and "This song → next" in English.
  - `summaryReadsSecondsAndTrim`: in Indonesian, `(6, true)` gives "Pratinjau: lagu berikutnya masuk dengan crossfade 6 detik, outro panjang dipangkas", and `(0, true)` gives "Pratinjau: lagu berikutnya mulai tanpa crossfade".
  - `waveformIsDeterministicAndShaped`: two calls with the same seed are equal; all values are in `0.12..1`; for seeds 0 to 20, `waveformHeights(40, seed)` has a first and a last value below 0.4.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.settings.CrossfadePreviewTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the rules.**
- [ ] **Step 4: Implement `CrossfadePreview` and `PlaybackSettingsPage`.**
  - **Preview:** draw it as in Global Constraints. Animate `nextStart`, the overlap and the hatch with `look` (`tweenOrSnap`). Covers are list-size images, or grey gradients when there is no track.
  - **Bottom line:** on the left, `preview_crossfade_caption` with `crossfade_seconds`, or `preview_crossfade_off`; on the right, `preview_outro_trimmed` only when the hatch shows.
  - **Groups:**
    - "Mengalir": Crossfade slider (0–12, step 1, value "Mati" or `crossfade_seconds`), Pangkas outro panjang (disabled at 0), Putar otomatis.
    - "Ketersediaan & data": Lewati lagu yang tak tersedia, Hemat data seluler. `datasaver_active_note` is the group footer when `dataSaverActive(...)`, as a polite live region.
  - Titles and descriptions use the existing strings.
- [ ] **Step 5: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: playback settings with a crossfade preview`

### Task 4: Tampilan with the cover preview

**Files:**
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/AppearanceViews.kt`:
    - `AppearanceSection(preferences, history)` becomes: the cover preview, the group "Sampul", and the group `appearance_player_effects_heading`;
    - delete `CoverRadiusCard` (its drag and +/− buttons), `PlayerAndEffectsCard` and `AppearanceSwitchRow` once unused.
  - `composeApp/src/commonMain/kotlin/senada/app/nowplaying/FullViewThemePicker.kt`: delete `FullViewThemeCard` if it is unused after this task. Keep `FullViewThemeSheet`.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellSettingsRoutes.kt`: pass `history`.
  - Strings (EN / ID):
    - `settings_group_covers`: "Covers" / "Sampul"
    - `preview_cover_caption`: "Corners %1$d dp" / "Sudut %1$d dp"
    - `preview_cover_a11y`: "Preview: cover corners %1$d dp" / "Pratinjau: sudut sampul %1$d dp"
    - `preview_sample_song`: "Sample song" / "Lagu contoh"
- Test: `composeApp/src/commonTest/kotlin/senada/app/settings/CoverPreviewTest.kt`

**Interfaces:**
- Consumes: Task 1's pieces.
- Produces:
  - `internal fun coverPreviewTracks(history: List<Track>): List<Track>`: the first 3 tracks, distinct by id, in history order.
  - `@Composable internal fun CoverPreview(coverRadius: Int, tracks: List<Track>)`

- [ ] **Step 1: Write the failing tests** in `CoverPreviewTest`:
  - `coverPreviewTakesThreeDistinct`: the ids `a, b, a, c, d` give `a, b, c`.
  - `coverPreviewEmptyHistory`: an empty list gives an empty list.
- [ ] **Step 2: Run them to see them fail.** Expected: compile FAIL.
- [ ] **Step 3: Implement `coverPreviewTracks`, `CoverPreview` and the page.**
  - **Sampul:** Sudut sampul as a `SettingsSliderRow` from `MIN_COVER_RADIUS_DP` to `MAX_COVER_RADIUS_DP`, step `COVER_RADIUS_STEP_DP`, with the value `appearance_cover_radius_value`, calling `setCoverRadius`.
  - **Pemutar & efek:**
    - Latar pemutar dari sampul and Kurangi transparansi as switches.
    - Kecepatan animasi as a `SettingsChoiceRow` in the order `AnimationSpeed.Off, Slow, Normal, Fast`. When the system reduces motion, the chips are locked as today (`state_locked_by_system`) and `appearance_animation_system_controlled` is the row description.
    - Tema Full View as a `SettingsNavRow` whose value is the current theme's name. It opens `FullViewThemeSheet`.
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL. `AppearanceTest` passes unchanged.
- [ ] **Step 5: Commit.** `feat: appearance settings with a cover preview`

### Task 5: Lirik, page and sheet

**Files:**
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/lyrics/LyricsSettings.kt`:
    - `LyricsSettingsSection` becomes a `SettingsPreview` holding the existing three sample lines (the caption is `appearance.highlight.label(language)`), then three groups;
    - delete `LyricsOptions`, since `SettingsChoiceRow` replaces it;
    - the sheet keeps calling `LyricsSettingsSection`.
  - Strings (EN / ID):
    - `settings_group_text`: "Text" / "Teks"
    - `settings_group_highlight`: "Highlight" / "Sorotan"
    - `settings_group_lyric_language`: "Lyric language" / "Bahasa lirik"
    - `preview_lyrics_a11y`: "Preview: size %1$s, %2$s, %3$s alignment" / "Pratinjau: ukuran %1$s, %2$s, rata %3$s"
- Test: `composeApp/src/commonTest/kotlin/senada/app/settings/LyricsPreviewTest.kt`

**Interfaces:**
- Consumes: Task 1's pieces.
- Produces: `internal fun lyricsPreviewSummary(appearance: LyricsAppearance, language: AppLanguage): String`. The labels come from each enum's `label(language)`, lower-cased for alignment.

- [ ] **Step 1: Write the failing test.** `lyricsSummaryNamesSizeFontAlignment`: the default `LyricsAppearance()` in Indonesian gives "Pratinjau: ukuran " + `size.label` + ", " + `font.label` + ", rata " + `alignment.label.lowercase()`. Build the expected string from the enum labels so the test doesn't hard-code copy.
- [ ] **Step 2: Run it to see it fail.** Expected: compile FAIL.
- [ ] **Step 3: Implement the summary and the page.**
  - **"Teks":** Ukuran, Gaya huruf, Perataan, as choice rows.
  - **"Sorotan":** Baris dinyanyikan, plus Efek kata shown under the same condition as today.
  - **"Bahasa lirik":** Romanisasi and Terjemahan as switches.
  - **Accessibility:** the preview is one node with `lyricsPreviewSummary`.
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: lyrics settings with a live preview`

### Task 6: Penyimpanan and Tentang

**Files:**
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/StorageViews.kt`:
    - group "Cache": cover cache size and audio cache size (where available) as `SettingsInfoRow`s with values, and a Bersihkan cache pill;
    - group "Audio impor": imported size and a Hapus file tak terpakai pill (glass, with the same confirm dialog);
    - "calculating" and "unavailable" texts as today.
  - `composeApp/src/commonMain/kotlin/senada/app/AboutSection.kt`:
    - the identity card (logo, "Senada x.y", package id) as an unlabelled group panel;
    - group `updater_title`: status, progress and every current action as pills;
    - group `updater_release_channel`: `SettingsRadioRow`s;
    - group "Otomatis": the Periksa otomatis switch and a `SettingsInfoRow` for `updater_install_channel`;
    - `updater_build_info` as the last footer.
  - `composeApp/src/commonMain/kotlin/senada/app/SettingsViews.kt`: delete `SettingsCard` if unused.
  - Strings (EN / ID):
    - `settings_group_cache`: "Cache" / "Cache"
    - `settings_group_imported_audio`: "Imported audio" / "Audio impor"
    - `settings_group_automatic`: "Automatic" / "Otomatis"

**Interfaces:**
- Consumes: Task 1's pieces.

- [ ] **Step 1: Rebuild both pages.** Behaviour, dialogs, progress and permission flows stay as today.
- [ ] **Step 2: Run the full check.** Expected: PASS and BUILD SUCCESSFUL. `StorageSizeTest` passes unchanged.
- [ ] **Step 3: Commit.** `feat: storage and about in glass groups`

### Task 7: Emulator check and PR

- [ ] **Step 1: Check every page on the `senada_jank` AVD.**
  - Ask the coordinator for a free emulator serial first, and always use `adb -s <serial>`.
  - Open Profile, then each settings page.
  - The haze is behind each page and scrolls away. Stats has no haze but has the pill.
  - Every switch, slider, chip, radio, nav row and pill does what it did before.
  - Moving the crossfade slider moves B and the box. Pangkas toggles the hatch. At 0 the hatch and box disappear.
  - The cover slider reshapes the preview.
- [ ] **Step 2: Check the states.**
  - Turn Kurangi transparansi on and off while on Tampilan: panels switch between rim and solid.
  - Check with no song playing and an empty history (a fresh install, or clear the app data on the emulator).
  - Open the lyrics sheet from Now Playing: it shows the preview and the groups, and its changes apply.
  - TalkBack reads each preview as one summary, and the switch rows read their state.
- [ ] **Step 3: Check font scale 200% and landscape.** Text wraps and nothing is clipped. In landscape on a wide screen the content is centred and at most 640 dp wide.
- [ ] **Step 4: Push and open the PR.**
  - Push and open `feat: settings glass groups and previews` with small screenshots: Pemutaran, Tampilan, Lirik, Profile list, and one solid (Kurangi transparansi) view.
  - Wait for CI to be green (android and ios).
  - Report with worker_done. Never merge.
