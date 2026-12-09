# Crossfade yang Membaca Lirik — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** When the user turns on "Potong outro panjang", the crossfade to the next song starts 1.5 s after the last sung word instead of near the end, but only when the outro is at least 20 s long.

**Architecture:** A pure function reads when the vocals end from the synced lyrics (`lyrics/VocalEnd.kt`). A second pure function decides the cut point, guarding outro length and audio length (`playback/OutroTrim.kt`). `PlaybackController` gets two new lambdas: `trimOutros` (the switch is on and the track isn't marked) and `vocalEndFor` (fetch lyrics, return the vocal end in audio time). It fetches per queue entry in the background, schedules the crossfade at whichever point comes first, and publishes a notice that carries the trimmed track. `PlaybackSetup` builds the lambdas from stores read straight from disk, as it already does for `crossfadeSeconds`. The UI adds a switch, a "Biarkan utuh" button next to the notice, and a toggle in the ⋯ menu.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, kotlinx.coroutines(-test), kotlinx.serialization.json, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-crossfade-membaca-lirik-design.md`

## Global Constraints

- Work on a new branch `feat/lyric-aware-crossfade` from `origin/main`, in a separate worktree, because the main checkout has uncommitted work on `feat/lyric-search`. The first commit adds the spec and this plan.
- Exact values from the spec: outro threshold **20 000 ms**, gap after the last vocal **1 500 ms**, maximum gap between the audio length and `Track.durationMs` **3 000 ms**, estimate for a line with no end time **6 000 ms**.
- `trimLongOutros` defaults to **false**, including for old settings JSON.
- The per-song mark is **not** part of the library backup (`backup/`).
- Every user-facing text goes through a resource in `values/strings.xml` and `values-id/strings.xml` (EN and ID).
- Lyrics are fetched only while the switch is on, crossfade > 0, and the track isn't marked. Failures are swallowed (`CancellationException` is rethrown) and fall back to the normal crossfade.
- Fetching lyrics must never delay resolving the audio address or `crossfadeInto`.
- Test command from the repo root: `./gradlew :composeApp:testDebugUnitTest --tests "<class>"`. Full verification: `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`.
- Commits use conventional format (`feat:`, `test:`), with no Co-Authored-By.

## Review Focus

1. **Lyrics arrive after the cut point has passed**, for example on a slow network. Expected: no trimming, the normal crossfade at the end. Test in Task 5: `lyricsThatArriveAfterTheCutPointKeepTheNormalFade`.
2. **The user marks a song "Putar outro utuh" from the menu while it is playing**, after the vocal end was already fetched. Expected: no trimming. The controller re-checks `trimOutros` at the cut point. Test in Task 5: `markingTheSongWhileItPlaysKeepsItsOutro`.
3. **The user seeks into the outro, past the cut point.** Expected: the outro keeps playing and the normal crossfade happens at the end. Test in Task 5: `seekingPastTheCutPointKeepsTheOutro`.
4. **Fetching lyrics fails or throws.** Expected: the song plays and crossfades as it does today, with no notice. Test in Task 5: `aFailedLyricsFetchKeepsTheNormalFade`.
5. **Repeat one, or no next song in the queue.** Expected: no trimming and no "outro dipotong" notice. Test in Task 5: `repeatOneNeverTrimsOrNotifies`.

---

### Task 1: Vocal end from the lyrics

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/lyrics/VocalEnd.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/lyrics/VocalEndTest.kt`

**Interfaces:**
- Consumes: `LyricsDocument`, `LyricLine`, `LyricWord` (existing).
- Produces: `internal fun vocalEndMs(document: LyricsDocument, offsetMs: Int): Long?` and `internal const val LINE_ONLY_VOCAL_ESTIMATE_MS = 6_000L`.

- [ ] **Step 0: Prepare the branch.** `git worktree add ../Senada-Mobile-outro -b feat/lyric-aware-crossfade origin/main`. Copy the spec and this plan from the main checkout into the worktree, then commit: `docs: spec and plan for lyric-aware crossfade`.

- [ ] **Step 1: Write the failing tests** in `VocalEndTest`:

```kotlin
private fun word(start: Long, duration: Long) = LyricWord(start, duration, "la")

@Test fun wordTimingWinsWhenItEndsLaterThanTheLine() =
    assertEquals(11_500L, vocalEndMs(LyricsDocument.Synced(listOf(
        LyricLine(10_000L, "la la", words = listOf(word(10_000L, 500L), word(10_600L, 900L)), endMs = 11_000L))), 0))
@Test fun lineEndIsUsedWithoutWords() =
    assertEquals(11_000L, vocalEndMs(LyricsDocument.Synced(listOf(LyricLine(10_000L, "la", endMs = 11_000L))), 0))
@Test fun aLineWithoutAnEndIsEstimated() =
    assertEquals(56_000L, vocalEndMs(LyricsDocument.Synced(listOf(LyricLine(50_000L, "la"))), 0))
@Test fun backingVocalsThatEndLaterCount() =
    assertEquals(13_000L, vocalEndMs(LyricsDocument.Synced(listOf(LyricLine(10_000L, "la", endMs = 11_000L,
        background = LyricLine(10_500L, "oh", endMs = 13_000L)))), 0))
@Test fun trailingBlankLinesAreIgnored() =
    assertEquals(11_000L, vocalEndMs(LyricsDocument.Synced(listOf(
        LyricLine(10_000L, "la", endMs = 11_000L), LyricLine(12_000L, "  "))), 0))
@Test fun theLyricsOffsetShiftsTheEndLikeTheLyricsScreen() {
    val doc = LyricsDocument.Synced(listOf(LyricLine(10_000L, "la", endMs = 11_000L)))
    assertEquals(10_500L, vocalEndMs(doc, 500))   // audio time = lyric time - offset (see lyricSeekPositionMs)
    assertEquals(11_500L, vocalEndMs(doc, -500))
}
@Test fun documentsWithoutTimingHaveNoEnd() {
    assertNull(vocalEndMs(LyricsDocument.Plain(listOf("la")), 0))
    assertNull(vocalEndMs(LyricsDocument.Instrumental, 0))
    assertNull(vocalEndMs(LyricsDocument.Unavailable, 0))
    assertNull(vocalEndMs(LyricsDocument.Synced(emptyList()), 0))
}
```

- [ ] **Step 2: Run them to see them fail.** Run: `./gradlew :composeApp:testDebugUnitTest --tests "senada.lyrics.VocalEndTest"`. Expected: compile FAIL, `vocalEndMs` unresolved.

- [ ] **Step 3: Implement `vocalEndMs` in `VocalEnd.kt`.** Take the last line whose `text` is not blank. The end is the largest of `words.lastOrNull()?.endMs`, `endMs`, and the background's end (its last word or `endMs`). Fall back to `startMs + LINE_ONLY_VOCAL_ESTIMATE_MS` when all are null. Subtract `offsetMs`.

- [ ] **Step 4: Run them to see them pass.** Same command. Expected: PASS.

- [ ] **Step 5: Commit.** `feat: read when the vocals end from synced lyrics`

---

### Task 2: Choosing the cut point

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/playback/OutroTrim.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/playback/OutroTrimTest.kt`

**Interfaces:**
- Produces: `internal const val MIN_TRIMMED_OUTRO_MS = 20_000L`, `internal const val OUTRO_TRIM_PAD_MS = 1_500L`, `internal const val MAX_AUDIO_LENGTH_MISMATCH_MS = 3_000L`, and `internal fun outroCutAtMs(vocalEndMs: Long, catalogDurationMs: Long?, audioDurationMs: Long): Long?`. It returns `vocalEndMs + OUTRO_TRIM_PAD_MS`, or null.

- [ ] **Step 1: Write the failing tests**:

```kotlin
@Test fun aLongOutroIsCutShortlyAfterTheLastVocal() = assertEquals(31_500L, outroCutAtMs(30_000L, 60_000L, 60_000L))
@Test fun exactlyTwentySecondsStillCounts() = assertEquals(41_500L, outroCutAtMs(40_000L, 60_000L, 60_000L))
@Test fun aShortOutroIsKept() = assertNull(outroCutAtMs(40_001L, 60_000L, 60_000L))
@Test fun audioWithinThreeSecondsOfTheCatalogIsTrusted() = assertEquals(31_500L, outroCutAtMs(30_000L, 57_000L, 60_000L))
@Test fun anotherVersionOfTheAudioIsNotTrusted() {
    assertNull(outroCutAtMs(30_000L, 56_999L, 60_000L))
    assertNull(outroCutAtMs(30_000L, 63_001L, 60_000L))
}
@Test fun anUnknownCatalogLengthIsNotTrusted() {
    assertNull(outroCutAtMs(30_000L, null, 60_000L))
    assertNull(outroCutAtMs(30_000L, 0L, 60_000L))
}
```

- [ ] **Step 2: Run them to see them fail.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.playback.OutroTrimTest"`. Expected: compile FAIL.

- [ ] **Step 3: Implement `outroCutAtMs`** with the three constants. Use `abs(audioDurationMs - catalogDurationMs) <= MAX_AUDIO_LENGTH_MISMATCH_MS` and `audioDurationMs - vocalEndMs >= MIN_TRIMMED_OUTRO_MS`.

- [ ] **Step 4: Run them to see them pass.** Expected: PASS.

- [ ] **Step 5: Commit.** `feat: pick the outro cut point with length guards`

---

### Task 3: The "Potong outro panjang" setting

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/AppearanceStore.kt` (`Appearance`, `load`, `save`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/Theme.kt` (beside `setSkipUnavailable`, line ~79)
- Test: `composeApp/src/commonTest/kotlin/senada/app/AppearanceTest.kt`

**Interfaces:**
- Produces: `Appearance.trimLongOutros: Boolean = false`, JSON key `"trimLongOutros"`, and `AppearancePreferences.setTrimLongOutros(enabled: Boolean)`.

- [ ] **Step 1: Write the failing tests** in `AppearanceTest`, following its existing store round-trip tests:
  - `trimLongOutrosRoundTrips`: save `Appearance(trimLongOutros = true)` and load it back. Expect `true`.
  - `trimLongOutrosIsOffForOlderSettings`: load a version-3 JSON without the key. Expect `false`.

- [ ] **Step 2: Run them to see them fail.** `--tests "senada.app.AppearanceTest"`. Expected: compile FAIL.

- [ ] **Step 3: Add the field.** Read it with `value.optionalBoolean("trimLongOutros", default = false)` in the version-3 branch, and `put("trimLongOutros", settings.trimLongOutros)` in `save`. Add the setter to `Theme.kt`: `fun setTrimLongOutros(enabled: Boolean) = update { it.copy(trimLongOutros = enabled) }`.

- [ ] **Step 4: Run them to see them pass.** Expected: PASS.

- [ ] **Step 5: Commit.** `feat: add the trim long outros setting`

---

### Task 4: The per-song "keep the outro" mark

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/playback/OutroKeep.kt`
- Create: `composeApp/src/androidMain/kotlin/senada/playback/OutroKeepStore.android.kt`
- Create: `composeApp/src/iosMain/kotlin/senada/playback/OutroKeepStore.ios.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/playback/OutroKeepTest.kt`

**Interfaces:**
- Produces:
  - `internal class OutroKeepStore(read: () -> String?, write: (String) -> Unit)` with `fun loadAll(): Set<String>` and `fun saveAll(trackIds: Set<String>)`. The JSON is `{"version":1,"tracks":[...]}`.
  - `internal class OutroKeepController(store: OutroKeepStore)` with `val state: StateFlow<Set<String>>`, `suspend fun restore()`, `fun isKept(trackId: String?): Boolean`, and `fun setKept(trackId: String, kept: Boolean)`.
  - `internal expect fun outroKeepStore(context: PlatformContext): OutroKeepStore`.
- Copy the pattern from `LyricsSourceStore` / `LyricsSourceController` in `lyrics/LyricsSourceChoice.kt`, including edits made before `restore()` winning over the stored value. Android uses SharedPreferences `"outro_keep"`, key `"tracks"`. iOS uses NSUserDefaults key `"senada.outroKeep"`. Mirror `LyricsSourceStore.android.kt` / `.ios.kt`.

- [ ] **Step 1: Write the failing tests**:
  - `keptTracksRoundTrip`: save `setOf("a","b")`, then `loadAll() == setOf("a","b")`.
  - `unreadableOrOtherVersionLoadsNothing`: read `"{"`, and separately read `{"version":2,"tracks":["a"]}`. Both give `emptySet()`.
  - `emptyTrackIdsAreDropped`: save `setOf("", "a")` and load it back. Expect `setOf("a")`.
  - `anEditBeforeRestoreWinsOverTheStoredValue`: the store holds `"a"`. Call `setKept("a", false)` and `setKept("b", true)` before `restore()`. After `restore()`, expect `state.value == setOf("b")` and the store to hold `setOf("b")`.

- [ ] **Step 2: Run them to see them fail.** `--tests "senada.playback.OutroKeepTest"`. Expected: compile FAIL.

- [ ] **Step 3: Implement the store, the controller and both `actual`s.**

- [ ] **Step 4: Run them to see them pass.** Expected: PASS.

- [ ] **Step 5: Commit.** `feat: remember songs whose outro is kept whole`

---

### Task 5: Scheduling the trim in PlaybackController

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/playback/PlaybackController.kt` (constructor ~59–72, `PlaybackState` ~25–39, `prefetchNext` ~408, `scheduleCrossfade` ~504–531, `crossfadeInto` ~533–555, `CrossfadeKey` ~581, every place that sets `noticeText = null`)
- Modify: `composeApp/src/commonMain/composeResources/values/strings.xml`, `values-id/strings.xml`
- Test: `composeApp/src/commonTest/kotlin/senada/playback/CrossfadeTest.kt`

**Interfaces:**
- Consumes: `outroCutAtMs` (Task 2).
- Produces:
  - New constructor parameters, placed right after `crossfadeMs`. Both default to "off": `trimOutros: suspend (Track) -> Boolean = { false }` and `vocalEndFor: suspend (Track) -> Long? = { null }`.
  - `PlaybackState.trimmedOutroTrack: Track? = null`. It is set together with `noticeText` when a trim happens, and cleared everywhere `noticeText` is cleared.
  - `fun dismissNotice()`, which clears `noticeText` and `trimmedOutroTrack` and then publishes.
  - String `player_outro_trimmed`: EN `Trimmed the outro of “%1$s”.`, ID `Outro “%1$s” dipotong.`

**Behavior:**
- Fetching:
  - Keep `vocalEnds: MutableMap<Long, Deferred<Long?>>` keyed by queue entry id.
  - Start a fetch in `prefetchNext` for the next entry, and in `sync` for the current entry when it has none yet. Do this only when `crossfadeMs() > 0 && trimOutros(track)`.
  - Treat an exception as null, but rethrow `CancellationException`.
  - When a fetch completes, run `scheduleCrossfade(player.state)` again.
  - Drop entries that are no longer the current or next one.
  - Run the fetch independently of `selectionFor` and `Prefetch` (its own `scope.async`).
- Scheduling:
  - `CrossfadeKey` gains `vocalEndMs: Long?`, the completed value or null.
  - Compute `cutAt = vocalEnd?.let { outroCutAtMs(it, track.durationMs, key.durationMs) }`. Use it only when `cutAt < key.durationMs - fadeMs` and `output.positionMs < cutAt` at the time the schedule is made. Otherwise use the existing end-based point.
  - The wait loop measures to the chosen target, with the same speed handling as today.
  - At `cutAt`, call `trimOutros(track)` again. If it is now false, keep waiting for the normal point.
- Handing over: `crossfadeInto(currentId, fadeMs, trimmed: Track?)`. Only after `player.crossfadeTo` succeeds, set `noticeText = UiText.Resource(Res.string.player_outro_trimmed, trimmed.title)` and `trimmedOutroTrack = trimmed`. Clear them first, as today. Every early `return` leaves no notice.

- [ ] **Step 1: Write the failing tests.** Add a helper and tracks with a catalog duration:

```kotlin
private val timedFirst = first.copy(durationMs = 60_000L)
private fun TestScope.trimming(
    vocalEnd: suspend () -> Long? = { 30_000L }, trim: () -> Boolean = { true }, fadeMs: Long = 6_000L,
) = PlaybackController(output, backgroundScope, crossfadeMs = { fadeMs },
    trimOutros = { trim() }, vocalEndFor = { vocalEnd() }) { entry ->
    SampleAudioSelection(entry.track.title, SampleAudioSource.Local, "file:///${entry.id}.m4a", entry.id)
}
```

Tests. `playTwo` is generalized to accept the tracks, and each test plays `timedFirst, second` with `output.durationMs = 60_000L`:
  - `aLongOutroFadesShortlyAfterTheLastVocal`: `listen(31_000)`, so `crossfades` is empty. Then `listen(500)`, so there is one crossfade of `6_000L`. Also `state.value.trimmedOutroTrack == timedFirst` and `noticeText != null`.
  - `aShortOutroKeepsTheNormalFade`: `vocalEnd = { 45_000L }`. No crossfade at `listen(53_000)`. One crossfade after `listen(1_000)`. `trimmedOutroTrack == null`.
  - `aDifferentAudioVersionKeepsTheNormalFade`: `output.durationMs = 70_000L`, catalog 60 000. No crossfade before `70_000 - 6_000`.
  - `theSwitchOffNeverFetchesLyrics`: `trim = { false }`, and `vocalEnd` counts its calls. Expect 0 calls and a normal fade.
  - `lyricsThatArriveAfterTheCutPointKeepTheNormalFade`: `vocalEnd` waits on a `CompletableDeferred` that completes after `listen(35_000)`. No crossfade until `54_000`.
  - `lyricsThatArriveBeforeTheCutPointStillTrim`: complete it at `listen(20_000)`. Crossfade at `31_500`.
  - `markingTheSongWhileItPlaysKeepsItsOutro`: `trim` reads a `var keep`. Set `keep = true` at `listen(25_000)`. No crossfade at `31_500`, and a normal fade at `54_000`.
  - `seekingPastTheCutPointKeepsTheOutro`: `seekTo(40_000)` at `listen(10_000)`. No crossfade until `54_000`.
  - `aFailedLyricsFetchKeepsTheNormalFade`: `vocalEnd = { throw IllegalStateException() }`. Normal fade, with no notice.
  - `repeatOneNeverTrimsOrNotifies`: `setRepeatMode(RepeatMode.One)`. After `listen(32_000)` there is no crossfade and `trimmedOutroTrack == null`.
  - `doubleSpeedReachesTheCutPointSooner`: speed `2f`. The crossfade comes after 15 750 ms of clock time, while the position advances 2× in `listen`. Mirror how the existing speed tests drive `output`.
  - `dismissNoticeClearsTheTrimNotice`: after a trim, `dismissNotice()` sets `trimmedOutroTrack` and `noticeText` to null.

- [ ] **Step 2: Run them to see them fail.** `--tests "senada.playback.CrossfadeTest"`. Expected: compile FAIL on the new parameters. Once they compile, the new tests fail.

- [ ] **Step 3: Implement the behavior above.** If `PlaybackController.kt` grows past ~800 lines, move the per-entry vocal-end cache into `OutroTrim.kt` as `internal class VocalEndCache(scope: CoroutineScope, fetch: suspend (Track) -> Long?)`, with `fun request(entryId: Long, track: Track, onReady: () -> Unit)`, `fun valueFor(entryId: Long): Long?`, and `fun retain(entryIds: Set<Long>)`.

- [ ] **Step 4: Run all playback tests.** `--tests "senada.playback.*"`. Expected: PASS, including the existing `CrossfadeTest` and `SkipUnavailableTest`.

- [ ] **Step 5: Commit.** `feat: start the crossfade after the last vocal on long outros`

---

### Task 6: Fetching lyrics for the player

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/lyrics/LyricsFetch.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/lyrics/LyricsPanel.kt` (move `fetchLyrics`, ~140–152)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/PlaybackSetup.kt` (`createPlayback`)
- Test: `composeApp/src/commonTest/kotlin/senada/lyrics/LyricsFetchTest.kt`

**Interfaces:**
- Consumes: `vocalEndMs` (Task 1), `OutroKeepStore`/`outroKeepStore` (Task 4), `Appearance.trimLongOutros` (Task 3), the controller parameters (Task 5).
- Produces: `internal suspend fun fetchTrackLyrics(track: Track, fetch: suspend (Track, String?) -> LyricsDocument, offlineLyrics: (suspend (Track) -> LyricsDocument?)?, sourceId: String?): LyricsDocument`. It has the same rules as the current `fetchLyrics`: offline wins for the automatic choice, and a pinned source is fetched online with offline as the fallback. It takes the network fetch as a lambda so it can be tested without `LyricsRepository`. The panel passes `repository::get`.

- [ ] **Step 1: Write the failing tests** in `LyricsFetchTest`:
  - `automaticChoicePrefersTheDownload`: offline returns doc A. Expect A, with the network not called.
  - `automaticChoiceFallsBackToTheNetwork`: offline returns null. Expect the network doc, called with `sourceId = null`.
  - `aPinnedSourceIsFetchedOnline`: expect the network to be called with the pin.
  - `aPinnedSourceFallsBackToTheDownloadOnError`: the network throws `LyricsException`, and offline returns A. Expect A.
  - `aPinnedSourceErrorWithoutDownloadIsRethrown`: expect `assertFailsWith<LyricsException>`.

- [ ] **Step 2: Run them to see them fail.** `--tests "senada.lyrics.LyricsFetchTest"`. Expected: compile FAIL.

- [ ] **Step 3: Move `fetchLyrics` to `fetchTrackLyrics`** and point the panel at it. Then wire `createPlayback`:
  - Create `outroKeepStore(context)`, `lyricsOffsetStore(context)`, and `lyricsSourceStore(context)` once.
  - `trimOutros = { track -> withContext(Dispatchers.Default) { store.load().trimLongOutros && track.id !in keepStore.loadAll() } }`
  - `vocalEndFor = { track -> withContext(Dispatchers.Default) { vocalEndMs(fetchTrackLyrics(track, SenadaSources.lyrics::get, offline::lyrics, sourceStore.loadAll()[track.id]), offsetStore.loadAll()[track.id] ?: 0) } }`

  Errors go up to the controller, which turns them into null (Task 5).

- [ ] **Step 4: Run the lyrics tests and build.** `./gradlew :composeApp:testDebugUnitTest --tests "senada.lyrics.*" :composeApp:assembleDebug`. Expected: PASS and BUILD SUCCESSFUL. Also check that the iOS sources compile: `./gradlew :composeApp:compileKotlinIosSimulatorArm64`, if that target is configured locally. Otherwise leave it to CI.

- [ ] **Step 5: Commit.** `feat: fetch lyrics in the background for the outro trim`

---

### Task 7: Switch, notice button and menu item

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/AutoplaySettings.kt` (`CrossfadeSection`, ~83)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt` (beside `lyricsSources`, ~215–216 and ~829–830)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/nowplaying/NowPlayingScreen.kt` (notice ~540, `PlayerTrackMenu` ~561)
- Modify: `values/strings.xml`, `values-id/strings.xml`

**Interfaces:**
- Consumes: `setTrimLongOutros` (Task 3), `OutroKeepController` (Task 4), `PlaybackState.trimmedOutroTrack` and `dismissNotice()` (Task 5).
- Strings:

| key | EN | ID |
|---|---|---|
| `crossfade_trim_outros_label` | Trim long outros | Potong outro panjang |
| `crossfade_trim_outros_desc` | Start the crossfade right after the last sung line when the outro runs 20 seconds or more. Uses synced lyrics. | Mulai crossfade tepat setelah baris terakhir dinyanyikan bila outro 20 detik atau lebih. Memakai lirik tersinkron. |
| `action_keep_outro` | Keep it whole | Biarkan utuh |
| `player_keep_outro` | Play full outro | Putar outro utuh |

- [ ] **Step 1: Add the switch.** In `CrossfadeSection`, below the slider, add `SettingsSwitchRow(label, desc, checked = settings?.trimLongOutros ?: false, enabled = settings != null && seconds > 0, onChange = preferences::setTrimLongOutros)`.

- [ ] **Step 2: Wire the controller.** In `AppShell`, add `val outroKeep = remember(platformContext) { OutroKeepController(outroKeepStore(platformContext)) }` and `LaunchedEffect(outroKeep) { outroKeep.restore() }`. Pass it to the Now Playing screen the same way as `lyricsSources`.

- [ ] **Step 3: Add the notice button.** In the `noticeText` branch, when `state.trimmedOutroTrack != null`, put a `TextButton(action_keep_outro)` beside the text, in the same style as the Retry button (`minTouchTarget`, `PlayerWhite`, `playerSp(14, scale)`). The button calls `outroKeep.setKept(trimmed.id, true)` and then `playback.dismissNotice()`.

- [ ] **Step 4: Add the menu item.** When `appearance.settings?.trimLongOutros == true` and `track != null`, add an `OverflowActionItem` to `playbackItems`. Its label is `player_keep_outro` with an on/off state (`state_on`/`state_off`, as in `player_shuffle_label`). It toggles `outroKeep.setKept(track.id, !outroKeep.isKept(track.id))`.

- [ ] **Step 5: Verify.** Run `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`. Expected: every test passes and BUILD SUCCESSFUL. Then check on the Android emulator, only if the user asks (see the memory note on the emulator):
  - the switch is grey while crossfade is 0;
  - a song with a long outro shows the notice and the button;
  - pressing the button makes the menu show the mark as on.

- [ ] **Step 6: Commit.** `feat: trim long outros switch, keep-whole button and menu toggle`

---

## Done when

- Every task is committed on `feat/lyric-aware-crossfade`, and `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug` is green.
- A PR is opened against `main`. It is not merged until the user says "merge" (rebase merge).
- The spec's manual device checks are added to the next device round, not run on their own.
