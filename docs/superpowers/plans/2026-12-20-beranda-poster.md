# Home Continue Poster Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the top of Home with a full-width poster. The poster is the last song's cover, or a dark welcome poster when nothing has played yet. It replaces the cover with the vinyl peeking out.

**Architecture:** `LanjutkanCard` stays the entry point, but its body becomes a poster in a new file `LanjutkanPoster.kt`. The poster is a full-width square cover with gradients and its text and controls on top. It reports the cover square as the flight source through the existing `onSourceBounds`, so `NowPlayingTargetState` does not change. The flight overlay only learns to cross-fade the cover into the disc for the Vinyl theme. Home-only vinyl code (sleeve, glow, spin and `covered` plumbing) is deleted. The shared disc drawing moves to its own file.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.9.3, material3 1.4.0, Coil 3 (`AsyncImage`), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-20-beranda-poster-design.md`. The user picked mockup D on 2026-12-20; it is at `.superpowers/brainstorm/773-1797724118/content/continue-v2.html`.

## Global Constraints

- Branch `feat/home-poster` from `origin/main`, one PR. The commit that adds the spec and this plan goes first.
- Do not merge, and do not build a release APK or IPA. The user merges and asks for builds.
- Local build environment:
  - `JAVA_HOME=C:/Users/adity/AppData/Local/senada-tools/jdk-17.0.21.1+2`
  - `ANDROID_HOME=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`
  - Never use the system Java 27.
- Cover side: the full content width while the content width is under 600 dp. At 600 dp and wider it is capped at 420 dp.
- Poster artwork comes from `resizeGoogleArtwork(url, 1080)`. Offline artwork (local file) is used as is.
- No new strings. Use:
  - `home_continue_label` ("CONTINUE" / "LANJUTKAN");
  - `home_hero_welcome_reason` ("Welcome to Senada"), shown large;
  - `home_hero_welcome_title` ("Start listening");
  - `offline_find_songs`.
- Remaining time uses the minus sign U+2212: `−2:46`.
- Leave these alone: the Profile and Library vinyl, the Now Playing Vinyl theme, `LanjutkanState`, the mini player rule and the order of Home sections.
- Files stay under 800 lines and functions under 50 lines.
- Evidence screenshots go in `docs/superpowers/plans/evidence/home-poster/`. They are WebP or JPEG, about 540 px wide and at most 150 KB each, never PNG.

## Review Focus

1. **White title on a white cover.** It must stay readable because of the bottom gradient. (Task 4: emulator check with a light cover.)
2. **Flight with an offline cover or a missing cover.** It must not stretch or flash, and the Home cover must reappear when the panel closes. (Task 4: recording at animator scale 5, Standard and Vinyl themes.)
3. **A song with no duration** (stream still loading). The progress bar must be empty with no remaining-time label and no crash. (Task 1 test `remainingTimeIsAbsentWithoutDuration`.)
4. **A position past the duration** (stale restore). It must show `−0:00`, not a negative number. (Task 1 test `remainingTimeNeverGoesNegative`.)
5. **A source with a very long name.** The chip must cut it with an ellipsis on one line, not wrap over the cover. (Task 2: `maxLines = 1` on the chip, checked in Task 4 with a long playlist name.)

---

### Task 1: Pure poster helpers

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanLayout.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanCard.kt`. Replace `lanjutkanSourceLabel` with `lanjutkanChipLabel`, moved into `LanjutkanLayout.kt`.
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/LanjutkanLayoutTest.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/AppLanguageTest.kt:235`

**Interfaces:**
- Produces:
  - `internal const val LANJUTKAN_POSTER_MAX_SIDE_DP = 420f`
  - `internal fun posterArtworkSide(contentWidth: Dp): Dp`
  - `internal fun lanjutkanChipLabel(source: PlaySource?, language: AppLanguage): String`
  - `internal fun lanjutkanRemainingTime(positionMs: Long, durationMs: Long?): String?`
  - `lanjutkanWide(contentWidth: Dp)` stays.
  - `lanjutkanSleeveSize`, `vinylSpins`, `LANJUTKAN_REF_*` and `LANJUTKAN_MAX_SLEEVE_DP` are deleted. Their call sites go away in Task 2; until then, keep them so the build stays green, then delete them in Task 2.

- [ ] **Step 1: Write the failing tests** in `LanjutkanLayoutTest.kt`:

```kotlin
@Test
fun posterFillsNarrowScreensAndCapsOnWideOnes() {
    assertEquals(360f, posterArtworkSide(360.dp).value, 0.01f)
    assertEquals(599f, posterArtworkSide(599.dp).value, 0.01f)
    assertEquals(420f, posterArtworkSide(600.dp).value, 0.01f)
    assertEquals(420f, posterArtworkSide(800.dp).value, 0.01f)
}

@Test
fun chipNamesTheSourceInCapitals() {
    val en = AppLanguage.English
    assertEquals("CONTINUE · DAILY MIX 3", lanjutkanChipLabel(PlaySource.Playlist.fromCatalog("m3", "Daily Mix 3"), en))
    assertEquals("CONTINUE", lanjutkanChipLabel(null, en))
    assertEquals("LANJUTKAN", lanjutkanChipLabel(null, AppLanguage.Indonesian))
}

@Test
fun remainingTimeCountsDownWithAMinusSign() {
    assertEquals("\u22122:46", lanjutkanRemainingTime(91_000, 257_000))
}

@Test
fun remainingTimeIsAbsentWithoutDuration() {
    assertNull(lanjutkanRemainingTime(91_000, null))
    assertNull(lanjutkanRemainingTime(0, 0))
}

@Test
fun remainingTimeNeverGoesNegative() {
    assertEquals("\u22120:00", lanjutkanRemainingTime(300_000, 257_000))
}
```

Add two more assertions:

```kotlin
assertEquals("CONTINUE · TULUS", lanjutkanChipLabel(PlaySource.Artist("Tulus"), en))
assertEquals("CONTINUE · MANUSIA", lanjutkanChipLabel(PlaySource.Album("Manusia"), en))
```

- [ ] **Step 2: Run the tests to make sure they fail**

Run: `./gradlew :composeApp:testDebugUnitTest --tests 'senada.app.tabs.LanjutkanLayoutTest'`

Expected: compilation fails on the unresolved `posterArtworkSide`, `lanjutkanChipLabel` and `lanjutkanRemainingTime`.

- [ ] **Step 3: Implement the three functions** in `LanjutkanLayout.kt`:
  - `posterArtworkSide` returns the width itself when `!lanjutkanWide(width)`, otherwise `LANJUTKAN_POSTER_MAX_SIDE_DP.dp`.
  - `lanjutkanChipLabel` returns the `home_continue_label` string. When there is a source, append `" · "` plus the source name in upper case. The name is the playlist name, artist name or album title; for any other source it is `source.label(language)`. A null or blank name means no suffix.
  - `lanjutkanRemainingTime` returns `"\u2212" + playbackTime((durationMs - positionMs).coerceAtLeast(0))` when `durationMs` is above 0, otherwise `null`.
  - Delete `lanjutkanSourceLabel`, and change its `LanjutkanDetails` call so it still compiles: the subtitle uses `lanjutkanSubtitle(track, null)` until Task 2 removes it.
  - In `AppLanguageTest.kt:235`, swap the `lanjutkanSourceLabel(...)!!` entry for `lanjutkanChipLabel(PlaySource.Playlist.fromCatalog("mix1", "Daily Mix 1"), lang)`.

- [ ] **Step 4: Run the tests to make sure they pass**

Run: `./gradlew :composeApp:testDebugUnitTest --tests 'senada.app.tabs.LanjutkanLayoutTest' --tests 'senada.app.AppLanguageTest'`

Expected: PASS.

- [ ] **Step 5: Commit**

Commit with the message `feat: poster sizing, chip and remaining time helpers`.

---

### Task 2: The poster replaces the vinyl card

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanPoster.kt`, holding:
  - `LanjutkanPoster` (resume);
  - `LanjutkanWelcomePoster`;
  - the chip, the gradients, and the moved progress and play button.
- Rename with `git mv`: `VinylSleeve.kt` becomes `VinylDiscDrawing.kt`. It keeps only:
  - `VINYL_LABEL_RADIUS_RATIO`;
  - `Modifier.drawCachedVinylDisc`;
  - `DrawScope.drawVinylDisc`;
  - `LayoutCoordinates.unclippedBoundsInWindow`;
  - their private helpers.

  It drops `VinylSleeve`, `VinylSleeveDisc`, `VinylSleeveCover`, `VinylDisc`, the spinning code and `DefaultStaticVinylLabelColor`.
- Modify: `LanjutkanCard.kt`. It keeps:
  - `rememberLanjutkanState`, `sameLanjutkanDisplay`, `HomeTopScrim`;
  - `rememberResolvedLanjutkanAccent` (the flight overlay uses it);
  - `LanjutkanCard`.

  Delete the glow (`LanjutkanCoverGlow`, `lanjutkanGlowFadeStops`, `LANJUTKAN_GLOW_OVERFLOW_DP`, `extendBelow`, `GLOW_SAMPLE_PX`) and the old resume and welcome content.
- Modify: `LanjutkanLayout.kt`. Delete `lanjutkanSleeveSize`, `vinylSpins` and their constants; keep `VINYL_TURN_MS` only if something still uses it.
- Modify: `HomeTab.kt:161-170` and `ShellHomeSection.kt` (the `covered` field, `rememberHomeCoveredByPanel` call and pass-through). Remove the `covered` parameter end to end, and delete `rememberHomeCoveredByPanel` from `VinylFlight.kt`.
- Test: `LanjutkanLayoutTest.kt`. Delete `sleeve*`, `vinylSpins*` and `coverGlow*` tests; keep the `lanjutkanWide` and top scrim tests.

**Interfaces:**
- Consumes: Task 1 helpers. Existing pieces:
  - `GlassIconButton`, `GlassPanel`;
  - `rememberLiquidState`, `liquefiable`, `LocalLiquidState`;
  - `HomeCover` or `AsyncImage`;
  - `resizeGoogleArtwork`;
  - `lanjutkanSubtitle`.
- Produces: `LanjutkanCard(state, accent, hidden, onPlayPause, onOpen, onSearch, onSourceBounds, modifier)`. It is the same as today minus `covered`; `onSourceBounds: (disc: Rect, sleeve: Rect) -> Unit` is unchanged.

- [ ] **Step 1: Write `LanjutkanPoster.kt`.** On narrow screens the layout is a `Box` the width of the screen with no horizontal padding, and its height equals the cover side. Stack, from bottom to top:
  1. **Cover square,** `Modifier.size(side)` at the top start:
     - It is a clickable `AsyncImage` with `ContentScale.Crop` and `contentDescription` = track title, and it calls `onOpen`.
     - It carries `.liquefiable(cardLiquidState)` so the glass refracts it.
     - It reports its window rect via `onGloballyPositioned { it.unclippedBoundsInWindow()?.let { r -> onSourceBounds(r, r) } }`.
     - It uses `graphicsLayer { alpha = if (hidden != FlightHidden.None) 0f else 1f }`.
     - The image model is `resizeGoogleArtwork(url, 1080)` for `http` URLs and the raw value otherwise.
     - A blank URL shows the page background with the `SenadaIcons.MusicNote` placeholder that `HomeCover` already draws.
  2. **Bottom gradient,** a vertical brush over the square:
     - transparent until 0.45;
     - `background.copy(alpha = 0.85f)` at 0.82;
     - `background` at 1.0.
  3. **Top gradient:** `Color.Black` alpha 0.35 at 0, falling to 0 at 0.22.
  4. **Chip:**
     - A `GlassPanel` with `RoundedCornerShape(14.dp)`, top-start.
     - Padding: start 18 dp, top = status-bar inset + 10 dp.
     - Text is `lanjutkanChipLabel(...)` at 11 sp, bold, letter spacing 0.9 sp, `maxLines = 1`, ellipsis.
  5. **Bottom block:** a `Column` aligned bottom-start, with horizontal padding 20 dp and bottom padding 4 dp.
     - A `Row` of:
       - the title (30 sp, line height 32 sp, ExtraBold, letter spacing −0.5 sp, `maxLines = 2`, ellipsis, heading semantics) and the artist below it (13 sp, white at alpha 0.75) in a weighted `Column`;
       - the moved `LanjutkanPlayPauseButton` at 56 dp.
     - Then the moved progress bar at 3 dp tall, followed by a time row: `playbackTime(positionMs)` on the left and `lanjutkanRemainingTime(...)` on the right when it is not null.

  `LanjutkanWelcomePoster` has the same square and the same chip position, but no image:
  - The background is a vertical gradient from `SenadaPalette.DarkSurfaceHigh` at the top to `MaterialTheme.colorScheme.background` at the bottom. Over it sits a radial glow of `SenadaPalette.Decoration` at alpha 0.5, centred 30% down, with a radius of 0.6 × side. With no song there is no artwork accent, so the brand stays neutral.
  - The logo is `SenadaMark(Modifier.size(72.dp), tint = Color.White)` from `senada/app/SenadaMark.kt`, centred 30% down the square.
  - Bottom block:
    - `home_hero_welcome_reason` at 30 sp ExtraBold;
    - `home_hero_welcome_title` at 15 sp, alpha 0.75;
    - the moved `WelcomeSearchPill`, 12 dp below.

  On wide screens (`lanjutkanWide`), use a `Row`: the square (420 dp) on the left, then a `Column` with the same chip, text, progress and button, centred vertically. No gradients go over the text there.

- [ ] **Step 2: Rewire `LanjutkanCard`.**
  - It keeps `cardLiquidState`, now fed by the poster cover instead of the glow.
  - It measures the width with `BoxWithConstraints`, and calls `LanjutkanPoster` or `LanjutkanWelcomePoster` by state.
  - The old top padding of 50 dp or more goes away, because the poster starts at the very top.
  - Delete the dead code listed under Files and the `covered` plumbing.

- [ ] **Step 3: Build and run all unit tests**

Run: `./gradlew :composeApp:assembleDebug :composeApp:testDebugUnitTest`

Expected: BUILD SUCCESSFUL. `git grep -n "VinylSleeve\|vinylSpins\|LanjutkanCoverGlow\|covered" -- composeApp/src/commonMain/kotlin/senada/app/tabs composeApp/src/commonMain/kotlin/senada/app/shell` should print nothing about Home. Profile files may still say `covered` for other reasons; check each hit.

- [ ] **Step 4: Quick emulator look** (API 34, debug build): Home shows the poster with a cover and with no history. Screenshot both into the scratchpad for Task 4.

- [ ] **Step 5: Commit**

Commit with the message `feat: Home continue becomes a full-width poster`.

---

### Task 3: Vinyl theme flight cross-fades the cover into the disc

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/VinylFlight.kt`, in `VinylFlightOverlay` and the `FlightKind.Disc` branch.
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/VinylFlightTest.kt` (exists; add to it)

**Interfaces:**
- Produces: `internal fun flightCoverAlpha(kind: FlightKind, progress: Float): Float`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun discFlightStartsAsTheCoverAndEndsAsTheDisc() {
    assertEquals(1f, flightCoverAlpha(FlightKind.Disc, 0f))
    assertEquals(0.5f, flightCoverAlpha(FlightKind.Disc, 0.5f), 0.001f)
    assertEquals(0f, flightCoverAlpha(FlightKind.Disc, 1f))
    assertEquals(1f, flightCoverAlpha(FlightKind.Disc, -0.2f))
}

@Test
fun coverFlightIsAlwaysTheCover() {
    assertEquals(1f, flightCoverAlpha(FlightKind.Cover, 0.7f))
}
```

- [ ] **Step 2: Run it to make sure it fails**

Run: `./gradlew :composeApp:testDebugUnitTest --tests 'senada.app.shell.VinylFlightTest'`

Expected: compilation fails on `flightCoverAlpha`.

- [ ] **Step 3: Implement it.**
  - `flightCoverAlpha` returns `1 - progress.coerceIn(0f, 1f)` for `Disc` and `1f` for `Cover`.
  - In the `Disc` branch, draw `FlyingDisc` under `FlyingCover`. Wrap them as follows; reading `progress()` only inside `graphicsLayer` keeps it out of composition:
    - `FlyingCover` in `Modifier.graphicsLayer { alpha = flightCoverAlpha(kind, progress()) }`;
    - `FlyingDisc` in `graphicsLayer { alpha = 1f - flightCoverAlpha(kind, progress()) }`.

- [ ] **Step 4: Run the tests to make sure they pass**

Run: `./gradlew :composeApp:testDebugUnitTest`

Expected: PASS.

- [ ] **Step 5: Commit**

Commit with the message `feat: cover turns into the disc on the way to Vinyl`.

---

### Task 4: Device-free verification, evidence and PR

**Files:**
- Create: `docs/superpowers/plans/evidence/home-poster/*.webp`, around 540 px wide and at most 150 KB each.
- Add: the spec and this plan. They should already be committed first on the branch; if not, commit them now with `docs: Home continue poster spec and plan`.

- [ ] **Step 1: Emulator, API 34.** Capture these screenshots:
  1. Poster with a dark cover.
  2. Poster with a light cover. Pick a song with a mostly white cover; the title must be readable (Review Focus 1).
  3. Poster for a playlist with a long name, showing the chip cut with an ellipsis (Review Focus 5).
  4. Welcome poster, after `adb shell pm clear` on the debug app.
  5. Wide layout, by temporarily setting `adb shell wm size 1600x2560` and resetting it afterwards.

- [ ] **Step 2: Flight recording.**
  - Set `adb shell settings put global animator_duration_scale 5` and record with `screenrecord`:
    - open from the poster in the Standard theme, then close;
    - switch to the Vinyl theme, then open and close again.
  - Extract frames. Pass when:
    - the cover never stretches;
    - Vinyl shows the cover fading into the disc;
    - the Home cover is back after closing;
    - there is no single-frame flash.
  - Restore the scale to 1 afterwards.
  - Save a contact sheet as evidence.

- [ ] **Step 3: Scroll performance.**
  - Run `adb shell dumpsys gfxinfo senada.app reset`, scroll Home 10 times, then run `dumpsys gfxinfo senada.app`.
  - Do the same on a `main` build.
  - Pass when the branch's 90th percentile is no more than 10% worse than `main`. Put the numbers in the PR.

- [ ] **Step 4: iOS compile**

Run: `./gradlew :composeApp:compileKotlinIosSimulatorArm64`

Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Push and open the PR.**
  - Title: `feat: Home continue becomes a full-width poster`.
  - Body:
    - a summary;
    - before and after screenshots;
    - the flight contact sheet;
    - the gfxinfo numbers;
    - a test plan with a device checklist for the Infinix (poster readability, flight in both themes, welcome poster).
  - Do not merge.
