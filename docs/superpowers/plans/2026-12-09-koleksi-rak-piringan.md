# Koleksi Rak Piringan (Library vinyl shelf) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Redesign the Library "Semua" view into shortcut pills, a sideways shelf of playlist sleeves with peeking records, and a row of artist circles. Cut the filter chips to three, with a closable fourth chip for shortcut pages.

**Architecture:** The pure rules in `LibraryRules.kt` decide which chips show, where back goes, and how many shelf items appear, and they carry the tests. `librarySection` stays the single state in `AppShell`. Compose code renders the new overview and reuses Home's record drawing, without rotation.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, Coil 3, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-koleksi-rak-piringan-design.md` (Indonesian).

## Global Constraints

**Branch and commits**
- This needs Home's record drawing (`tabs/VinylSleeve.kt`). Branch `feat/library-vinyl-shelf` from the tip of `feat/home-vinyl`, in a separate worktree. Rebase onto `origin/main` as the stack merges.
- The first commit adds the spec and this plan.
- Use conventional commits, with no Co-Authored-By.
- Open a PR titled `feat: library vinyl shelf` against `main`. Never merge it.

**Local build environment**
- Run Gradle with `JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2"`.
- If the worktree has no `local.properties`, create it with `sdk.dir=C:/Users/adity/AppData/Local/Temp/senada-jank-tools/sdk`. Use forward slashes.
- Test command: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`.
- Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- iOS can't be compiled on Windows. CI on the PR is the iOS check.

**Hard rules**
- Don't change `AppNavigator`. Don't change the contents or logic of the Playlist, Artis, Favorit, Offline, Riwayat or Impor views.
- Don't change the order of playlists or artists.
- Keep the shell gesture code (`BackSwipe.kt`) as it is.
- `AppShell.kt` is already over 800 lines, so keep its net growth to a few lines and put new code in new files.
- New strings in EN and ID through `appString`. Touch targets are at least 48 dp.

**Values from the spec**
- Header: the big "Koleksi" title on the left; the + button (`LibraryAddPlaylistButton`) and the profile avatar on the right.
- Chips: Semua · Playlist · Artis.
  - Active chip: white with black text. Inactive: white 8%.
  - On a shortcut page, a fourth chip shows that page's name, active, with an ×.
- Pills: Favorit (pink, heart icon), Offline, Riwayat, Impor. They use the same icons as today's shortcuts, and the row scrolls sideways.
- Playlist shelf:
  - sleeves of 110 dp, with the record peeking out to the right at about 90% of the sleeve size and about 30 dp of space;
  - 16 dp between items;
  - name and song count below each sleeve;
  - at most 12 items;
  - "Semua" opens the Playlist chip.
- The record never spins. Its label uses the cover accent, or white 30% when there is none.
- Tap a sleeve to open the playlist. Long-press for the same menu as the ⋯ button on today's playlist row.
- No playlists: a single empty sleeve with a + and "Buat playlist", which runs the same create action.
- Artist row: 64 dp circles with names, at most 12, and "Semua" opens the Artis chip.
  - No followed artists: the section is hidden.
  - Still loading: three dim empty circles.
- Back: any view other than Semua returns to Semua (system back on Android, the edge swipe on iOS). On Semua, back works as today.

## Review Focus

1. **Arriving on Favorit from Home's Favorit tile.** Expected: the Favorit page with its closable chip, and back returns to Semua, not to Home. Tests in Task 1: `visibleChipsAddShortcutPage` and `backGoesToAllFromEveryOtherView`.
2. **A library with 0 playlists and 0 followed artists.** Expected: the "Buat playlist" sleeve shows, and the Artis section is absent, not an empty header. Test in Task 1: `shelfItemsKeepsEmptyEmpty`. Check in Task 4, step 3.
3. **More than 12 playlists.** Expected: the shelf shows the first 12 in the current order, and "Semua" lists every playlist. Test in Task 1: `shelfItemsCapsAtTwelve`.
4. **Long-pressing a sleeve, then dismissing the menu.** Expected: the playlist is not opened, and the menu is the same one ⋯ opens. Check in Task 4, step 2.
5. **Back on Semua.** Expected: it behaves exactly as today. The Library handler must not swallow it. Test in Task 1: `backIsNullOnAll`.

---

### Task 1: Library rules

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LibraryRules.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/app/tabs/LibraryRulesTest.kt`

**Interfaces:**
- Produces:
  - `internal fun primaryChips(): List<LibraryFilter>`, which returns `[All, Playlists, Artists]`.
  - `internal fun LibraryFilter.isShortcutPage(): Boolean`, true for `Favorites`, `Offline`, `History` and `Imported`.
  - `internal fun visibleChips(current: LibraryFilter): List<LibraryFilter>`: `primaryChips()`, plus `current` when it is a shortcut page.
  - `internal fun libraryBackTarget(current: LibraryFilter): LibraryFilter?`: `All` for every value except `All`, and null for `All`.
  - `internal const val LIBRARY_SHELF_LIMIT = 12`.
  - `internal fun <T> shelfItems(items: List<T>, limit: Int = LIBRARY_SHELF_LIMIT): List<T>`.

- [ ] **Step 1: Write the failing tests.**
  - `primaryChipsAreAllPlaylistsArtists`.
  - `shortcutPagesAreTheFourShortcuts`: check all 7 values.
  - `visibleChipsStayThreeOnPrimaryViews`: `All`, `Playlists` and `Artists` each give 3.
  - `visibleChipsAddShortcutPage`: `Favorites` gives `[All, Playlists, Artists, Favorites]`.
  - `backGoesToAllFromEveryOtherView`: each of the 6 non-`All` values gives `All`.
  - `backIsNullOnAll`.
  - `shelfItemsCapsAtTwelve`: 20 items give the first 12.
  - `shelfItemsKeepsShortListAndEmptyEmpty`: 3 give 3; an empty list gives an empty list.
- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.tabs.LibraryRulesTest"`. Expected: compile FAIL.
- [ ] **Step 3: Implement** the interfaces above.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit.** `feat: library chip and back rules`

### Task 2: Three chips, the closable shortcut chip, and back to Semua

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/LibraryTab.kt` (`LibraryFilterChips`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt` (the back handling around lines 397 and 495)

**Interfaces:**
- Consumes: `visibleChips`, `isShortcutPage` and `libraryBackTarget` from Task 1.
- Produces: `LibraryFilterChips(selected, onSelect)` renders `visibleChips(selected)`.
  - The shortcut-page chip shows an × and has the accessibility label "close <page>". Add the EN and ID string.
  - Tapping it, or its ×, calls `onSelect(LibraryFilter.All)`.

- [ ] **Step 1: Update `LibraryFilterChips`** to the values in Global Constraints.
- [ ] **Step 2: Route back.**
  - `val libraryBack = if (libraryRoot) libraryBackTarget(librarySection) else null`.
  - Register `PlatformBackHandler(enabled = libraryBack != null && !nowPlayingPanel.visible) { librarySection = LibraryFilter.All }` after the existing `PlatformBackHandler`, so it takes priority.
  - In the `backSwipe` lambda, set `librarySection = LibraryFilter.All` when `libraryBack != null`, otherwise do what it does today. Add `|| libraryBack != null` to its `enabled`.
- [ ] **Step 3: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 4: Commit.** `feat: three library chips with closable shortcut chip`

### Task 3: The vinyl shelf overview

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/tabs/LibraryShelves.kt` (pills, playlist shelf, artist row)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/LibraryOverview.kt` (`LibraryToolbar`, `libraryOverviewRows`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/LibraryViews.kt` (extract the playlist menu out of `PlaylistRow`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/VinylSleeve.kt`, only if its record drawing is not already reusable

**Interfaces:**
- Consumes: `shelfItems` from Task 1.
  - From Home, the record drawing in `tabs/VinylSleeve.kt`. If it isn't exposed, extract `@Composable internal fun VinylRecord(labelColor: Color?, rotationDegrees: Float, modifier: Modifier = Modifier)` from it, with no visual change to Home.
  - Existing: `selectPlaylistCover`, `library.playlistCovers`, `ArtworkAccentCache`, `ProfileAvatar`, `LibraryAddPlaylistButton`.
- Produces:
  - `@Composable internal fun PlaylistMenu(playlist: PlaylistSummary, expanded: Boolean, onDismiss: () -> Unit, actions: LibraryActions)`. Both `PlaylistRow`'s ⋯ and the shelf's long-press use it.
  - `internal fun LazyListScope.libraryShelfOverview(library, artists: List<FollowedArtist>?, actions, onSection, onOpenPlaylist, onOpenArtist)`. It replaces `libraryOverviewRows` for `LibraryFilter.All`.

- [ ] **Step 1: Move the avatar** in `LibraryToolbar` to the right, after the + button.
- [ ] **Step 2: Extract `PlaylistMenu`** with no change to `PlaylistRow`'s behaviour. Run `--tests "senada.app.LibraryListsTest"`. Expected: PASS.
- [ ] **Step 3: Build `libraryShelfOverview`** to the values in Global Constraints.
  - The playlist shelf is a `LazyRow` of `shelfItems(library.playlists)`.
    - Use `combinedClickable` with `onClick` opening the playlist and `onLongClick` opening `PlaylistMenu`.
    - The record is `VinylRecord(labelColor, rotationDegrees = 0f)` behind the sleeve.
    - `labelColor` comes from the shared `ArtworkAccentCache`, keyed by the first artwork URL of the playlist cover, or null.
    - Cache the groove drawing with `drawWithCache`.
  - The empty "Buat playlist" sleeve calls the same create action as `LibraryAddPlaylistButton`.
  - Artists: `null` shows three dim circles; empty shows nothing; otherwise `shelfItems(artists)` in a `LazyRow`.
  - Each sleeve, pill and circle has a content description: the playlist name and song count, the page name, or the artist name.
- [ ] **Step 4: Run the full verification.** Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** `feat: vinyl shelf library overview`

### Task 4: Emulator check and PR

- [ ] **Step 1: Check navigation on the `senada_jank` AVD.**
  - Each pill opens its page, with the closable fourth chip.
  - × and system back return to Semua.
  - Open Playlist through "Semua", then press back: it lands on Semua.
  - On Semua, back works as before.
  - Home's Favorit tile opens Favorit.
- [ ] **Step 2: Check the shelf.**
  - Tap opens the playlist.
  - Long-press opens the same menu as ⋯. Dismissing it does not open the playlist.
  - Swiping the shelf does not change tab.
- [ ] **Step 3: Check the empty and long cases.**
  - With app data cleared: the "Buat playlist" sleeve shows, and there is no Artis section.
  - With 13 or more playlists: the shelf shows 12, and "Semua" shows all of them.
- [ ] **Step 4: Check TalkBack.** It reads the chips, the pills, each sleeve and each artist.
- [ ] **Step 5: Push and open the PR** `feat: library vinyl shelf`, with screenshots and the results of steps 1–4. Do not merge.
