# Sync Imported Playlists From Their Source Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An imported playlist remembers its source link and the songs seen there, so pasting the same link again (or "Sinkronkan dari sumber") adds only the new songs, as in Senada Desktop v1.2.10.

**Architecture:** The `playlist` table gains a `source` link, and a new `playlist_source_uri` table remembers every source song uri that made it into the playlist. `PlaylistImporter.import(link)` looks for a playlist with the same source; if one exists it matches only the unseen songs and appends them in one transaction, otherwise it imports as today and stores the source. The source and uris travel in backups under desktop's keys (`source`, `sourceUris`) so backups stay interchangeable.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.9.3, SQLDelight, kotlin.test.

**Spec:** Senada Desktop `docs/superpowers/specs/2026-12-13-playlist-reimport-design.md` (repo Zeeynrs/Senada), adapted by the Behaviour section below. The user chose "exactly like desktop" on 2026-12-15.

## Behaviour

- Pasting a link whose source matches an imported playlist updates that playlist, then offers to open it. No second playlist.
- New songs go to the bottom, in source order. Existing songs, their order and the playlist name do not change.
- A song the user removed in Senada does not come back. A song removed at the source stays in Senada.
- Message: "5 lagu baru ditambahkan ke “Nama”" or "Tidak ada lagu baru untuk “Nama”".
- If the source was only partly read, the result says some new songs may not have been read yet.
- If the source fails to load or has no songs, the playlist does not change.
- Works for YouTube Music, Spotify, Apple Music and Deezer playlists and albums. Song lists pasted as text have no source.
- "Sinkronkan dari sumber" in the playlist menus (library row sheet and the playlist page ⋯) updates that exact playlist; it only shows for playlists that have a source.
- Several playlists from one source: pasting the link updates the newest. The menu updates the one it was opened on.
- Playlists imported before this change have no source: no menu item, and pasting their link imports a new playlist as today (no name matching; the user's call).
- Only new songs are searched on YouTube Music.
- No automatic or periodic checks. Nothing is ever removed because the source removed it.

## Global Constraints

- Branch `feat/playlist-sync-source` from `origin/main`. One PR.
- Source song uris use desktop's format: `spotify:track:<id>`, `apple:track:<id>`, `deezer:track:<id>`, and for YouTube Music the track id itself (`yt:track:<videoId>`).
- `source` holds a link string that `parsePlaylistLink` accepts; desktop backups may hold any form it accepts (URL or `spotify:playlist:<id>` URI).
- Database version goes from 7 to 8 with migration `7.sqm`; no existing data is changed by the migration.
- Every new user-facing string exists in `values/strings.xml` (English) and `values-id/strings.xml` (Indonesian), with the copy given in Task 5.
- No change to how a first import matches songs, its progress dialog, or its concurrency.
- Evidence screenshots: small JPEG/WebP (~540 px wide, ≤150 KB), never PNG.

## Review Focus

1. A source song the user removed from the playlist must stay out after a sync, even when it is a Spotify song whose Senada id differs from its source uri. (Task 3 test `removedSongStaysOutAfterSync`.)
2. A song that did not match on import is searched again on the next sync and added if it matches now; it is remembered only once it matched. (Task 3 test `unmatchedSongIsRetriedOnNextSync`.)
3. A song the user already added by hand that later appears at the source is not added a second time. (Task 3 test `songAlreadyInPlaylistIsNotDuplicated`.)
4. A failed or empty source read, a cancelled sync, or a playlist deleted mid-sync leaves the database exactly as it was and creates no playlist. (Task 3 tests `failedOrEmptySourceLeavesPlaylistUnchanged`, `cancelledSyncWritesNothing`, `playlistDeletedDuringSyncIsNotRecreated`.)
5. A desktop backup with `source` and `sourceUris` restores into a playlist that syncs on mobile without re-adding what desktop already saw. (Task 4 test `desktopSourceAndUrisRestoreAndMerge`.)

---

### Task 1: Source identity

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/library/PlaylistSource.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/library/PlaylistSourceTest.kt`

**Interfaces:**
- Produces:
  - `internal fun PlaylistLink.sourceLink(): String`: canonical link stored in `playlist.source`. `YouTubeMusic` → `https://music.youtube.com/playlist?list=<id>`; `YouTubeAlbum` → `https://music.youtube.com/browse/<browseId>`; `Spotify` → `https://open.spotify.com/playlist/<id>`; `SpotifyAlbum` → `https://open.spotify.com/album/<id>`; `AppleMusic` → `https://music.apple.com<path>`; `Deezer` → `https://www.deezer.com/playlist/<id>`; `DeezerAlbum` → `https://www.deezer.com/album/<id>`; `DeezerShort` → its `url` (callers resolve it first, Task 3).
  - `internal fun PlaylistLink.sourceKey(): String?`: identity for "same source". `yt:playlist:<id>`, `yt:album:<browseId>`, `spotify:playlist:<id>`, `spotify:album:<id>`, `apple:playlist:<id>` / `apple:album:<id>` (country and slug ignored), `deezer:playlist:<id>`, `deezer:album:<id>`; `null` for `DeezerShort`.
  - `internal fun sourceKeyOf(source: String): String?`: parses a stored source with `parsePlaylistLink` and returns its `sourceKey()`, `null` when blank or unparseable.
  - `internal fun ExternalTrack.sourceUri(link: PlaylistLink): String`: `spotify:track:<id>` for Spotify links, `apple:track:<id>` for Apple Music, `deezer:track:<id>` for Deezer.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun sourceLinkRoundTripsThroughTheParser() {
    val links = listOf(
        PlaylistLink.YouTubeMusic("PLabcdefghijklmnop"), PlaylistLink.YouTubeAlbum("MPREb_abc123"),
        PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"), PlaylistLink.SpotifyAlbum("4aawyAB9vmqN3uQ7FjRGTy"),
        PlaylistLink.AppleMusic("/us/album/x/1440857781", "1440857781", isAlbum = true),
        PlaylistLink.Deezer("908622995"), PlaylistLink.DeezerAlbum("302127"),
    )
    links.forEach { assertEquals(PlaylistLinkParseResult.Valid(it), parsePlaylistLink(it.sourceLink())) }
}
@Test fun appleAlbumFromTwoCountriesHasOneKey() {
    assertEquals(sourceKeyOf("https://music.apple.com/us/album/x/1440857781"), sourceKeyOf("https://music.apple.com/id/album/y/1440857781"))
}
@Test fun desktopSpotifyUriAndWebLinkShareAKey() {
    assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", sourceKeyOf("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
    assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", sourceKeyOf("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=x"))
}
@Test fun blankOrBadSourceHasNoKey() { assertNull(sourceKeyOf("")); assertNull(sourceKeyOf("not a link")) }
@Test fun sourceUrisUseDesktopFormat() {
    val t = ExternalTrack("123", "Evaluasi", listOf("Hindia"))
    assertEquals("spotify:track:123", t.sourceUri(PlaylistLink.Spotify("37i9dQZF1DXcBWIGoYBM5M")))
    assertEquals("apple:track:123", t.sourceUri(PlaylistLink.AppleMusic("/us/album/x/1", "1", true)))
    assertEquals("deezer:track:123", t.sourceUri(PlaylistLink.DeezerAlbum("302127")))
}
```

(Use ids the existing `PlaylistLinkTest` already accepts if any of these fail validation for a reason unrelated to this task.)

- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.library.PlaylistSourceTest"`: FAIL, unresolved references.
- [ ] **Step 3: Implement** the four functions above in `PlaylistSource.kt`. `sourceUri` on a YouTube link is not called (YouTube tracks already carry `yt:track:` ids); make it `error(...)` there.
- [ ] **Step 4: Run** the same command: PASS.
- [ ] **Step 5: Commit** `feat: playlist source links and keys`

### Task 2: Storage

**Files:**
- Modify: `composeApp/src/commonMain/sqldelight/senada/db/Library.sq`
- Create: `composeApp/src/commonMain/sqldelight/senada/db/7.sqm`
- Modify: `composeApp/src/commonMain/kotlin/senada/library/LibraryRepository.kt`
- Modify: `composeApp/src/commonTest/kotlin/senada/library/LibraryPagingTest.kt`, `LibraryRepositoryTest.kt` (version 7 → 8 assertions)
- Test: `composeApp/src/commonTest/kotlin/senada/library/PlaylistSourceStoreTest.kt`

**Interfaces:**
- Produces:
  - Schema: `playlist.source TEXT NOT NULL DEFAULT ''`; `CREATE TABLE playlist_source_uri (playlist_id TEXT NOT NULL, uri TEXT NOT NULL, PRIMARY KEY (playlist_id, uri))`. `7.sqm` does `ALTER TABLE playlist ADD COLUMN source ...` and `CREATE TABLE IF NOT EXISTS playlist_source_uri ...`.
  - `PlaylistSummary.source: String = ""` and `Playlist.source: String = ""` (filled from the column).
  - `data class ImportedPlaylistRef(val id: String, val name: String, val source: String)`
  - `suspend fun LibraryRepository.importedPlaylists(): List<ImportedPlaylistRef>`: playlists with a non-blank source, newest first (`created_at DESC, rowid DESC`).
  - `suspend fun LibraryRepository.createImportedPlaylist(name: String, tracks: List<Track>, source: String, sourceUris: Collection<String>): String`
  - `data class SourceMemory(val playlistName: String, val trackIds: Set<String>, val seenUris: Set<String>)`: `seenUris` empty means "not remembered yet" (desktop backups without `sourceUris`).
  - `suspend fun LibraryRepository.sourceMemory(playlistId: String): SourceMemory?`: `null` when the playlist does not exist.
  - `suspend fun LibraryRepository.addSourceTracks(playlistId: String, tracks: List<Track>, seenUris: Collection<String>): List<Track>?`: in one `write {}` transaction: `null` if the playlist is gone; else appends the tracks whose id is not already in the playlist (first occurrence only, given order), inserts `seenUris` with `INSERT OR IGNORE`, returns the appended tracks.
  - `deletePlaylist` also deletes the playlist's `playlist_source_uri` rows.

- [ ] **Step 1: Write the failing tests** in `PlaylistSourceStoreTest` (same setup style as `PlaylistImportTest`: `SenadaDatabase(testLibraryDriver())`, fixed `now`, fixed ids):
  - `importedPlaylistRemembersSourceAndUris`: `createImportedPlaylist("Mix", [a, b], "https://open.spotify.com/playlist/X", ["spotify:track:1", "spotify:track:2"])` → `sourceMemory(id)` equals `SourceMemory("Mix", setOf(a.id, b.id), setOf("spotify:track:1", "spotify:track:2"))`, and `playlists.first().single().source == "https://open.spotify.com/playlist/X"`.
  - `addSourceTracksAppendsOnlyNewIdsAndGrowsMemory`: playlist [a] with uris {u1}; `addSourceTracks(id, [a, c, c], ["u1", "u3"])` returns `[c]`; `playlistTracks(id) == [a, c]`; `sourceMemory(id)!!.seenUris == setOf("u1", "u3")`.
  - `addSourceTracksOnMissingPlaylistReturnsNullAndWritesNothing`: returns `null`; `playlist_source_uri` stays empty (query count 0).
  - `deletingPlaylistForgetsItsSourceUris`.
  - `importedPlaylistsListsOnlySourcedNewestFirst`: a plain `createPlaylist` is absent; two sourced playlists come newest first.
  - `migrationFrom7AddsEmptySource`: create schema at 7 is not available directly, so follow the existing pattern in `LibraryRepositoryTest` (`Schema.migrate(driver, 6, 7)` style): insert a playlist row before `migrate(driver, 7, 8)`, then assert its `source == ""` and `SenadaDatabase.Schema.version == 8L`.
- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.library.*"`: the new tests FAIL; the two existing version assertions still say 7.
- [ ] **Step 3: Implement** the schema, `7.sqm`, queries and repository functions above; update the `playlists` and `playlistById` queries to select `source`; change the two `assertEquals(7L, …)` to `8L`.
- [ ] **Step 4: Run** the same command: PASS.
- [ ] **Step 5: Commit** `feat: playlists remember their import source`

### Task 3: Importer updates or creates

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/library/PlaylistImport.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/catalog/external/DeezerPlaylistReader.kt` (expose short-link resolution)
- Test: `composeApp/src/commonTest/kotlin/senada/library/PlaylistSyncTest.kt`

**Interfaces:**
- Consumes: Task 1 functions; Task 2 repository functions.
- Produces:
  - `PlaylistImportSummary.updated: Boolean = false`: true when an existing playlist was updated (then `addedCount` is the number of new songs).
  - `suspend fun PlaylistImporter.import(link: PlaylistLink, onProgress: (PlaylistImportProgress) -> Unit = {}): PlaylistImportSummary`: same signature; now updates the newest playlist whose `sourceKeyOf(source)` equals the link's key, else imports and stores `link.sourceLink()` plus the uris of the songs that were saved.
  - `suspend fun PlaylistImporter.sync(playlistId: String, onProgress: (PlaylistImportProgress) -> Unit = {}): PlaylistImportSummary`: reads that playlist's stored source and updates that playlist. Throws `PlaylistImportException(UiText.Resource(Res.string.playlist_sync_missing))` if the playlist or its source is gone or unparseable.
  - `suspend fun DeezerPlaylistReader.resolve(link: PlaylistLink.DeezerLink): PlaylistLink.DeezerLink`: returns `Deezer`/`DeezerAlbum` for a short link (same resolution `fetchPlaylist` uses now; throws the same `shortLinkUnavailable()`), the link itself otherwise. `import` resolves `DeezerShort` before looking up or storing the source.

Update algorithm (both entry points), decided here because the tests alone leave it open:

```
memory = library.sourceMemory(id) ?: throw missing
read source (same readers and Reading progress as import); empty track list → throw PlaylistImportException(playlist_sync_empty), nothing written
uriOf(song)   = YouTube: track.id; others: ExternalTrack.sourceUri(link)
unseen        = source songs (in source order, first occurrence per uri) whose uri ∉ memory.seenUris and ∉ memory.trackIds
alreadySeen   = source uris ∈ memory.seenUris
match unseen only (YouTube: no matching; others: existing matchOne/retryMisses with Matching progress, so cancellation behaves as today)
matched       = Matched results; unmatched/failed go to skippedTracks and are NOT remembered
added         = library.addSourceTracks(id, matched tracks, alreadySeen + uris of matched songs) ?: throw missing
summary       = PlaylistImportSummary(id, memory.playlistName, added.size, skipped, partialNoteText = if source incomplete/truncated UiText.Resource(playlist_sync_partial) else null, updated = true)
```

A first import stores as `sourceUris` the uris of the songs that matched (YouTube: the saved track ids), never the unmatched ones, so they are retried on the next sync.

- [ ] **Step 1: Write the failing tests** in `PlaylistSyncTest` with fake sources like `PlaylistImportTest` (a `spSource` whose returned playlist the test changes between calls, and a `CandidateSearcher` fake mapping titles to `ytTrack`s):
  - `pastingSameLinkAddsOnlyNewSongsAtTheBottom`: import Spotify X [s1, s2]; source becomes [s1, s3, s2]; `import(Spotify X)` → `summary.updated`, `addedCount == 1`, one playlist total, tracks `[t1, t2, t3]`, name unchanged.
  - `removedSongStaysOutAfterSync`: import [s1, s2]; `removeFromPlaylist` t2; `sync(id)` → `addedCount == 0`, tracks `[t1]`.
  - `unmatchedSongIsRetriedOnNextSync`: s2 unmatched on import; searcher now matches s2; `sync(id)` adds t2; a third `sync` adds nothing and searches nothing (count searcher calls).
  - `songAlreadyInPlaylistIsNotDuplicated`: import [s1]; `addToPlaylist(id, [t3])`; source becomes [s1, s3] → `addedCount == 0`, tracks `[t1, t3]`.
  - `failedOrEmptySourceLeavesPlaylistUnchanged`: fetch throws `CatalogException` → that error surfaces as today; fetch returns zero tracks → `PlaylistImportException` with `playlist_sync_empty`; both leave tracks and `sourceMemory` unchanged.
  - `partialReadSaysSomeSongsMayBeMissing`: `complete = false` → `partialNoteText == UiText.Resource(Res.string.playlist_sync_partial)`; memory keeps earlier uris not in this read.
  - `cancelledSyncWritesNothing`: cancel during matching (pattern of `cancellingMidImportStopsMatchingAndDoesNotSavePlaylist`) → tracks and memory unchanged.
  - `playlistDeletedDuringSyncIsNotRecreated`: delete the playlist inside the searcher fake → `PlaylistImportException` with `playlist_sync_missing`; `library.playlists.first()` is empty.
  - `newestOfTwoPlaylistsFromOneSourceIsUpdatedButSyncUpdatesTheGivenOne`: two imports of X (second one is the newest, gets the new song on `import`); `sync(firstId)` updates the first.
  - `youTubeSyncNeedsNoMatching`: YouTube X [v1, v2] → [v1, v2, v3]; searcher never called; adds `yt:track:v3`.
  - `textImportStoresNoSource`: `importSongs(...)` → `importedPlaylists()` is empty.
- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.library.PlaylistSyncTest"`: FAIL.
- [ ] **Step 3: Implement** as above. Keep `import` for an unknown source on the current path, plus `createImportedPlaylist` instead of `savePlaylistWithUniqueName`'s `createPlaylist` (keep the unique-name rule). The strings come from Task 5; add their keys now so this compiles.
- [ ] **Step 4: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.library.*"`: PASS, including the old `PlaylistImportTest`.
- [ ] **Step 5: Commit** `feat: re-import adds only new songs from the source`

### Task 4: Backup

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/backup/BackupCodec.kt`, `LibraryBackup.kt`
- Test: `composeApp/src/commonTest/kotlin/senada/backup/LibraryBackupTest.kt`

**Interfaces:**
- Produces: `BackupPlaylist.source: String = ""`, `BackupPlaylist.sourceUris: List<String>? = null` (`null` = key absent). Export writes `"source"` when non-blank and `"sourceUris"` when the playlist has remembered uris. Restore: a new playlist gets both; an existing playlist keeps its own source (takes the backup's only if its own is blank) and gets the union of uris (desktop `backup.py` merge rule).

- [ ] **Step 1: Write the failing tests:**
  - `sourceAndUrisRoundTrip`: export a playlist made with `createImportedPlaylist`, decode → same `source` and `sourceUris` set.
  - `desktopSourceAndUrisRestoreAndMerge`: decode a desktop JSON playlist with `"source": "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"` and `"sourceUris": ["spotify:track:1"]` → restored playlist appears in `importedPlaylists()` and `sourceMemory(id)!!.seenUris == setOf("spotify:track:1")`; restoring a second backup of the same id with `["spotify:track:2"]` gives `{1, 2}`.
  - `plainPlaylistsExportNoSourceKeys`: a `createPlaylist` playlist exports without `source`/`sourceUris` keys.
- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.backup.*"`: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the same command: PASS.
- [ ] **Step 5: Commit** `feat: backups keep playlist sources like desktop`

### Task 5: Menus, dialog and copy

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/PlaylistImportViews.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/PlaylistMenu.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/CollectionHeader.kt`, `LibraryViews.kt` (own playlist page ⋯ and row sheet)
- Modify: `composeApp/src/commonMain/composeResources/values/strings.xml`, `values-id/strings.xml`
- Test: `composeApp/src/commonTest/kotlin/senada/app/CollectionHeaderTest.kt`

**Interfaces:**
- Consumes: `PlaylistImporter.sync`, `PlaylistImportSummary.updated`, `PlaylistSummary.source`, `Playlist.source`.
- Produces:
  - `CollectionMenuAction.SyncFromSource`; `CollectionKind.LibraryPlaylist` becomes `data class LibraryPlaylist(val hasSource: Boolean = false)`; `collectionMenuItems` adds the sync item first for it when `hasSource`. Icon: the existing import icon (`SenadaIcons.Import`).
  - `PlaylistImportDialog(..., syncPlaylistId: String? = null)`: when set, it skips the input phase, starts `importer.sync(syncPlaylistId, onProgress)` at once, shows the same progress/cancel UI, and on error shows the message with a close button (no link field).
  - The completed dialog, when `summary.updated`: title `playlist_sync_done_title`; body `playlist_sync_added` (plural, count + name) when `addedCount > 0`, else `playlist_sync_none`; then the partial note and skipped list as today; "Buka playlist" stays.
  - `PlaylistMenu` shows `playlist_sync_action` above Rename when `playlist.source.isNotBlank()` and opens the dialog with `syncPlaylistId`.
  - The link field shows `playlist_import_update_hint` under the existing hint.

Copy (exact):

| key | values (en) | values-id |
|---|---|---|
| `playlist_sync_action` | Sync from source | Sinkronkan dari sumber |
| `playlist_sync_done_title` | Playlist updated | Playlist diperbarui |
| `playlist_sync_added` (plurals) | one: `%1$d new song added to “%2$s”`; other: `%1$d new songs added to “%2$s”` | other: `%1$d lagu baru ditambahkan ke “%2$s”` |
| `playlist_sync_none` | No new songs for “%1$s” | Tidak ada lagu baru untuk “%1$s” |
| `playlist_sync_partial` | Some new songs may not have been read yet. | Mungkin ada lagu baru yang belum terbaca. |
| `playlist_sync_empty` | No songs were read from the source. The playlist is unchanged. | Tidak ada lagu yang terbaca dari sumber. Playlist tidak berubah. |
| `playlist_sync_missing` | This playlist can no longer be synced. | Playlist ini tidak bisa disinkronkan lagi. |
| `playlist_import_update_hint` | Paste the link of a playlist you imported before to add only its new songs. | Tempel link playlist yang pernah diimpor untuk menambahkan lagu barunya saja. |

- [ ] **Step 1: Write the failing tests** in `CollectionHeaderTest`: `libraryPlaylistWithSourceOffersSyncFirst` (`collectionMenuItems(CollectionKind.LibraryPlaylist(hasSource = true), …).first().action == SyncFromSource`) and `libraryPlaylistWithoutSourceHasNoSync`.
- [ ] **Step 2: Run** `./gradlew :composeApp:testDebugUnitTest --tests "senada.app.CollectionHeaderTest"`: FAIL.
- [ ] **Step 3: Implement** the UI and strings; update every `CollectionKind.LibraryPlaylist` use.
- [ ] **Step 4: Run** `./gradlew :composeApp:testDebugUnitTest` (whole suite) and `./gradlew :composeApp:compileKotlinIosSimulatorArm64` if available on the host: PASS.
- [ ] **Step 5: Commit** `feat: sync from source in playlist menus`

### Task 6: Emulator check and PR

- [ ] **Step 1:** Install the debug APK on the emulator. Import a public YouTube Music playlist and a public Spotify playlist. Remove one song from each. Paste each link again: the dialog says "Playlist diperbarui" / "Tidak ada lagu baru untuk “…”", no second playlist appears, and the removed song is still gone. Open the playlist page ⋯ and the library row sheet: "Sinkronkan dari sumber" is there and runs. A playlist from a pasted song list has no such item.
- [ ] **Step 2:** Take screenshots of the sync result dialog and the ⋯ menu (JPEG/WebP, ≤150 KB), commit them under `docs/superpowers/plans/evidence/playlist-sync/`.
- [ ] **Step 3:** Push and open the PR "feat: sync imported playlists from their source" with a summary, the test list and the screenshots. Report CI status. Do not merge.
