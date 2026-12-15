package senada.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import senada.app.tabs.PlaylistSaveStatus
import senada.app.theme.senadaColorScheme
import senada.catalog.AlbumDetail
import senada.catalog.PlaylistDetail
import senada.library.SavedLocalPlaylist
import senada.model.Track
import senada.offline.CollectionDownloadQueueOutcome
import senada.offline.CollectionDownloadSummary
import senada.offline.OfflineDownloadGateway
import senada.offline.OfflineStatusSnapshot
import senada.offline.canDownloadOffline
import senada.offline.summarizeCollectionDownloads

class CollectionHeaderTest {
    private fun track(id: String, durationMs: Long?) = Track(
        id = id,
        title = "Lagu $id",
        artists = listOf("Senada"),
        durationMs = durationMs,
        source = "ytmusic",
    )

    @Test
    fun dailyMixCanBeSavedAsAPlaylistInBothLanguages() {
        fun saveAction(language: AppLanguage) = collectionMenuItems(
            CollectionKind.DailyMix(),
            hasTracks = true,
            language = language,
        ).single { it.action == CollectionMenuAction.SaveToLibrary }

        assertEquals("Save as playlist", saveAction(AppLanguage.English).label)
        assertEquals("Simpan sebagai playlist", saveAction(AppLanguage.Indonesian).label)
        assertTrue(saveAction(AppLanguage.English).enabled)

        val saving = collectionMenuItems(CollectionKind.DailyMix(PlaylistSaveStatus.Saving), hasTracks = true)
        assertFalse(saving.single { it.action == CollectionMenuAction.SaveToLibrary }.enabled)
    }

    @Test
    fun formatsDurationsForHoursMinutesAndShortCollections() {
        val sevenHoursFiftyMinutes = (7 * 60L + 50L) * 60_000L
        assertEquals("7 h 50 m", formatCollectionDuration(sevenHoursFiftyMinutes))
        assertEquals("7 hours 50 minutes", spokenCollectionDuration(sevenHoursFiftyMinutes))
        assertEquals("7 j 50 mnt", formatCollectionDuration(sevenHoursFiftyMinutes, AppLanguage.Indonesian))
        assertEquals("7 jam 50 menit", spokenCollectionDuration(sevenHoursFiftyMinutes, AppLanguage.Indonesian))

        val fortyFiveMinutes = 45L * 60_000L
        assertEquals("45 m", formatCollectionDuration(fortyFiveMinutes))
        assertEquals("45 minutes", spokenCollectionDuration(fortyFiveMinutes))

        assertEquals("2 h", formatCollectionDuration(120L * 60_000L))
        assertEquals("2 hours", spokenCollectionDuration(120L * 60_000L))

        assertEquals("1 h 1 m", formatCollectionDuration(61L * 60_000L))
        assertEquals("< 1 m", formatCollectionDuration(24_000L))
        assertEquals("less than 1 minute", spokenCollectionDuration(24_000L))
        assertEquals("kurang dari 1 menit", spokenCollectionDuration(24_000L, AppLanguage.Indonesian))

        assertNull(formatCollectionDuration(0L))
        assertNull(formatCollectionDuration(-1_000L))
    }

    @Test
    fun sumsKnownDurationsAndSkipsUnknownOrNonPositiveValues() {
        val tracks = listOf(
            track("1", 20L * 60_000L),
            track("2", null),
            track("3", 0L),
            track("4", -5_000L),
            track("5", 25L * 60_000L),
        )
        assertEquals(45L * 60_000L, sumKnownDurationMs(tracks))
        assertNull(sumKnownDurationMs(listOf(track("a", null), track("b", 0L))))
        assertNull(sumKnownDurationMs(emptyList()))
    }

    @Test
    fun formatsPlaylistAndFavoritesMetaLineWithCountDurationSingularPluralAndUnknowns() {
        val longMeta = playlistCollectionMeta(
            trackCount = 131,
            totalDurationMs = (7 * 60L + 50L) * 60_000L,
        )
        assertEquals("131 songs · 7 h 50 m", longMeta.display)
        assertEquals("131 songs, 7 hours 50 minutes", longMeta.spoken)

        val singleMeta = favoritesCollectionMeta(trackCount = 1, totalDurationMs = 45L * 60_000L)
        assertEquals("1 song · 45 m", singleMeta.display)
        assertEquals("1 song, 45 minutes", singleMeta.spoken)

        val unknownMeta = favoritesCollectionMeta(trackCount = 5, totalDurationMs = null)
        assertEquals("5 songs", unknownMeta.display)
        assertEquals("5 songs", unknownMeta.spoken)

        val emptyMeta = playlistCollectionMeta(trackCount = 0, totalDurationMs = null)
        assertEquals("0 songs", emptyMeta.display)
    }

    @Test
    fun formatsAlbumAndYouTubePlaylistMetaLines() {
        val album = AlbumDetail(
            id = "MPREb_manusia",
            title = "Manusia",
            artists = listOf("Tulus"),
            artistId = "UC_tulus",
            year = "2022",
            typeLabel = "Album",
            tracks = listOf(
                track("1", 20L * 60_000L),
                track("2", null),
                track("3", 25L * 60_000L),
            ),
        )
        val albumMeta = albumCollectionMeta(album, fallbackSubtitle = null)
        assertEquals("Album · Tulus · 2022 · 3 songs · 45 m", albumMeta?.display)
        assertEquals("Album, Tulus, 2022, 3 songs, 45 minutes", albumMeta?.spoken)

        val albumNoDuration = album.copy(tracks = listOf(track("1", null)))
        assertEquals(
            "Album · Tulus · 2022 · 1 song",
            albumCollectionMeta(albumNoDuration, fallbackSubtitle = null)?.display,
        )

        val ytPlaylist = PlaylistDetail(
            id = "PL_senja",
            title = "Senja",
            owner = "YouTube Music",
            songCountText = "2 lagu",
            tracks = listOf(track("1", 30L * 60_000L), track("2", 15L * 60_000L)),
            truncated = false,
        )
        assertEquals(
            "YouTube Music · 2 songs · 45 m",
            youTubePlaylistCollectionMeta(ytPlaylist, isMix = false, fallbackSubtitle = null)?.display,
        )

        val truncatedPlaylist = ytPlaylist.copy(songCountText = "800 lagu", truncated = true)
        assertEquals(
            "YouTube Music · 800 lagu",
            youTubePlaylistCollectionMeta(truncatedPlaylist, isMix = false, fallbackSubtitle = null)?.display,
        )

        val mixPlaylist = PlaylistDetail(
            id = "RDAMVM1",
            title = "Mix Saya",
            owner = null,
            songCountText = "2 lagu",
            tracks = listOf(track("1", 45L * 60_000L)),
        )
        assertEquals(
            "Mix / Radio · 1 song · 45 m",
            youTubePlaylistCollectionMeta(mixPlaylist, isMix = true, fallbackSubtitle = null)?.display,
        )
    }

    @Test
    fun buildsHeaderMenuItemsPerPageType() {
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.RenamePlaylist, "Rename", enabled = true),
                CollectionMenuItem(CollectionMenuAction.DeletePlaylist, "Delete playlist", enabled = true),
            ),
            collectionMenuItems(CollectionKind.LibraryPlaylist(), hasTracks = false),
        )

        assertEquals(
            listOf(CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = false)),
            collectionMenuItems(CollectionKind.Favorites, hasTracks = false),
        )
        assertEquals(
            listOf(CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true)),
            collectionMenuItems(CollectionKind.Favorites, hasTracks = true),
        )

        assertEquals(
            listOf(CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true)),
            collectionMenuItems(CollectionKind.Album(hasArtistId = false), hasTracks = true),
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.OpenArtist, "Open artist", enabled = true),
            ),
            collectionMenuItems(CollectionKind.Album(hasArtistId = true), hasTracks = true),
        )

        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.SaveToLibrary, "Save to Library", enabled = true),
            ),
            collectionMenuItems(CollectionKind.YouTubePlaylist(isMix = false, saveStatus = null), hasTracks = true),
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.SaveToLibrary, "Saving…", enabled = false),
            ),
            collectionMenuItems(
                CollectionKind.YouTubePlaylist(isMix = false, saveStatus = PlaylistSaveStatus.Saving),
                hasTracks = true,
            ),
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.SaveToLibrary, "Saved", enabled = false),
            ),
            collectionMenuItems(
                CollectionKind.YouTubePlaylist(
                    isMix = false,
                    saveStatus = PlaylistSaveStatus.Saved(SavedLocalPlaylist("local-1", "Senja", 2)),
                ),
                hasTracks = true,
            ),
        )
        assertEquals(
            listOf(CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true)),
            collectionMenuItems(CollectionKind.YouTubePlaylist(isMix = true), hasTracks = true),
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.RenamePlaylist, "Ganti nama", enabled = true),
                CollectionMenuItem(CollectionMenuAction.DeletePlaylist, "Hapus playlist", enabled = true),
            ),
            collectionMenuItems(CollectionKind.LibraryPlaylist(), hasTracks = false, language = AppLanguage.Indonesian),
        )
    }

    @Test
    fun appendsCollectionDownloadMenuItemsForEveryDownloadPhase() {
        val idle = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 10, downloadableCount = 10, skippedCount = 0,
            downloadedCount = 0, downloadingCount = 0, queuedCount = 0, failedCount = 0,
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.DownloadAll, "Download all", enabled = true),
            ),
            collectionMenuItems(CollectionKind.Favorites, hasTracks = true, download = idle),
        )

        val downloading = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 40, downloadableCount = 40, skippedCount = 0,
            downloadedCount = 12, downloadingCount = 1, queuedCount = 27, failedCount = 0,
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.RenamePlaylist, "Rename", enabled = true),
                CollectionMenuItem(CollectionMenuAction.DeletePlaylist, "Delete playlist", enabled = true),
                CollectionMenuItem(CollectionMenuAction.CancelDownloads, "Cancel downloads", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RemoveDownloads, "Remove downloads", enabled = true),
            ),
            collectionMenuItems(CollectionKind.LibraryPlaylist(), hasTracks = true, download = downloading),
        )

        // Sebagian aktif (mis. hanya 1 lagu diunduh terpisah) tetap memberi aksi Unduh semua untuk sisanya.
        val partialActive = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 12, downloadableCount = 12, skippedCount = 0,
            downloadedCount = 0, downloadingCount = 1, queuedCount = 0, failedCount = 0,
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.DownloadAll, "Download all", enabled = true),
                CollectionMenuItem(CollectionMenuAction.CancelDownloads, "Cancel downloads", enabled = true),
            ),
            collectionMenuItems(CollectionKind.Album(hasArtistId = false), hasTracks = true, download = partialActive),
        )

        val downloaded = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 10, downloadableCount = 10, skippedCount = 0,
            downloadedCount = 10, downloadingCount = 0, queuedCount = 0, failedCount = 0,
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RemoveDownloads, "Remove downloads", enabled = true),
            ),
            collectionMenuItems(CollectionKind.Favorites, hasTracks = true, download = downloaded),
        )

        val failedOnly = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 10, downloadableCount = 10, skippedCount = 0,
            downloadedCount = 7, downloadingCount = 0, queuedCount = 0, failedCount = 3,
        )
        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Add all to queue", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RetryFailedDownloads, "Retry failed (3)", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RemoveDownloads, "Remove downloads", enabled = true),
            ),
            collectionMenuItems(CollectionKind.Favorites, hasTracks = true, download = failedOnly),
        )

        assertEquals(
            listOf(
                CollectionMenuItem(CollectionMenuAction.EnqueueAll, "Tambah semua ke antrean", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RetryFailedDownloads, "Coba lagi yang gagal (3)", enabled = true),
                CollectionMenuItem(CollectionMenuAction.RemoveDownloads, "Hapus unduhan", enabled = true),
            ),
            collectionMenuItems(
                CollectionKind.Favorites,
                hasTracks = true,
                language = AppLanguage.Indonesian,
                download = failedOnly,
            ),
        )
    }

    @Test
    fun buildsAccessibleCollectionDownloadButtonStateAcrossPhases() {
        val empty = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 0, downloadableCount = 0, skippedCount = 0,
            downloadedCount = 0, downloadingCount = 0, queuedCount = 0, failedCount = 0,
        )
        val emptyState = collectionDownloadButtonState("Manusia", empty, AppLanguage.English)
        assertEquals(false, emptyState.enabled)
        assertEquals("Download all songs in Manusia", emptyState.accessibilityLabel)

        val downloading = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 40, downloadableCount = 40, skippedCount = 0,
            downloadedCount = 12, downloadingCount = 1, queuedCount = 27, failedCount = 0,
        )
        val activeState = collectionDownloadButtonState("Manusia", downloading, AppLanguage.English)
        assertTrue(activeState.enabled)
        assertEquals("Cancel downloads for Manusia", activeState.accessibilityLabel)
        assertEquals("12 of 40 downloaded", activeState.stateLabel)

        val downloaded = CollectionDownloadSummary(
            ready = true, totalUniqueTracks = 10, downloadableCount = 10, skippedCount = 0,
            downloadedCount = 10, downloadingCount = 0, queuedCount = 0, failedCount = 0,
        )
        val doneState = collectionDownloadButtonState("Manusia", downloaded, AppLanguage.Indonesian)
        assertTrue(doneState.enabled)
        assertEquals("Terunduh. Hapus unduhan untuk Manusia", doneState.accessibilityLabel)
        assertEquals("Terunduh", doneState.stateLabel)
    }

    @Test
    fun collectionDownloadDialogStateGatesMobileDataSkipNoticeAndRemoveConfirmation() {
        val status = MutableStateFlow(OfflineStatusSnapshot(ready = true))
        val gateway = object : OfflineDownloadGateway {
            override val status: StateFlow<OfflineStatusSnapshot> = status.asStateFlow()

            override fun downloadAll(tracks: List<Track>): CollectionDownloadQueueOutcome {
                val unique = tracks.distinctBy { it.id }
                val downloadable = unique.filter(::canDownloadOffline)
                val skipped = unique.size - downloadable.size
                status.update { it.copy(queuedIds = it.queuedIds + downloadable.map { t -> t.id }) }
                return CollectionDownloadQueueOutcome(downloadable.size, skipped, 0, 0)
            }

            override fun cancelAll(trackIds: Collection<String>): Int {
                val targets = trackIds.toSet()
                var count = 0
                status.update { current ->
                    count = (current.queuedIds + current.downloadingIds).count { it in targets }
                    current.copy(queuedIds = current.queuedIds - targets, downloadingIds = current.downloadingIds - targets)
                }
                return count
            }

            override fun retryFailed(tracks: List<Track>): Int {
                val targets = tracks.map { it.id }.filter { it in status.value.failedIds }
                status.update { it.copy(queuedIds = it.queuedIds + targets, failedIds = it.failedIds - targets.toSet()) }
                return targets.size
            }

            override fun removeAll(tracks: List<Track>): Int {
                val targets = tracks.mapTo(HashSet()) { it.id }
                var count = 0
                status.update { current ->
                    count = current.downloadedIds.count { it in targets }
                    current.copy(downloadedIds = current.downloadedIds - targets)
                }
                return count
            }
        }

        val yt1 = Track("yt:track:a1", "A1", listOf("Senada"), source = "ytmusic")
        val yt2 = Track("yt:track:a2", "A2", listOf("Senada"), source = "ytmusic")
        val local = Track("local:voice.m4a", "Lokal", listOf("Saya"), source = "local")
        val mixed = listOf(yt1, yt2, local)

        val dialogState = CollectionDownloadDialogState(gateway)
        dialogState.latestTracks = mixed
        dialogState.latestSummary = summarizeCollectionDownloads(mixed, status.value)
        dialogState.latestDataSaverActive = true

        // Hemat data aktif: harus meminta konfirmasi sebelum mengantrekan.
        dialogState.requestDownloadAll()
        val prompt = assertNotNull(dialogState.mobileDataPrompt)
        assertEquals(2, prompt.tracksToQueue)
        assertEquals(1, prompt.skippedCount)
        assertTrue(status.value.queuedIds.isEmpty())

        // Konfirmasi -> mengantrekan 2 lagu YouTube dan menyalakan catatan lagu lokal dilewati.
        dialogState.confirmMobileDataDownload()
        assertNull(dialogState.mobileDataPrompt)
        assertEquals(setOf(yt1.id, yt2.id), status.value.queuedIds)
        assertTrue(dialogState.skipNoticeRequested)

        // Simulasikan selesai terunduh lalu minta hapus -> harus konfirmasi dulu.
        status.value = OfflineStatusSnapshot(ready = true, downloadedIds = setOf(yt1.id, yt2.id, "yt:track:other"))
        dialogState.latestSummary = summarizeCollectionDownloads(mixed, status.value)
        dialogState.requestRemoveDownloads()
        assertTrue(dialogState.confirmingRemove)
        assertEquals(3, status.value.downloadedIds.size)

        dialogState.confirmRemoveDownloads()
        assertFalse(dialogState.confirmingRemove)
        assertEquals(setOf("yt:track:other"), status.value.downloadedIds)

        // Koleksi lokal saja: tidak meminta konfirmasi data seluler, langsung tampilkan catatan dilewati.
        val localOnly = listOf(local)
        dialogState.latestTracks = localOnly
        dialogState.latestSummary = summarizeCollectionDownloads(localOnly, status.value)
        dialogState.requestDownloadAll()
        assertNull(dialogState.mobileDataPrompt)
        assertTrue(dialogState.skipNoticeRequested)
    }

    @Test
    fun playButtonIconHasAccessibleContrast() {
        val scheme = senadaColorScheme()
        val iconTint = textOnAccent(scheme.primary)

        assertTrue(contrastRatio(scheme.primary, iconTint) >= 4.5f)
    }

    @Test
    fun browsePillsAndCardsMeetAccessibleContrast() {
        val scheme = senadaColorScheme()

        assertTrue(contrastRatio(scheme.onSurface, scheme.background) >= 4.5f, "Active pill")
        assertTrue(contrastRatio(scheme.surfaceContainerHigh, scheme.onSurface) >= 4.5f, "Inactive pill")
        assertTrue(contrastRatio(scheme.surfaceContainer, scheme.onSurface) >= 4.5f, "Card title")
        assertTrue(contrastRatio(scheme.surfaceContainer, scheme.onSurfaceVariant) >= 4.5f, "Card subtitle")
    }

    @Test
    fun heroMetaCanDropTheNameShownAbove() {
        val album = AlbumDetail(
            id = "a",
            title = "T",
            artists = listOf("Nadira"),
            year = "2025",
            tracks = listOf(track("1", 200_000)),
        )
        val withArtist = albumCollectionMeta(album, null, AppLanguage.Indonesian)!!
        val without = albumCollectionMeta(album, null, AppLanguage.Indonesian, includeArtists = false)!!
        assertTrue("Nadira" in withArtist.display)
        assertFalse("Nadira" in without.display)
        assertFalse("Nadira" in without.spoken)
        assertTrue("2025" in without.display)

        val playlist = PlaylistDetail(
            id = "p",
            title = "P",
            owner = "Rani",
            tracks = listOf(track("1", 200_000)),
        )
        val withoutOwner = youTubePlaylistCollectionMeta(
            playlist,
            isMix = false,
            fallbackSubtitle = null,
            language = AppLanguage.Indonesian,
            includeOwner = false,
        )!!
        assertFalse("Rani" in withoutOwner.display)
        assertFalse("Rani" in withoutOwner.spoken)
    }

    @Test
    fun typeLabelIsPrependedOnce() {
        val meta = CollectionMeta(display = "3 lagu · 9 mnt", spoken = "3 lagu, 9 menit")
        assertEquals(
            CollectionMeta("Playlist · 3 lagu · 9 mnt", "Playlist, 3 lagu, 9 menit"),
            withTypeLabel(meta, "Playlist"),
        )
        val already = CollectionMeta(display = "Album · 2025", spoken = "Album, 2025")
        assertEquals(already, withTypeLabel(already, "Album"))
        assertEquals(meta, withTypeLabel(meta, null))
        assertEquals(meta, withTypeLabel(meta, " "))
        assertEquals(CollectionMeta("Favorit", "Favorit"), withTypeLabel(null, "Favorit"))
        assertNull(withTypeLabel(null, null))
    }

    @Test
    fun menuActionsRouteDownloadsToTheController() {
        val status = MutableStateFlow(OfflineStatusSnapshot(ready = true))
        val gateway = object : OfflineDownloadGateway {
            override val status: StateFlow<OfflineStatusSnapshot> = status.asStateFlow()

            override fun downloadAll(tracks: List<Track>): CollectionDownloadQueueOutcome {
                val ids = tracks.map { it.id }
                status.update { it.copy(queuedIds = it.queuedIds + ids) }
                return CollectionDownloadQueueOutcome(ids.size, 0, 0, 0)
            }

            override fun cancelAll(trackIds: Collection<String>): Int {
                val targets = trackIds.toSet()
                status.update { it.copy(queuedIds = it.queuedIds - targets, downloadingIds = it.downloadingIds - targets) }
                return targets.size
            }

            override fun retryFailed(tracks: List<Track>): Int {
                val targets = tracks.map { it.id }.filter { it in status.value.failedIds }
                status.update { it.copy(queuedIds = it.queuedIds + targets, failedIds = it.failedIds - targets.toSet()) }
                return targets.size
            }

            override fun removeAll(tracks: List<Track>): Int = 0
        }

        val tracks = listOf(Track("yt:track:1", "A", listOf("Senada"), source = "ytmusic"))
        val dialogState = CollectionDownloadDialogState(gateway).apply {
            latestTracks = tracks
            latestSummary = summarizeCollectionDownloads(tracks, status.value)
        }
        fun controller() = CollectionDownloadController(
            summary = summarizeCollectionDownloads(tracks, status.value).also { dialogState.latestSummary = it },
            state = dialogState,
        )

        val forwarded = mutableListOf<CollectionMenuAction>()

        routeCollectionMenuAction(CollectionMenuAction.DownloadAll, controller()) { forwarded += it }
        assertEquals(setOf("yt:track:1"), status.value.queuedIds)
        assertTrue(forwarded.isEmpty())

        routeCollectionMenuAction(CollectionMenuAction.CancelDownloads, controller()) { forwarded += it }
        assertTrue(status.value.queuedIds.isEmpty())
        assertTrue(forwarded.isEmpty())

        status.value = OfflineStatusSnapshot(ready = true, failedIds = setOf("yt:track:1"))
        routeCollectionMenuAction(CollectionMenuAction.RetryFailedDownloads, controller()) { forwarded += it }
        assertEquals(setOf("yt:track:1"), status.value.queuedIds)
        assertTrue(status.value.failedIds.isEmpty())
        assertTrue(forwarded.isEmpty())

        status.value = OfflineStatusSnapshot(ready = true, downloadedIds = setOf("yt:track:1"))
        routeCollectionMenuAction(CollectionMenuAction.RemoveDownloads, controller()) { forwarded += it }
        assertTrue(dialogState.confirmingRemove)
        assertTrue(forwarded.isEmpty())

        routeCollectionMenuAction(CollectionMenuAction.EnqueueAll, controller()) { forwarded += it }
        assertEquals(listOf(CollectionMenuAction.EnqueueAll), forwarded)

        forwarded.clear()
        routeCollectionMenuAction(CollectionMenuAction.DownloadAll, download = null) { forwarded += it }
        assertEquals(listOf(CollectionMenuAction.DownloadAll), forwarded)
    }

    @Test
    fun libraryPlaylistWithSourceOffersSyncFirst() {
        val enItems = collectionMenuItems(
            CollectionKind.LibraryPlaylist(hasSource = true),
            hasTracks = true,
            language = AppLanguage.English,
        )
        assertEquals(CollectionMenuAction.SyncFromSource, enItems.first().action)
        assertEquals("Sync from source", enItems.first().label)
        assertEquals(
            listOf(
                CollectionMenuAction.SyncFromSource,
                CollectionMenuAction.RenamePlaylist,
                CollectionMenuAction.DeletePlaylist,
            ),
            enItems.map { it.action },
        )

        val idItems = collectionMenuItems(
            CollectionKind.LibraryPlaylist(hasSource = true),
            hasTracks = false,
            language = AppLanguage.Indonesian,
        )
        assertEquals(CollectionMenuAction.SyncFromSource, idItems.first().action)
        assertEquals("Sinkronkan dari sumber", idItems.first().label)
    }

    @Test
    fun libraryPlaylistWithoutSourceHasNoSync() {
        val items = collectionMenuItems(
            CollectionKind.LibraryPlaylist(hasSource = false),
            hasTracks = true,
            language = AppLanguage.English,
        )
        assertTrue(items.none { it.action == CollectionMenuAction.SyncFromSource })
        assertEquals(
            listOf(CollectionMenuAction.RenamePlaylist, CollectionMenuAction.DeletePlaylist),
            items.map { it.action },
        )
    }
}
