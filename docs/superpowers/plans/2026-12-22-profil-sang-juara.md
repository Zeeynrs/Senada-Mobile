# Profile Top Tracks Poster Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On Profile, show the most played song as a wide poster with a big "1" and songs 2–5 as ranked rows, and remove the vinyl disc from the identity card.

**Architecture:** Ranking, poster size and subtitle rules are pure functions in `ProfileRules.kt`. A new file `ProfileTopTracks.kt` draws the poster and rows, and reuses the Home poster's shade and text scrim. `ProfileTopShelves.kt` keeps the shared shelf header and Top artists. The Profile-only accent code is deleted with the last disc that used it.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.9.3, material3 1.4.0, Coil 3, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-22-profil-sang-juara-design.md`. The user picked mockup A on 2026-12-22 and asked to remove the identity card disc too.

## Global Constraints

- Branch `feat/profile-champion` from `origin/main`, in its own worktree, one PR. The first commit adds the spec and this plan.
- Do not merge, and do not build a release APK or IPA. The user decides both.
- Local build: `JAVA_HOME=C:/Users/adity/AppData/Local/senada-tools/jdk-17.0.21.1+2`, `ANDROID_HOME=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Never the system Java 27.
- Poster: content width × 2/3 high, 24 dp corners, `ContentScale.Crop`. At content width ≥600 dp the poster is 420 dp wide with the rows to its right.
- Poster text: number 84 dp (does not grow with the system font size), title 20 sp on one line, "Artist · 24 plays" on one line. Glass circle 46 dp.
- Rows: at least 52 dp high, cover 40 dp with 9 dp corners. No card, dividers or sideways scroll.
- No new strings, libraries or tables. Plays use `Res.plurals.profile_play_count`; the spoken rank uses `Res.string.profile_top_track_a11y`.
- Tapping plays the song through the existing `onPlay: (Track) -> Unit`.
- Leave alone: Top artists, the Statistics page, the Library discs and the Vinyl theme.
- Files stay under 800 lines and functions under 50 lines.
- Evidence goes in `docs/superpowers/plans/evidence/profile-champion/` as WebP or JPEG, about 540 px wide, at most 150 KB each, never PNG.

## Review Focus

1. **White text on a light cover, at font scale 1.3.** Title, plays and number must stay readable. (Task 3, emulator.)
2. **Only one song played.** The poster shows alone, with no empty gap or empty list beside it on wide screens. (Task 1 test `singleTrackHasNoFollowers`; Task 3, emulator.)
3. **A song without an artist name.** The subtitle is only "3 plays", with no leading separator. (Task 1 test `subtitleSkipsBlankArtists`.)
4. **Glass inside the page that feeds the dock's glass.** The poster must use its own liquid state; using the page's state would make the page sample itself. (Task 2, step 2.)
5. **A song without a cover, or offline.** A dark background with a note icon, and the text still readable. (Task 2 uses `HomeCover`; Task 3, emulator.)

---

### Task 1: Ranking, size and subtitle rules

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileRules.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/ProfileRulesTest.kt`

**Interfaces:**
- Consumes: `posterArtworkSide(contentWidth: Dp): Dp` from `LanjutkanLayout.kt`; `lanjutkanSubtitle(track: Track, fromLabel: String?): String` from `LanjutkanState.kt`.
- Produces:
  - `internal data class RankedTrack(val rank: Int, val item: ListeningTrack)`
  - `internal data class ProfileRanking(val champion: RankedTrack, val followers: List<RankedTrack>)`
  - `internal fun profileRanking(tracks: List<ListeningTrack>): ProfileRanking?`
  - `internal fun championPosterSize(contentWidth: Dp): DpSize`
  - `internal fun topTrackSubtitle(track: Track, playsText: String): String`

- [ ] **Step 1: Write the failing tests.** Add a private helper `ranked(count: Int): List<ListeningTrack>` that builds tracks `t1`, `t2`, … with the existing `sampleTrack`.

```kotlin
@Test
fun noTracksGiveNoRanking() = assertNull(profileRanking(emptyList()))

@Test
fun singleTrackHasNoFollowers() {
    val ranking = assertNotNull(profileRanking(ranked(1)))
    assertEquals(1, ranking.champion.rank)
    assertEquals("t1", ranking.champion.item.track.id)
    assertEquals(emptyList(), ranking.followers)
}

@Test
fun followersKeepTheirRank() {
    assertEquals(listOf(2), assertNotNull(profileRanking(ranked(2))).followers.map { it.rank })
    val five = assertNotNull(profileRanking(ranked(5)))
    assertEquals(listOf(2 to "t2", 3 to "t3", 4 to "t4", 5 to "t5"), five.followers.map { it.rank to it.item.track.id })
}

@Test
fun championPosterIsTwoThirdsHighAndCapsOnWideScreens() {
    assertEquals(DpSize(330.dp, 220.dp), championPosterSize(330.dp))
    assertEquals(DpSize(420.dp, 280.dp), championPosterSize(600.dp))
    assertEquals(DpSize(420.dp, 280.dp), championPosterSize(900.dp))
}

@Test
fun subtitleJoinsArtistAndPlays() =
    assertEquals("Bruno Mars · 24 plays", topTrackSubtitle(sampleTrack("a", "It Will Rain", "Bruno Mars"), "24 plays"))

@Test
fun subtitleSkipsBlankArtists() =
    assertEquals("3 plays", topTrackSubtitle(sampleTrack("a", "It Will Rain", " "), "3 plays"))
```

- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.tabs.ProfileRulesTest"`. Expected: compilation fails with unresolved reference `profileRanking`.
- [ ] **Step 3: Implement** the five declarations in `ProfileRules.kt`. `championPosterSize` takes its width from `posterArtworkSide`; `topTrackSubtitle` delegates to `lanjutkanSubtitle`.
- [ ] **Step 4: Run** the same command. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `feat: ranking and poster size rules for Profile top tracks`.

### Task 2: Poster, rows and disc removal

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTopTracks.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTopShelves.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/LanjutkanPoster.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileIdentityCard.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileRules.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/ProfileRulesTest.kt`

**Interfaces:**
- Consumes: everything Task 1 produces; `HomeCover`, `GlassPanel`, `LocalLiquidState`, `rememberLiquidState`, `Modifier.liquefiable`, `glassIconShadow`, `lanjutkanWide`, `SHARED_COVER_ARTWORK_PX`.
- Produces: `ProfileTopTracks(tracks: List<ListeningTrack>, onPlay: (Track) -> Unit, onSeeAll: () -> Unit)`. Same signature as today, so `ProfileTab.kt` does not change.

- [ ] **Step 1: Share the Home poster's shading.** In `LanjutkanPoster.kt`, make `posterTextScrim` `internal` and change `PosterShade` to `internal fun BoxScope.PosterShade(topAlpha: Float = TOP_SHADE_ALPHA, bottomAlpha: Float = 1f)`. `bottomAlpha` is the alpha of the last gradient stop, and the 0.82 stop becomes `0.85f * bottomAlpha`. Home and `VinylFlight` keep the defaults and look the same.
- [ ] **Step 2: Create `ProfileTopTracks.kt`** and move `ProfileTopTracks` into it. `ProfileShelfHeader` becomes `internal` and stays in `ProfileTopShelves.kt`.
  - `ProfileTopTracks`: returns early when `profileRanking` is null, then draws the header and a `BoxWithConstraints`. Narrow: `Column` of poster, 8 dp gap, rows. `lanjutkanWide(maxWidth)`: `Row` with a 24 dp gap, poster left, rows in `weight(1f)` right; with no followers, only the poster.
  - `ChampionPoster(ranked, size, onClick)`: a `Box` of `championPosterSize`, clipped to 24 dp corners. It is one button and merges its semantics.
    - It creates its own `rememberLiquidState()` when `LocalSenadaLook.current.glass`, otherwise null. It never uses the page's `LocalLiquidState`.
    - Liquefiable backdrop: `HomeCover` at `SHARED_COVER_ARTWORK_PX`, plus `PosterShade(topAlpha = 0f, bottomAlpha = 0.88f)`.
    - Bottom block with `posterTextScrim()`: number, then title and subtitle in `weight(1f)`, then the glass circle. Title and number carry the same text shadow as the Home title.
    - The circle is `GlassPanel(CircleShape)` with `SenadaIcons.Play`. It has no click handler or description of its own.
    - The number's size is 84 dp converted with `LocalDensity` `toSp()`, so the system font size does not change it.
  - `FollowerRow(ranked, onClick)`: rank in a fixed-width slot, `HomeCover` at 144 px, title and artist, plays text at the end. Clickable across the full width. Do not clip the text's left edge.
  - Semantics for both: content description `profile_top_track_a11y` + ", " + `topTrackSubtitle`, with the inner texts cleared.
- [ ] **Step 3: Remove the discs.** Delete `ProfileTrackRecord` from `ProfileTopShelves.kt`. From `ProfileIdentityCard.kt` delete `ProfileCardBackdropDisc`, `rememberProfileArtworkAccent`, `profileAccentCache`, `PROFILE_ACCENT_ARTWORK_PX` and the `topArtwork` / `discAccent` values. Delete `shouldFetchProfileAccent` and its two tests (`profileAccentFetchIsSkippedWhenDataSaverOn`, `profileAccentFetchRunsOnlyForUncachedNonBlankUrlWhenDataSaverOff`). Remove unused imports.
- [ ] **Step 4: Check for leftovers.** Run `git grep -n "rememberProfileArtworkAccent\|shouldFetchProfileAccent\|ProfileTrackRecord\|ProfileCardBackdropDisc" -- composeApp`. Expected: no output.
- [ ] **Step 5: Run** `./gradlew :composeApp:assembleDebug :composeApp:testDebugUnitTest :composeApp:compileKotlinIosSimulatorArm64`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `feat: Profile top tracks lead with a champion poster`.

### Task 3: Emulator check and evidence

**Files:**
- Create: `docs/superpowers/plans/evidence/profile-champion/*.webp`

**Interfaces:**
- Consumes: the debug build from Task 2, on the `senada_jank` AVD.

- [ ] **Step 1: Check these states** and save a screenshot of each: 5 songs; 1 song; 2 songs; light cover at font scale 1.3 with a long title; a song without a cover; wide (`wm size 1600x2560`, density 320); glass turned off in Settings. Expected: text readable, nothing cut at the left edge, no disc on the identity card.
- [ ] **Step 2: Tap the poster and a row.** Expected: that song starts playing.
- [ ] **Step 3: Compare scrolling.** `dumpsys gfxinfo` p90 while scrolling Profile, on this branch and on `main`, same data and steps. Expected: the branch is within 10% of `main`. If it is not, find the cause before going on.
- [ ] **Step 4: Restore** font scale, `wm size`, `wm density` and the glass setting, and stop the emulator that was started.
- [ ] **Step 5: Commit** `docs: Profile champion poster evidence`.
