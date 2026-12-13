# Profil Kartu Pendengar (Profile listener card) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Profile root becomes a listening identity:
- a large listener card with a range switch shared with Stats;
- top songs as numbered records and top artists as circles;
- settings below, reached by a gear that scrolls there and opens the settings search.

**Architecture:** Pure rules (`ProfileRules.kt`) carry the tests. The listening range moves from a `rememberSaveable` in `AppShell` into the saved `Appearance` settings, so Profile and Stats share it and it survives restarts. Profile data wiring moves into a new shell file, which keeps `AppShell.kt` under 800 lines. The card and the shelves are new files, and `ProfileTab` composes them.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-13-profil-kartu-pendengar-design.md` (Indonesian; mockup A in `.superpowers/brainstorm/1292-1797128340/content/profil.html`).

## Global Constraints

**Branch and commits**
- Branch `feat/profile-listener-card` from `origin/main`.
- The first commit adds the spec and this plan.
- Conventional commits, no Co-Authored-By.
- PR title `feat: profile listener card`. Never merge.

**Build**
- `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If missing, create `local.properties` with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`.
- Test: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS is checked by CI on the PR.

**Hard rules**
- Don't change `listeningStats`, how stats are computed, Most Played, the settings pages, `EditProfileSheet`, About, or `PlaybackController`.
- The Stats page changes only in where its range comes from.
- The records are drawn with `drawCachedVinylDisc` from `tabs/VinylSleeve.kt`. Don't change that file's existing functions (Home and the vinyl flight use them). The records never spin.
- Record labels use the cover's colour through `loadArtworkAccent` (or the existing accent cache), not the cover image.
- Cards are solid surfaces, not glass. Dark only, with tokens and `LocalSenadaLook` from the foundation.
- Files under 800 lines (`AppShell.kt` is about 740 lines, so new code goes in new files). Functions under 50 lines.
- EN and ID strings through `appString`.
- Touch targets at least 48 dp.
- No debug logging.
- Commit no evidence PNGs. Attach screenshots only as small JPEG or WebP files (about 540 px wide, at most 150 KB each).

**Values from the spec**
- Page order:
  1. the title "Profil" and a gear;
  2. the listener card;
  3. top songs;
  4. top artists;
  5. the "Pengaturan" heading, then the existing settings groups;
  6. the version card, About, and Developer when unlocked.
- **Gear:** it scrolls to the Pengaturan heading and opens the existing settings search, with the field under that heading. The card and the shelves stay visible while searching. A second tap closes the search. It replaces today's search icon.
- **Card:**
  - photo 52 dp and name. Tapping either opens `EditProfileSheet`; an empty name uses the existing anonymous greeting.
  - "Mendengarkan sejak …" (`profile_listening_since`, as today).
  - The range switch Minggu · Bulan · Tahun · Semua, defaulting to Bulan.
  - Hours and minutes at 40 sp bold.
  - "N putaran · M artis" (`plays`, `distinctArtists`).
  - A compact bar chart about 34 dp tall with no axes. It is daily for Week and Month and monthly for Year and All, the same as Stats, and the tallest bar is white.
  - A faint record cut off at the top-right corner, with its label in the colour of the top song's cover.
  - Tapping the card elsewhere opens Stats.
  - Corner radius 24 dp.
- **Top songs:** at most 5 records of 78 dp in a sideways row, each labelled "1 · Judul" on one line, truncated.
  - Tapping a record plays it with `actions.playAll(listOf(track))`.
  - "Lihat semua" opens **Stats** (`ProfileRoute.Stats`), not Most Played.
- **Top artists:** at most 8 circles of 56 dp in a sideways row, with the name below.
  - Tapping one opens the artist page.
  - If the artist can't be opened (`canOpenArtist` is false, or resolving fails), the tap opens Stats.
- **Artist photos:**
  - Use `knownArtist` (cache) first.
  - Resolve the others in the background only when the data saver is off and Profile is visible, one at a time, at most 8 per range.
  - Without a photo, show the `ProfileAvatar` initials.
  - Tapping an unresolved artist resolves it at that moment.
- **Empty range** (a summary is present, with `listenedMs == 0` and `plays == 0`):
  - the card shows "0 j 0 m";
  - the line "Putar lagu untuk mulai mengisi kartumu" replaces both the plays/artists line and the chart;
  - both shelves are hidden.
- **Loading:** while a new range loads, the last non-null summary stays on screen. Before the very first summary, the card shows a skeleton.
- **Range:** stored in `Appearance` as `listenPeriod` (JSON key `"listenPeriod"`, default Month). Profile and Stats read and write the same value.
- **TalkBack:** the card reads as one summary (name, range, time, plays, artists). Every record and every circle has a label.
- **Performance:** scrolling Profile at the 90th percentile may be at most 10% worse than main.

## Review Focus

1. **An existing install with no `listenPeriod` saved,** or with an unknown value. Expected: it opens on Month, with no crash. Tests in Task 1: `missingListenPeriodDefaultsToMonth` and `parseListenPeriodFallsBackToMonth`.
2. **Switching the range while the data saver is on.** Expected: no network artist lookups; photos come from the cache or show initials. Check in Task 4, step 3.
3. **A new user with no listening at all.** Expected: the card shows zeros with the invitation, no shelves, and no empty chart. Test in Task 1: `zeroSummaryIsEmptyCard`; check in Task 4.
4. **Changing the range on Stats, then going back to Profile.** Expected: Profile shows the same range. Check in Task 4, step 2.
5. **Search open, then leaving the Profile tab and coming back.** Expected: the search is closed, or still consistent, and the page isn't stuck scrolled to settings with an empty field. Check in Task 4, step 2.

---

### Task 1: Rules and the shared, saved range

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileRules.kt`
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/AppearanceStore.kt`: add `listenPeriod`;
  - `composeApp/src/commonMain/kotlin/senada/app/Theme.kt`: add `AppearancePreferences.selectListenPeriod`;
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`: Stats and Profile both use the saved range.
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/ProfileRulesTest.kt` and `composeApp/src/commonTest/kotlin/senada/app/AppearanceTest.kt`

**Interfaces:**
- Produces in `ProfileRules.kt`:
  - `internal const val PROFILE_TOP_TRACKS = 5`
  - `internal const val PROFILE_TOP_ARTISTS = 8`
  - `internal fun profileTopTracks(summary: ListeningSummary?): List<ListeningTrack>`
  - `internal fun profileTopArtists(summary: ListeningSummary?): List<ListeningArtist>`
  - `internal fun profileCardEmpty(summary: ListeningSummary?): Boolean`
  - `internal fun hoursAndMinutes(listenedMs: Long): Pair<Long, Long>`
  - `internal fun parseListenPeriod(name: String?): ListenPeriod`
- Produces elsewhere:
  - `Appearance.listenPeriod: ListenPeriod = ListenPeriod.Month`, saved under the JSON key `"listenPeriod"` as the enum name and read with `parseListenPeriod`.
  - `AppearancePreferences.selectListenPeriod(period: ListenPeriod)`.
  - In `AppShell`, `listenPeriod` comes from `appearance.settings?.listenPeriod ?: ListenPeriod.Month`. Stats' `onPeriod` calls `appearance.selectListenPeriod`. `profileSummary` uses the same range.

- [ ] **Step 1: Write the failing tests.**
  - In `ProfileRulesTest`:
    - `topTracksCapAtFive`: 7 songs give 5, in their original order.
    - `topArtistsCapAtEight`: 12 artists give 8.
    - `nullSummaryGivesEmptyShelves`.
    - `zeroSummaryIsEmptyCard`: `listenedMs = 0` and `plays = 0` give true.
    - `nullSummaryIsNotEmptyCard`: gives false.
    - `listenedSummaryIsNotEmptyCard`.
    - `hoursAndMinutesSplit`: `2_486_000` gives `(0, 41)`; `9_000_000` gives `(2, 30)`; `0` gives `(0, 0)`.
    - `parseListenPeriodFallsBackToMonth`: `"Year"` gives Year; `null`, `""` and `"Decade"` give Month.
  - In `AppearanceTest`:
    - `listenPeriodRoundTrips`: save Year, then load gives Year.
    - `missingListenPeriodDefaultsToMonth`: JSON without the key gives Month.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.tabs.ProfileRulesTest" --tests "senada.app.AppearanceTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the rules and the setting.**
  - Implement the rules and `Appearance.listenPeriod`, then wire `AppShell` so Stats and Profile use the saved range.
  - Remove the old `rememberSaveable` range.
  - Profile keeps showing the last non-null summary while a new one loads: remember the previous value and use it while the flow's value is null.
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: share and save the listening range`

### Task 2: The listener card

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileIdentityCard.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/ListeningStatsScreen.kt`. Make `ListeningChart` usable from the card through a compact mode with no axes, about 34 dp tall and with the tallest bar white. Extract it if that's cleaner. Stats' own chart must look the same as before.
- Strings: the invitation line (EN "Play a song to start filling your card", ID "Putar lagu untuk mulai mengisi kartumu"), and the card's TalkBack summary.

**Interfaces:**
- Consumes: `hoursAndMinutes`, `profileCardEmpty` and `profileTopTracks` from Task 1, and `drawCachedVinylDisc`.
- Produces:
  - `@Composable internal fun ProfileIdentityCard(profile: UserProfile, photo: Any?, listeningSince: Long, summary: ListeningSummary?, period: ListenPeriod, onPeriod: (ListenPeriod) -> Unit, onEdit: () -> Unit, onOpenStats: () -> Unit, modifier: Modifier = Modifier)`.
  - The faint record's label colour comes from the first top song's artwork accent, with a plain label when there is none.

- [ ] **Step 1: Build the card.**
  - Lay it out as in Global Constraints and mockup A.
  - Use a loading skeleton while `summary == null`.
  - Use the empty state when `profileCardEmpty`.
  - The range switch is a segmented control; each segment is a 48 dp target.
  - The card's semantics merge into one summary, while the switch, the photo and the name keep their own actions.
- [ ] **Step 2: Run the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 3: Commit.** `feat: profile listener card`

### Task 3: The shelves, the page order and the gear

**Files:**
- Create:
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTopShelves.kt`: the song records and the artist circles.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/ShellProfileSection.kt`: Profile data wiring moved out of `AppShell` (summary, oldest listening date, artist photos).
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileTab.kt`: the new order, the gear, and search under the heading.
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt`: call the new wiring.
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/ProfileSummaryCards.kt`: delete `ListenerCard`, `ProfileListeningCard`, `ProfileRankings` and their helpers once unused. Delete the file if it ends up empty.

**Interfaces:**
- Consumes: Task 1's rules and range, and Task 2's `ProfileIdentityCard`.
- Produces:
  - `@Composable internal fun ProfileTopTracks(tracks: List<ListeningTrack>, onPlay: (Track) -> Unit, onSeeAll: () -> Unit)`
  - `@Composable internal fun ProfileTopArtists(artists: List<ProfileArtistItem>, onOpen: (ProfileArtistItem) -> Unit)`
  - `internal data class ProfileArtistItem(val artist: ListeningArtist, val found: ArtistResolveResult.Found?)`
  - `@Composable internal fun rememberProfileArtists(summary: ListeningSummary?, saveData: Boolean, visible: Boolean): List<ProfileArtistItem>`. It uses `knownArtist` first, then resolves the rest in order, at most `PROFILE_TOP_ARTISTS`, only when `!saveData && visible`, and is keyed on the artist names.
  - The changed `ProfileTab(...)` takes `summary`, `period`, `onPeriod`, `artists: List<ProfileArtistItem>`, `onPlay: (Track) -> Unit`, `onOpenArtist: (ProfileArtistItem) -> Unit`, plus the existing parameters. It drops the single `artist` parameter.

- [ ] **Step 1: Write a failing test** for the pure part of artist resolution: `knownArtistsNeedNoLookup`. Given 3 artists where 2 are known, only 1 is queued for lookup; with `saveData = true`, 0 are queued. Extract a pure `artistsToResolve(artists, known: (ListeningArtist) -> Boolean, saveData: Boolean, visible: Boolean): List<ListeningArtist>` into `ProfileRules.kt` for it. Run it and see it fail.
- [ ] **Step 2: Implement** `artistsToResolve`, the shelves and `rememberProfileArtists`. Tapping an unresolved artist resolves it then. If `canOpenArtist` is false or the lookup fails, open Stats.
- [ ] **Step 3: Recompose `ProfileTab`.**
  - Put the page in the Global Constraints order.
  - The gear sits in the title row and replaces the search icon. A tap opens the search and brings the Pengaturan heading into view with a `BringIntoViewRequester`, since Profile is one `LazyColumn` item. A second tap closes the search.
  - The card and the shelves stay visible while searching.
  - The search field sits under the heading.
  - Existing search filtering, About and Developer during search, and the version card behave as today.
  - The shelves are hidden for an empty card.
- [ ] **Step 4: Run the tests and the full check.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: profile top songs and artists, settings below`

### Task 4: Emulator check and PR

- [ ] **Step 1: Check the page on the `senada_jank` AVD.**
  - Ask the coordinator for a free emulator serial first, and always use `adb -s <serial>`.
  - Profile shows the card, the shelves, settings, then the version card.
  - The photo or name opens Edit. The card opens Stats.
  - Tapping a record plays the song. Tapping an artist opens the artist page. "Lihat semua" opens Stats.
- [ ] **Step 2: Check the range and the gear.**
  - Switch to Tahun: the card, songs and artists change. Open Stats: it shows Tahun. Change it to Minggu in Stats and go back: Profile shows Minggu. Force-stop and reopen the app: it's still Minggu.
  - The gear scrolls to Pengaturan with the search open. A second tap closes it.
  - Leave the tab with the search open and come back: the page is in a sensible state.
- [ ] **Step 3: Check the edge cases.**
  - A range with no listening: zeros, the invitation, no chart, no shelves.
  - With the data saver on, switching ranges makes no artist network lookups (check logcat or a network log).
  - TalkBack reads the card as one summary.
- [ ] **Step 4: Measure performance.** Run `dumpsys gfxinfo` while scrolling Profile, back to back on an `origin/main` build and on this branch, on the same emulator. The limit is +10% at p90. Note in the PR whether other emulators were running.
- [ ] **Step 5: Push and open the PR.** Push, open `feat: profile listener card` with small screenshots and the numbers, wait for CI to be green (android and ios), and report with worker_done. Never merge.
