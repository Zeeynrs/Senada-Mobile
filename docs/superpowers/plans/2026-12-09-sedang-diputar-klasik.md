# Sedang Diputar Klasik (Now Playing glass refresh) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle the classic Now Playing screen and the vinyl view's buttons with real refracting glass, and replace the position slider with an iOS-style bar that thickens while touched.

**Architecture:** The position bar is a custom composable driven by pure functions in `PositionBarMath.kt`, which carry the tests. Now Playing gets its own local `LiquidState`. The main content is wrapped in a `LocalLiquidState` provider, and the modal sheets are rendered outside it, so they stay solid. Every `PlayerGlassButton`/`playerGlass` use moves to the foundation's glass components, and the old backdrop-copy glass is deleted.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, the vendored `senada.liquid`, the foundation's `senada.app.glass`, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-sedang-diputar-klasik-design.md` (Indonesian).

## Global Constraints

**Branch and commits**
- This depends on the Home project's `NowPlayingTargetState`. Branch `feat/now-playing-glass` from the tip of `feat/home-vinyl`, in a separate worktree. Rebase onto `origin/main` once the foundation and Home merge.
- The first commit adds the spec and this plan.
- Use conventional commits, with no Co-Authored-By.
- Open a PR titled `feat: now playing glass refresh` against `main`. Never merge it.

**Local build environment**
- Run Gradle with `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If the worktree has no `local.properties`, create it with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Use forward slashes.
- Test command: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS can't be compiled on Windows. CI on the PR is the iOS check.

**Hard rules**
- Do not change `PlaybackController`. Use the existing `seekTo(positionMs: Long)`, `pause()`, `resume()`, `previous()` and `next()`.
- The layout, the menu ⋯ contents, the sheet contents, the lyric behaviour, the background colours (`playerBackdropFromCover`) and `primary` stay unchanged.
- The classic `Cover` keeps calling `NowPlayingTargetState.reportTarget` and keeps hiding during a flight, exactly as the Home project left it.
- `NowPlayingScreen.kt` is 741 lines. Put new code in new files so that no file passes 800 lines.
- Animations follow `LocalSenadaLook`. With animations off, the bar switches thickness without animating.

**Values from the spec**
- Header close and theme buttons: glass, 40 dp.
- Like and ⋯: glass, 36 dp.
- Play/pause: a `GlassKind.Lens` button, 68 dp, white icon. Previous and next stay plain white icons.
- Bottom row (Lyrics, Sleep timer, Audio Lab, Queue): one glass capsule, 52 dp tall, the content width.
- The same glass buttons appear in the vinyl view, including the lens play button. The vinyl layout does not change.
- Sleep timer: it shows its active state as it does today. There is no new remaining-time label.
- Queue rows: a plain white 12% fill directly over the background. No refraction and no backdrop copy.
- Lyrics/Queue view header buttons (sync, settings, close): glass.
- Modal sheets (Sleep timer, ⋯ menu, theme picker): solid. They must never see the local `LiquidState`.
- Vinyl: the spinning `VinylTurntable` is not a refraction source.
- Every touch target is at least 48 dp.
- Position bar:
  - Idle: 4 dp, white fill on white 22%.
  - While touched: 10 dp, white fill on white 30%.
  - Thickness spring: `dampingRatio` 0.7, `StiffnessMediumLow`.
  - Time labels: white 60% while idle, white 100% while dragging. Position on the left, remaining time on the right (`-1:26`).
  - The touch area is 48 dp tall and keeps `excludeSystemGestures()`.
  - Seek once, on release.
  - Hold the scrub after release until the reported position is within 1,500 ms of the target, or 800 ms have passed, whichever comes first.
  - Accessibility: `progressBarRangeInfo`, a `setProgress` action, 5,000 ms steps, and the same `contentDescription` and `stateDescription` text as today.
- Performance: the 90th-percentile frame time may be at most 10% worse than before this project, in each of three scenarios:
  - opening and dragging the classic panel;
  - the vinyl view while playing, for 10 seconds;
  - scrolling the queue.

  If a scenario is over budget, turn like and ⋯ solid first, then measure again.

## Review Focus

1. **The song changes while the user is dragging** (auto-advance at the end). Expected: releasing does not seek the new song to the old fraction. Test in Task 1: `noSeekWhenTrackChangedDuringDrag`.
2. **A plain tap with no drag.** Expected: one seek to the tapped spot, and the bar does not flash back to the old position. Test in Task 1: `tapSeeksToTappedFraction`, plus the `holdScrub` tests.
3. **Seeking while paused.** The player may not report the new position until playback resumes. Expected: the bar keeps the new spot, and is released after 800 ms at most. Test in Task 1: `holdReleasesAfterTimeout`.
4. **A drag that runs past either end of the bar.** Expected: it clamps to 0:00 or the end, never a negative time. Tests in Task 1: `fractionClampsOutsideBar` and `remainingNeverNegative`.
5. **"Kurangi transparansi" on, or Android 12 and below.** Expected: every Now Playing glass element is solid or uses the backup tint, with nothing invisible or transparent. Check in Task 4, step 3.

---

### Task 1: Position bar math

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/PositionBarMath.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/nowplaying/PositionBarMathTest.kt`

**Interfaces:**
- Produces:
  - `internal fun scrubFraction(x: Float, width: Float): Float`: clamped to 0..1, and 0 when `width <= 0`.
  - `internal fun scrubPositionMs(fraction: Float, durationMs: Long): Long`.
  - `internal fun remainingLabelMs(positionMs: Long, durationMs: Long): Long`: never negative.
  - `internal fun shownFraction(scrub: Float?, positionMs: Long, durationMs: Long?): Float`.
  - `internal fun seekTargetOnRelease(scrub: Float?, durationMs: Long?, startedOnEntry: Long?, currentEntry: Long?): Long?`: null when there is no scrub, the duration is null or ≤ 0, or the entry changed.
  - `internal fun holdScrub(targetMs: Long, reportedMs: Long, elapsedMs: Long): Boolean`: true while `|reported − target| > 1_500` and `elapsedMs < 800`.
  - `internal const val POSITION_A11Y_STEP_MS = 5_000L`.

- [ ] **Step 1: Write the failing tests.**
  - `fractionAtEdgesAndMiddle`: width 300 with x 0, 150 and 300 gives 0f, 0.5f and 1f.
  - `fractionClampsOutsideBar`: x −20 gives 0f; x 340 gives 1f.
  - `fractionZeroForZeroWidth`.
  - `halfOf220sIs110s`: `scrubPositionMs(0.5f, 220_000)` gives 110_000.
  - `remainingNeverNegative`: position 230_000 with duration 220_000 gives 0.
  - `shownUsesScrubFirst`: scrub 0.25f with position 110_000 of 220_000 gives 0.25f.
  - `shownUsesPositionWithoutScrub`: gives 0.5f.
  - `shownZeroForUnknownDuration`.
  - `tapSeeksToTappedFraction`: scrub 0.5f, duration 220_000, same entry 7 → 7, gives 110_000.
  - `noSeekWhenTrackChangedDuringDrag`: entries 7 → 8, gives null.
  - `noSeekWithoutDuration`.
  - `noSeekWithoutScrub`.
  - `holdWhileFarFromTarget`: target 110_000, reported 40_000, elapsed 100 gives true.
  - `holdReleasesNearTarget`: reported 109_000 gives false.
  - `holdReleasesAfterTimeout`: reported 40_000, elapsed 800 gives false.
  - `a11yStepIsFiveSeconds`.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.nowplaying.PositionBarMathTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement** the interfaces above.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit.** `feat: position bar math`

### Task 2: The iOS-style position bar

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/PositionBar.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/NowPlayingControls.kt`: `NowPlayingPosition` keeps its signature `(audio: SampleAudioState, playback: PlaybackController, scale: Float)` and now renders `PositionBar`. Delete `NowPlayingProgressBar` and the Material `Slider` use.

**Interfaces:**
- Consumes: everything from Task 1.
- Produces: `@Composable internal fun PositionBar(positionMs: () -> Long, durationMs: Long?, entryId: Long?, enabled: Boolean, onSeek: (Long) -> Unit, scale: Float, semanticsLabel: String, semanticsState: String, modifier: Modifier = Modifier)`.
  - `NowPlayingPosition` passes the same position flow, the label and state strings it computes today, `audio.canSeek` as `enabled`, `audio.selection?.queueEntryId` as `entryId`, and `playback::seekTo` as `onSeek`.

- [ ] **Step 1: Implement `PositionBar`.**
  - `pointerInput(enabled, durationMs)` with `detectTapGestures` (tap: set the scrub, release at once) and `detectHorizontalDragGestures` (start, move and end update the scrub).
  - On release, call `onSeek(seekTargetOnRelease(...) ?: return)` once.
  - Then keep the scrub while `holdScrub(...)` is true. Check it each frame with `withFrameMillis`, or on each position change.
  - Thickness and colours follow Global Constraints. The labels sit below the bar, as today.
  - Semantics:
    - `progressBarRangeInfo(fraction, 0f..1f)`;
    - `setProgress` maps to `onSeek(scrubPositionMs(value, duration))`;
    - `contentDescription = semanticsLabel`, `stateDescription = semanticsState`;
    - custom actions "forward" and "back" step by `POSITION_A11Y_STEP_MS`. Use the existing strings if present, otherwise add EN and ID strings.
- [ ] **Step 2: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 3: Commit.** `feat: iOS-style position bar in Now Playing`

### Task 3: Glass in Now Playing and the vinyl view

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/NowPlayingGlass.kt` (the local liquid wrapper, the capsule and the lens play button)
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/glass/GlassIconButton.kt`: add `kind: GlassKind = GlassKind.Panel`. Existing callers don't change.
  - `NowPlayingScreen.kt` (`PlayerMainContent`, `PlayerHeader`, `PlayerTrack`, the sheet placement);
  - `NowPlayingControls.kt` (`NowPlayingControls`, `TransportButton` for the play button);
  - `SleepTimerButton.kt`;
  - `VinylNowPlaying.kt`;
  - `NowPlayingSheets.kt` (the three header buttons and the queue row background);
  - `NowPlayingBackdrop.kt` (delete `playerGlassBackdrop` once it is unused).

**Interfaces:**
- Consumes:
  - From the foundation: `GlassIconButton(onClick, contentDescription, modifier, selected, size, content)`, `GlassPanel(shape, modifier, kind, content)`, `GlassKind` and `LocalLiquidState`.
  - From the vendored library: `rememberLiquidState()` and `Modifier.liquefiable(state)`.
- Produces:
  - `@Composable internal fun NowPlayingGlassScope(content: @Composable (source: Modifier) -> Unit)`.
    - It creates one `rememberLiquidState()` and provides it as `LocalLiquidState` to `content`.
    - It hands `content` the `Modifier.liquefiable(state)` to put on the backdrop, the cover and the text.
    - The `VinylTurntable` does not get it.
  - `@Composable internal fun GlassCapsule(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit)`: a 52 dp, fully rounded `GlassPanel`.
  - `PlayerGlassButton`, `playerGlass()` and `PlayerGlassStyle` are deleted. Every caller uses `GlassIconButton` with the sizes from Global Constraints.

- [ ] **Step 1: Wrap the main content and keep the sheets outside.**
  - The `AnimatedContent` holding the main content, the vinyl view and the Lyrics/Queue view goes inside `NowPlayingGlassScope`.
  - `FullViewThemeSheet`, the sleep-timer sheet and the ⋯ menu render outside it.
- [ ] **Step 2: Swap the buttons.**
  - Header: 40 dp. Like and ⋯: 36 dp. Play: 68 dp `GlassKind.Lens`.
  - Bottom row: put the four buttons inside `GlassCapsule` as plain icons. They keep their click targets and `primary` tint when active.
  - Vinyl: the same buttons, through the shared composables.
  - Lyrics/Queue header: glass buttons. Queue rows: a white 12% fill.
- [ ] **Step 3: Delete the old glass.** Run `git grep -n "PlayerGlassButton\|playerGlass\|PlayerGlassStyle\|playerGlassBackdrop" -- composeApp/src`. Expected: no matches.
- [ ] **Step 4: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: liquid glass buttons in Now Playing`

### Task 4: Emulator check, performance and PR

- [ ] **Step 1: Check the position bar on the `senada_jank` AVD.**
  - Drag the bar: it thickens, the time follows, and the sound does not stutter.
  - Release: one seek, and no jump back.
  - Tap the middle: it jumps there.
  - Drag past both ends: it clamps.
  - Seek while paused: the bar holds the spot.
  - With TalkBack on, swipe up and down on the bar: it moves by 5 seconds.
- [ ] **Step 2: Check the glass.**
  - The buttons refract the cover and the background, in both classic and vinyl.
  - The Lyrics/Queue view: the header buttons are glass and the rows are see-through.
  - The Sleep timer sheet, the ⋯ menu and the theme picker are solid.
  - The flight from Home into the classic view still works.
- [ ] **Step 3: Turn on "Kurangi transparansi".** Every glass element is solid. If an Android 12 image is available on the machine, check the backup tint there too. If not, say so in the PR.
- [ ] **Step 4: Measure the three performance scenarios** from Global Constraints with `adb shell dumpsys gfxinfo senada.app reset` and `dumpsys gfxinfo senada.app`, before (on the base branch) and after. Apply the fallback if a scenario is over budget, and report it.
- [ ] **Step 5: Push and open the PR** `feat: now playing glass refresh`, with the results, screenshots, and any fallback that was applied. Do not merge.
