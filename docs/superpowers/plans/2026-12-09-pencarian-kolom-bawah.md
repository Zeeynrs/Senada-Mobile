# Pencarian Kolom Bawah (Search field in the dock) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On the Search root, the dock morphs into a round return-tab button plus a glass search field that rides above the keyboard. The Search content switches between Browse, History and Results, and Moods become colour tiles.

**Architecture:** Pure rules in two small files decide the mode, back target, content state, filter placement, mini player visibility, mood colours and mood cap, and they carry the tests. `AdaptiveBottomDock` gains a search mode driven by its own animation progress. The field binds to the existing `SearchTabState.query`. `searchTab` renders the state chosen by `searchContent`.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, the foundation's `senada.app.glass`, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-pencarian-kolom-bawah-design.md` (Indonesian).

## Global Constraints

**Branch and commits**
- This needs Home's move of Moods into Search. Branch `feat/search-dock-field` from the tip of `feat/home-vinyl`, or from `origin/main` once Home is merged, in a separate worktree.
- The first commit adds the spec and this plan.
- Use conventional commits, with no Co-Authored-By.
- Open a PR titled `feat: search field in the dock` against `main`. Never merge it.

**Local build environment**
- Run Gradle with `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If the worktree has no `local.properties`, create it with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Use forward slashes.
- Test command: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS can't be compiled on Windows. CI on the PR is the iOS check.

**Hard rules**
- Don't change `AppNavigator`, the search engine, results, filters, lyric search (#128), or the Untukmu and Moods data logic.
- There is no voice search.
- The dock on the other tabs must look and behave as before.
- `AppShell.kt` is over 800 lines, so put new shell code in new files. If `AdaptiveBottomDock.kt` would pass 800 lines, move the search-mode layout to its own file.
- New strings in EN and ID through `appString`. Reuse existing strings where they exist.
- Touch targets are at least 48 dp. Animations follow `LocalSenadaLook`.

**Values from the spec**
- Search mode is on only on the Search root. Catalog pages opened from results use the normal dock, with Search selected.
- The round button shows the return tab's icon: the last of Home, Library or Profile opened before Search, Home by default. Tapping it returns there.
- System back and the iOS edge swipe on the Search root also go to the return tab.
- Scrolling does not shrink the dock in search mode. Entering Search resets a shrunken dock.
- Field placeholder:
  - "Lagu, artis, atau lirik";
  - "Ketik sepotong lirik" when the Lyrics filter is on.

  An × clears the text when there is any. Enter records the search, as today, and closes the keyboard.
- Keyboard open: the field sits just above the keyboard, the filters float just above the field, and the mini player is hidden.
- Keyboard closed: the mini player sits above the field, and the filters sit under the "Cari" title. Closing the keyboard keeps the text.
- Content:
  - **Browse:** the "Cari" title, then Untukmu (tracks as a sideways row of 120 dp covers; the artist and album shelves stay with new tokens; Segarkan kept), then Suasana & genre (a two-column grid of 64 dp tiles, at most 8 plus "Tampilkan semua" in place).
  - **History:** the current history list, with Hapus.
  - **Results:** as today.
- Lyrics filter with an empty field: no Untukmu and no Moods. Show the existing lyric-search hint, or "Ketik sepotong lirik untuk menemukan lagunya".
- Mood colours: six gradients, picked by a stable hash of the mood name.
- The list's bottom padding reserves the search-mode dock, the floating filters and the mini player when each is shown.
- Performance: when opening and closing the keyboard on Search, the 90th-percentile frame time may be at most 10% worse than before this project.

## Review Focus

1. **A brand-new user taps the field** (no history). Expected: Browse stays, not a blank screen. Test in Task 1: `focusedWithoutHistoryShowsBrowse`.
2. **A query of only spaces.** Expected: it counts as empty, with no results request and no empty results screen. Test in Task 1: `blankQueryIsNotResults`.
3. **Opening an artist from results, then pressing back.** Expected: the normal dock while on the artist, then search mode again on the Search root with the text kept. Tests in Task 1: `catalogPageIsNotSearchMode` and `backOutsideRootIsNull`.
4. **Arriving at Search from a catalog page or Now Playing, not from a primary tab.** Expected: the return tab stays the last primary tab, never Search itself. Test in Task 1: `returnTabIgnoresNonPrimary`.
5. **The keyboard closing with text still in the field** (system back, or tapping outside). Expected: the text and results stay, the filters move up, and the mini player returns. Check in Task 4, step 2.

---

### Task 1: Search rules

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/shell/SearchDockRules.kt`
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/SearchContentRules.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/SearchDockRulesTest.kt` and `composeApp/src/commonTest/kotlin/senada/app/tabs/SearchContentRulesTest.kt`

**Interfaces:**
- Produces in `SearchDockRules.kt`:
  - `internal fun dockSearchMode(destination: AppDestination, catalogDepth: Int): Boolean`.
  - `internal fun nextReturnTab(previous: AppDestination, newDestination: AppDestination): AppDestination`: returns `newDestination` when it is `Home`, `Library` or `Profile`, otherwise `previous`.
  - `internal fun searchBackTarget(searchRoot: Boolean, returnTab: AppDestination): AppDestination?`.
  - `internal fun filtersFloatAboveField(searchMode: Boolean, imeVisible: Boolean): Boolean`.
  - `internal fun searchMiniPlayerVisible(hasQueue: Boolean, imeVisible: Boolean): Boolean`.
- Produces in `SearchContentRules.kt`:
  - `internal enum class SearchContent { Browse, History, Results }`.
  - `internal fun searchContent(query: String, focused: Boolean, hasHistory: Boolean): SearchContent`.
  - `internal const val MOOD_TILE_LIMIT = 8`.
  - `internal fun <T> visibleMoods(moods: List<T>, expanded: Boolean, limit: Int = MOOD_TILE_LIMIT): List<T>`.
  - `internal fun moodPaletteIndex(title: String, size: Int = 6): Int`: a stable, non-negative hash mod `size`, with 0 for an empty title. Don't use `String.hashCode()` sign directly; take `Math.floorMod` or an equivalent.

- [ ] **Step 1: Write the failing tests.**
  - `searchRootIsSearchMode`.
  - `catalogPageIsNotSearchMode`: `Search` with depth 1 gives false.
  - `otherTabsAreNotSearchMode`.
  - `returnTabFollowsPrimaryTabs`: `Home` then `Library` gives `Library`; `Library` then `Profile` gives `Profile`.
  - `returnTabIgnoresNonPrimary`: previous `Library` with new `Search` gives `Library`.
  - `searchBackGoesToReturnTabOnRoot`: `(true, Library)` gives `Library`.
  - `backOutsideRootIsNull`.
  - `filtersFloatOnlyWithKeyboardInSearchMode`: all four combinations.
  - `miniPlayerHiddenWhileTyping`: all four combinations.
  - `emptyUnfocusedIsBrowse`.
  - `focusedWithHistoryIsHistory`.
  - `focusedWithoutHistoryShowsBrowse`.
  - `textIsResults`.
  - `blankQueryIsNotResults`: `"   "` with focus and history gives `History`.
  - `moodsCapAtEightUntilExpanded`: 12 closed give 8; 12 expanded give 12; 5 closed give 5.
  - `moodColourIsStableAndInRange`: the same name gives the same index; 200 different names all fall in `0..5`; `""` gives 0.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.shell.SearchDockRulesTest" --tests "senada.app.tabs.SearchContentRulesTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement** the interfaces above.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit.** `feat: search dock and content rules`

### Task 2: The dock's search mode

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/shell/DockSearchField.kt` (the glass field)
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/shell/AdaptiveBottomDock.kt`;
  - `composeApp/src/commonMain/kotlin/senada/app/shell/FloatingNavBar.kt`: the compact circle shows a given tab's icon and runs a given action;
  - `AppShell.kt`: the return tab state, back routing, overlay visibility in search mode, and focus state.
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/DockScrollStateTest.kt` (add one case)

**Interfaces:**
- Consumes: `dockSearchMode`, `nextReturnTab`, `searchBackTarget` and `searchMiniPlayerVisible` from Task 1.
- Produces:
  - `AdaptiveBottomDock(...)` gains these parameters, all defaulting to today's behaviour:
    - `searchMode: Boolean = false`;
    - `returnTab: AppDestination = AppDestination.Home`;
    - `onReturn: () -> Unit = {}`;
    - `searchField: @Composable (Modifier) -> Unit = {}`;
    - `floatingFilters: (@Composable () -> Unit)? = null`.
  - `@Composable internal fun DockSearchField(query: String, onQueryChange: (String) -> Unit, lyrics: Boolean, focusRequester: FocusRequester, onFocusChange: (Boolean) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier)`.
    - It is a `BasicTextField` inside a capsule `GlassPanel`, with a leading search icon, the placeholder from Global Constraints, a trailing × when not empty, `ImeAction.Search`, and a content description of "Cari".
  - `DockScrollState` gains `var locked: Boolean`. While it is true, `onScroll` does not change `compact`.
  - In `AppShell`:
    - `var returnTab by rememberSaveable { mutableStateOf(AppDestination.Home) }`, updated with `nextReturnTab` whenever `navigator.destination` changes;
    - `searchFocused` state;
    - a `FocusRequester`.

- [ ] **Step 1: Write the failing test** `lockedDockIgnoresScroll` in `DockScrollStateTest`: with `locked = true`, a long scroll leaves `compact` false. Run `--tests "senada.app.shell.DockScrollStateTest"`. Expected: FAIL.
- [ ] **Step 2: Add `locked`** to `DockScrollState`. Run the test. Expected: PASS.
- [ ] **Step 3: Build search mode in `AdaptiveBottomDock`.**
  - A `searchProgress` (`animateFloatAsState` with the dock's existing spec) interpolates the tabs to the compact circle and the search button's x and width from the round button to the full remaining width.
  - In search mode the compact circle shows `returnTab`'s icon and calls `onReturn`, without the chevron.
  - When `floatingFilters` is not null, it is placed directly above the row.
- [ ] **Step 4: Wire `AppShell`.**
  - `searchMode = dockSearchMode(navigator.destination, catalogDepth)`.
  - While in search mode:
    - `dockScroll.locked = true`, and call `dockScroll.expand()` when it starts;
    - the dock stays visible with the keyboard open and gets `imePadding()`;
    - mini player visibility uses `searchMiniPlayerVisible(showsMiniPlayer(state), imeVisible)`.
  - Outside search mode, `bottomOverlayVisibility` works as today.
  - Back: in the same place as the Library back handler, register a `PlatformBackHandler` for `searchBackTarget(...)`, and route `backSwipe`'s lambda the same way. Both call `navigator.select(returnTab)`.
  - `onReturn = { navigator.select(returnTab) }`.
  - The field binds to `search.query`. Its `onSearch` calls the existing record-search action, then `focusManager.clearFocus()`.
- [ ] **Step 5: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 6: Commit.** `feat: search field in the dock`

### Task 3: Search content states, Untukmu covers and mood tiles

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/MoodTiles.kt`
- Modify:
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/SearchTab.kt`: `searchTab` renders by `searchContent`. Remove `SearchPillField` from the list.
  - `composeApp/src/commonMain/kotlin/senada/app/tabs/DiscoverSection.kt`: the Untukmu tracks become a sideways row of 120 dp covers.
  - `AppShell.kt`: pass `searchFocused`, `hasHistory`, `filtersFloat` and the bottom reserve. Hand the filter chips to the dock's `floatingFilters` when `filtersFloatAboveField(...)`.

**Interfaces:**
- Consumes: Task 1's `searchContent`, `visibleMoods`, `moodPaletteIndex` and `filtersFloatAboveField`. Task 2's dock parameters. Home's `searchMoodChips` and `onOpenMood`.
- Produces:
  - `internal fun LazyListScope.moodTiles(moods: List<MoodChip>, expanded: Boolean, onToggle: () -> Unit, onOpen: (MoodChip) -> Unit)`. It is a two-column grid of 64 dp tiles, using the six gradients from Global Constraints chosen by `moodPaletteIndex`, followed by a "Tampilkan semua" button when `moods.size > MOOD_TILE_LIMIT` and the tiles are collapsed.
  - `searchTab(...)` gains these parameters:
    - `focused: Boolean`;
    - `filtersFloat: Boolean`: the chips render in the list only when this is false;
    - `moodsExpanded: Boolean` and `onToggleMoods: () -> Unit`, with the state kept in `rememberSaveable` in the shell.

- [ ] **Step 1: Render the three states.**
  - `Browse`: the "Cari" title, the chips (when not floating), the Untukmu cover row plus the existing artist and album shelves, then the "Suasana & genre" title and `moodTiles`. With the Lyrics filter, show the lyric hint instead of Untukmu and the moods.
  - `History`: the title and `searchHistoryItems`.
  - `Results`: the chips (when not floating) and today's result branches.
- [ ] **Step 2: Reserve the bottom space** as described in Global Constraints, so the last result is never hidden.
- [ ] **Step 3: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 4: Commit.** `feat: browse, history and results states in Search`

### Task 4: Emulator check, performance and PR

- [ ] **Step 1: Check the dock on the `senada_jank` AVD.**
  - Open Search from Library: the dock morphs smoothly, and the circle shows the Library icon and returns there.
  - System back on the Search root also returns to Library.
  - Home, Library and Profile docks are unchanged.
- [ ] **Step 2: Check the keyboard.**
  - Tap the field: it rides above the keyboard, the filters float above it, the mini player hides, and History shows (Browse for a user with no history).
  - Type: results appear above the field, and the last one is not covered.
  - Close the keyboard with system back: the text stays, the filters move under the title, and the mini player returns above the field.
  - Pick Lyrics: the placeholder changes, and with an empty field the hint shows instead of Untukmu and the moods.
- [ ] **Step 3: Check the rest.**
  - Open an artist from results: the normal dock. Back: search mode with the text kept.
  - Moods: 8 tiles and "Tampilkan semua" when there are more.
  - TalkBack reaches the field as "Cari".
- [ ] **Step 4: Measure performance.** Open and close the keyboard ten times, with `dumpsys gfxinfo senada.app` before (on the base branch) and after. The limit is +10% on the 90th percentile.
- [ ] **Step 5: Push and open the PR** `feat: search field in the dock`, with screenshots (keyboard open and closed), the results and the numbers. Do not merge.
