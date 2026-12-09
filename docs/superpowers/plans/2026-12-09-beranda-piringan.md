# Beranda Piringan (Home: Lanjutkan as a vinyl) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebuild the top of Home around the last song (a sleeve with a spinning vinyl that flies into Now Playing), reorder Home to Lanjutkan → Baru saja diputar → Daily Mix → YouTube Music shelves, and move Moods to Search.

**Architecture:** Pure state and geometry functions carry the logic and the tests: `lanjutkanState`, `buildHomeSections`, `miniPlayerShown`, `flightFrame` and `flightActive`. Compose code only renders them. The flight is a copy drawn in an overlay at the top of `AppShell`, driven by the existing `NowPlayingPanelState.progress`. Now Playing reports where its disc or cover rests through a small shared `NowPlayingTargetState`.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, Coil 3, the foundation's glass components (`senada.app.glass`), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-beranda-piringan-design.md` (Indonesian). It depends on `docs/superpowers/specs/2026-12-09-fondasi-liquid-glass-design.md`.

## Global Constraints

**Branch and commits**
- The foundation (`feat/liquid-glass-foundation`) is not merged yet. Branch `feat/home-vinyl` from the tip of `feat/liquid-glass-foundation`, in a separate worktree. When the foundation merges, rebase onto `origin/main`.
- The first commit adds the spec and this plan.
- Use conventional commits (`feat:`, `refactor:`, `test:`), with no Co-Authored-By.
- Open a PR titled `feat: home vinyl` against `main`. Never merge it.

**Local build environment**
- System Java 27 crashes the Kotlin compiler. Run Gradle with `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If the worktree has no `local.properties`, create it with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Use forward slashes.
- Test command from the repo root: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS sources can't be compiled on Windows. CI on the PR is the iOS check.

**Hard rules**
- Do not change `PlaybackController`. Use `resume()` and `pause()` as they are.
- Do not change the YouTube Music shelf logic or the Daily Mix logic. Do not change the vinyl full view or the classic Now Playing layout beyond reporting the target position and hiding the element during a flight.
- Files stay under 800 lines. `AppShell.kt` is already 863 lines, so put new shell code in new files and keep its net growth to a few lines.
- New strings in EN and ID through `appString`.
- Animations respect `LocalSenadaLook` (animation speed and Reduce Motion). With animations off, there is no flight and the record does not spin.

**Values from the spec**
- Sleeve: 178 dp at a 360 dp content width, scaled with width, capped at 220 dp.
- Content width ≥ 600 dp: the sleeve and the text sit side by side, sleeve on the left.
- The record peeks out to the right at about 90% of the sleeve size. Its centre label uses the cover accent.
- Spin: one turn per 1,800 ms, only while playing.
- Glass play button: `GlassIconButton`, 60 dp.
- Position bar: white fill on white 22%.
- Mini player hidden while more than 30% of the Lanjutkan card is visible on the Home root.
- Recent tiles: 104 dp squares. Daily Mix cards: 150 × 190 dp with a 2 × 2 collage.
- Top glow: the cover loaded at about 12 px by Coil and scaled up with bilinear filtering. No `Modifier.blur`, no per-frame blur.
- Scroll performance: the 90th-percentile frame time on Home must be no more than 10% worse than the foundation's number.

## Review Focus

1. **The restored queue has entries but `audio.selection` is null** (cold start before the player restores). Expected: the card shows the first entry at 0:00, not Welcome. Test in Task 1: `queueWithoutSelectionShowsFirstEntryAtZero`.
2. **Now Playing opened from the mini player, or by a swipe, while the Lanjutkan card is visible.** Expected: no flight; the panel opens as today. Test in Task 5: `noFlightWithoutSource`.
3. **The user scrolls the Lanjutkan card off screen while Now Playing is open, then closes it.** Expected: no flight to an off-screen spot; the panel closes as today. Test in Task 5: `noFlightWhenSourceLeftTheWindow`.
4. **Unknown duration** (stream without length). Expected: the bar shows empty, the time shows only the position, no crash or NaN. Test in Task 1: `unknownDurationGivesZeroFraction`.
5. **Hiding the mini player must not move the list.** The bottom content padding keeps reserving the mini player row based on the queue alone. Check in Task 6, step 2: scroll Home slowly past the card; the list must not jump when the mini player appears.

---

### Task 1: `LanjutkanState`

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanState.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/LanjutkanStateTest.kt` (build `PlaybackState` values the way `MiniPlayerTest` does)

**Interfaces:**
- Produces:
  - `internal sealed interface LanjutkanState { data object Welcome; data class Resume(val track: Track, val positionMs: Long, val durationMs: Long?, val playing: Boolean, val source: PlaySource?) }`
  - `internal fun lanjutkanState(state: PlaybackState, source: PlaySource?): LanjutkanState`
  - `internal val LanjutkanState.Resume.fraction: Float`: 0..1, and 0 when the duration is null or 0.
  - `internal fun lanjutkanSubtitle(track: Track, fromLabel: String?): String`: the artists joined with ", ", then ` · ` and `fromLabel` when it is not null.

Rules for `lanjutkanState`:
- The entry is `state.currentEntry`, falling back to `state.queue.playOrder.firstOrNull()`. If there is no entry, return `Welcome`.
- `positionMs` is `state.audio.positionMs` when `currentEntry` is the entry, otherwise 0. It is clamped to `0..durationMs` when the duration is known.
- `durationMs` is `state.audio.durationMs ?: track.durationMs`.
- `playing` is `state.audio.isActive` and only true when `currentEntry` is the entry.

- [ ] **Step 1: Write the failing tests.**
  - `emptyQueueIsWelcome`.
  - `restoredSelectionKeepsPositionAndDuration`: selection on entry 2, `positionMs = 134_000`, `durationMs = 220_000`. Expect `Resume` for entry 2's track, with 134_000 and 220_000.
  - `queueWithoutSelectionShowsFirstEntryAtZero`.
  - `positionIsClampedToDuration`: position 230_000, duration 220_000. Expect 220_000.
  - `durationFallsBackToTrack`: audio duration null, track 200_000. Expect 200_000.
  - `playingOnlyWhenActive`: Playing gives true; Paused gives false.
  - `unknownDurationGivesZeroFraction`: duration null gives fraction 0f; 110_000 of 220_000 gives 0.5f.
  - `subtitleWithAndWithoutSource`: artists `["Senada"]` with `"dari Daily Mix 1"` gives `"Senada · dari Daily Mix 1"`; with `null`, `"Senada"`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.tabs.LanjutkanStateTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement** the interfaces above in `LanjutkanState.kt`.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit.** `feat: derive Lanjutkan state from playback`

### Task 2: New Home order, Moods in Search

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/HomeShelvesViews.kt` (`HomeSection`, `buildHomeSections`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/HomeTab.kt`: render the new sections, and drop the `Personal` and `Moods` branches. `DailyMix` gets its own `when` branch instead of being emitted inside `Recent`. `Lanjutkan` renders a placeholder `item(key = "home-lanjutkan")` until Task 3.
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/SearchTab.kt`: add Moods under `discoverSection`.
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`: pass moods and `navigator::openMood` to `searchTab`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/HomeShelvesTest.kt` (update existing tests) and a new `composeApp/src/commonTest/kotlin/senada/app/tabs/SearchMoodsTest.kt`

**Interfaces:**
- Produces:
  - `HomeSection` becomes: `Lanjutkan`, `Recent(items)`, `DailyMix`, `YouTubeLoading`, `YouTubeDataSaver`, `YouTubeError`, `YouTubeShelf`, and a new `YouTubeRefresh`.
    - `Hero`, `Personal` and `Moods` are removed.
    - `YouTubeRefresh` is a single refresh row, shown when the feed has loaded with no renderable shelves. It replaces the refresh button that lived on Moods.
  - `internal fun buildHomeSections(recentItems: List<RecentHomeItem>, homeShelves: HomeShelvesUiState): List<HomeSection>`. The `discover` parameter is removed.
  - `internal fun searchMoodChips(homeShelves: HomeShelvesUiState): List<MoodChip>`: the feed's moods with a non-blank title and browseId, and empty when the feed is null.
  - `searchTab(...)` gains `moods: List<MoodChip>` and `onOpenMood: (MoodChip) -> Unit`. When the query is blank and the filter is not Lyrics, it renders the moods title and `MoodChipsRow` after `discoverSection`, reusing the composables Home used. Nothing is rendered when `moods` is empty.

- [ ] **Step 1: Write the failing tests** in `HomeShelvesTest`. Replace the old order assertions.
  - `homeOrderIsLanjutkanRecentDailyMixThenShelves`: a loaded feed with 2 shelves gives `[Lanjutkan, Recent, DailyMix, YouTubeShelf(0), YouTubeShelf(1)]`.
  - `homeHasNoPersonalOrMoods`: a feed with moods gives no section of those types. Assert by class name list.
  - `dataSaverShowsSingleNotice`: deferred, no feed: `[Lanjutkan, Recent, DailyMix, YouTubeDataSaver]`.
  - `loadingAndErrorKeepTheirPlace`: loading with no feed ends with `YouTubeLoading`; an error with a feed puts `YouTubeError` before the shelves.
  - `moodsOnlyFeedShowsRefresh`: a feed with moods but no renderable shelves ends with `YouTubeRefresh`.
  - In `SearchMoodsTest`:
    - `searchMoodsEmptyWithoutFeed`;
    - `searchMoodsDropBlankChips`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.tabs.HomeShelvesTest" --tests "senada.app.tabs.SearchMoodsTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** the interfaces above and the rendering changes listed under Files.
- [ ] **Step 4: Run the tests and the build.** `--tests "senada.app.tabs.*" :composeApp:assembleDebug`. Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: reorder Home and move moods to Search`

### Task 3: The Lanjutkan card, and the Recent and Daily Mix restyle

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanLayout.kt` (pure sizes and rules)
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanCard.kt` (card, welcome card, cover glow)
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/VinylSleeve.kt` (sleeve plus `Canvas` record: grooves, accent label, centre hole, no arm)
- Delete: `composeApp/src/commonMain/kotlin/senada/app/tabs/HomeHeroCard.kt`, `composeApp/src/commonTest/kotlin/senada/app/tabs/HomeHeroTest.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/library/PlayStats.kt`: remove `HomeHero`, `homeHero()` and `HERO_PLAYLIST_MIN_PLAYS` if nothing else uses them (grep first).
- Modify: `HomeTab.kt`, `AppShell.kt` (around line 267: replace the `homeHero` flow with `lanjutkanState(state, PlaySourceState.current)`), `composeResources` strings (EN and ID)
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/LanjutkanLayoutTest.kt`

**Interfaces:**
- Consumes: Task 1's `LanjutkanState`, `fraction` and `lanjutkanSubtitle`. From the foundation: `GlassIconButton(onClick, contentDescription, modifier, selected, size, content)`.
- Produces:
  - `internal fun lanjutkanSleeveSize(contentWidth: Dp): Dp`: `contentWidth * 178 / 360`, capped at 220 dp.
  - `internal fun lanjutkanWide(contentWidth: Dp): Boolean`: true at ≥ 600 dp.
  - `internal const val VINYL_TURN_MS = 1_800`.
  - `internal fun vinylSpins(playing: Boolean, motionEnabled: Boolean): Boolean`.
  - `@Composable internal fun LanjutkanCard(state: LanjutkanState, accent: Color?, hidden: FlightHidden, onPlayPause: () -> Unit, onOpen: () -> Unit, onSearch: () -> Unit, onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit, modifier: Modifier = Modifier)`.
    - `FlightHidden` is `enum { None, Disc, Sleeve }`. Task 5 sets it; this task always passes `None`.
    - `onSourceBounds` reports `boundsInWindow()` of the disc and the sleeve on every layout.
  - `homeTab(...)`: `hero: HomeHero` is replaced by `lanjutkan: LanjutkanState`, and it gains `onLanjutkanPlayPause`, `onLanjutkanOpen` and `onSourceBounds`. The card is `item(key = "home-lanjutkan")`.
  - Strings:
    - `home_continue_label`: "LANJUTKAN" / "CONTINUE";
    - `home_continue_from`: "dari %s" / "from %s".

    Reuse the existing welcome and "see all" strings where they exist.

- [ ] **Step 1: Write the failing tests.**
  - `sleeveIs178At360`;
  - `sleeveCappedAt220`: 800 dp gives 220 dp;
  - `wideFrom600`: 599 gives false, 600 gives true;
  - `spinsOnlyWhenPlayingAndMotionOn`: all four combinations.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.tabs.LanjutkanLayoutTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement `LanjutkanLayout.kt`.** Run the test. Expected: PASS.
- [ ] **Step 4: Build the card, following mockup B** (`.superpowers/brainstorm/456-1796822880/content/beranda-lanjutkan.html`, option B).
  - The top glow is a Coil `AsyncImage` of the cover with `size(12)`, drawn scaled up with `FilterQuality.Low`, faded to the background colour.
  - The rotation uses `rememberInfiniteTransition`, only composed while `vinylSpins(...)` is true. When paused, the record keeps its angle.
  - The play button calls `playback.pause()` when playing, otherwise `playback.resume()`.
  - Tapping the sleeve or the disc calls `onOpen`.
  - The old `HomeTopBar` (Senada name and avatar) goes away with `HomeHeroCard`.
  - `Welcome` shows a plain record without a cover and the existing search button.
- [ ] **Step 5: Restyle Recent and Daily Mix** to the spec values in Global Constraints. Their behaviour and click targets stay the same.
- [ ] **Step 6: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 7: Commit.** `feat: Lanjutkan vinyl card on Home`

### Task 4: Hide the mini player while Lanjutkan is visible

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/MiniPlayer.kt` (pure rules next to `showsMiniPlayer`)
- Modify: `AppShell.kt` (visibility only)
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/MiniPlayerTest.kt`

**Interfaces:**
- Produces:
  - `internal fun itemVisibleFraction(itemOffset: Int, itemSize: Int, viewportStart: Int, viewportEnd: Int): Float`: 0..1, and 0 when `itemSize <= 0`.
  - `internal fun miniPlayerShown(hasQueue: Boolean, onHomeRoot: Boolean, lanjutkanVisibleFraction: Float): Boolean`: `hasQueue && !(onHomeRoot && lanjutkanVisibleFraction > 0.30f)`.
  - In `AppShell`:
    - `miniPlayerVisible` comes from `miniPlayerShown(showsMiniPlayer(state), homeRoot, fraction)`. `fraction` comes from `derivedStateOf` over `listState.layoutInfo`, finding key `"home-lanjutkan"`, or 0 if it is absent.
    - `bottomPadding` keeps using `showsMiniPlayer(state)`.

- [ ] **Step 1: Write the failing tests.**
  - `fullyVisibleItemIsOne`;
  - `halfVisibleItemIsHalf`;
  - `itemAboveViewportIsZero`;
  - `hiddenOnHomeAboveThreshold`: fraction 0.31f gives false;
  - `shownAtThreshold`: 0.30f gives true;
  - `shownOffHome`;
  - `hiddenWithoutQueue`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.shell.MiniPlayerTest"`. Expected: FAIL.
- [ ] **Step 3: Implement and wire** as described in Interfaces.
- [ ] **Step 4: Run the tests and the build.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: hide mini player while Lanjutkan is on screen`

### Task 5: The flying vinyl

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/shell/VinylFlight.kt` (pure geometry, `NowPlayingTargetState`, `VinylFlightOverlay`)
- Modify: `AppShell.kt`: create the state, set the source on a Lanjutkan tap, clear it from the mini player's `onOpen` and when `nowPlayingPanel.visible` turns false, and draw the overlay above `NowPlayingScreen`.
- Modify: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/NowPlayingScreen.kt` (`Cover`) and `VinylNowPlaying.kt`/`VinylTurntable.kt`: report the target, and draw nothing while a flight is active.
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/VinylFlightTest.kt`

**Interfaces:**
- Consumes: Task 3's `onSourceBounds` and `FlightHidden`, and the existing `NowPlayingPanelState.progress`.
- Produces:
  - `internal enum class FlightKind { Disc, Cover }`. It is `Disc` when `fullViewTheme == FullViewTheme.Vinyl`, otherwise `Cover`.
  - `@Stable internal class NowPlayingTargetState`. Its properties are `kind`, `source: Rect?` and `target: Rect?`. Its methods:
    - `fun setSource(disc: Rect, sleeve: Rect)`, which stores the rect matching `kind`;
    - `fun clearSource()`;
    - `fun reportTarget(measured: Rect, progress: Float, panelHeightPx: Float)`, which stores `restingTarget(...)`.
  - It is provided through `internal val LocalNowPlayingTarget = staticCompositionLocalOf<NowPlayingTargetState?> { null }`. The future Now Playing redesign must keep calling `reportTarget`.
  - `internal fun restingTarget(measured: Rect, progress: Float, panelHeightPx: Float): Rect`: `measured` shifted up by `(1 - progress) * panelHeightPx`. The panel slides in with `translationY`.
  - `internal fun flightFrame(source: Rect, target: Rect, progress: Float): Rect`: a linear interpolation of left, top, right and bottom, with `progress` clamped to 0..1. The panel's tween already supplies the easing.
  - `internal fun flightActive(source: Rect?, target: Rect?, progress: Float, motionEnabled: Boolean, window: Rect): Boolean`. It is true only when all of these hold:
    - both rects are non-null;
    - `0f < progress < 1f`;
    - motion is on;
    - `source` overlaps `window`.
  - `@Composable internal fun VinylFlightOverlay(state: NowPlayingTargetState, progress: Float, artwork: String?, accent: Color?)`. It draws the disc (reusing the `VinylSleeve` record drawing) or the cover at `flightFrame(...)`.

- [ ] **Step 1: Write the failing tests.**
  - `frameAtZeroIsSource`;
  - `frameAtOneIsTarget`;
  - `frameAtHalfIsMidway`: source (0,0,100,100), target (100,200,400,500) gives (50,100,250,300);
  - `frameClampsProgress`: −0.5 gives the source, 1.5 gives the target;
  - `restingTargetUndoesSlide`: measured top 900 at progress 0.25 with height 1,000 gives top 150;
  - `noFlightWithoutSource`;
  - `noFlightWithoutTarget`;
  - `noFlightAtRest`: progress 0 and 1;
  - `noFlightWithMotionOff`;
  - `noFlightWhenSourceLeftTheWindow`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.shell.VinylFlightTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the pure functions and `NowPlayingTargetState`.** Run the tests. Expected: PASS.
- [ ] **Step 4: Wire it up.**
  - Lanjutkan `onOpen` calls `setSource`, then `navigator.openNowPlaying()`.
  - While `flightActive`, the Home card gets `FlightHidden.Disc` or `FlightHidden.Sleeve`, and Now Playing hides its disc or cover. Otherwise both draw normally.
  - The rotation angle at handoff and the label crossfade are the builder's choice.
- [ ] **Step 5: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: fly the Lanjutkan vinyl into Now Playing`

### Task 6: Emulator check, performance and PR

- [ ] **Step 1: Install on the `senada_jank` AVD.** Play a song to about 2:14, close the app, and reopen it.
  - Home shows that song, at that position.
  - Play continues from that second.
  - The record spins while playing and stops when paused.
- [ ] **Step 2: Check each Review Focus item by hand.** For item 5, scroll slowly past the card: the mini player appears and the list does not jump.
- [ ] **Step 3: Check the flight.**
  - Tap the record: it flies into the vinyl full view.
  - Drag the panel halfway down and back up: it follows without flicker.
  - Close the panel: it returns to the sleeve.
  - Repeat with the classic theme: the cover flies.
  - Repeat with the animation speed set to off: no flight.
- [ ] **Step 4: Check the rest.**
  - Moods appear in Search when the field is empty.
  - After clearing app data, Home shows the welcome card.
  - Landscape or a wide window (≥ 600 dp) shows the sleeve and the text side by side.
- [ ] **Step 5: Measure performance.** Run `adb shell dumpsys gfxinfo senada.app reset`, fling Home up and down for 10 seconds, then read `dumpsys gfxinfo senada.app`. Compare the 90th percentile to the foundation PR's number. The limit is +10%.
- [ ] **Step 6: Push and open the PR** `feat: home vinyl`. Include the results and screenshots from steps 1–5, and the note that the Now Playing redesign must keep calling `NowPlayingTargetState.reportTarget`. Do not merge.
