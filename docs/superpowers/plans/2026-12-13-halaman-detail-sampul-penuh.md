# Halaman detail: sampul penuh — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tampilkan halaman album, playlist (katalog dan milik sendiri), Favorit, dan artis dengan hero sampul penuh gaya Apple Music (mockup A), dengan shell yang tepi ke tepi dan bar judul kaca saat menggulir.

**Architecture:** Paket baru `senada.app.detail` berisi:
- aturan murni (tinggi hero, ukuran gambar, kapan bar tampil);
- lapisan sampul (`HeroBackdrop`);
- tombol kaca hero;
- dua hero: `CoverHero` (album, playlist, Favorit) dan `ArtistHero`.

Shell (`AppShell.kt` dan berkas baru `shell/DetailPageChrome.kt`) mengenali halaman detail:
- untuk album, playlist katalog, artis, dan playlist sendiri, inset atas dan padding atas daftar dilepas;
- shell menggambar gradasi status bar dan bar judul kaca;
- shell membaca letak bawah judul hero lewat `LocalDetailHeroAnchor`.

Hero keluar dari padding samping 16 dp dengan modifier `layout`. Item daftar lain tidak berubah.

**Tech Stack:** Kotlin 2.2.21, Compose Multiplatform 1.9.3, Coil 3 (`AsyncImage`), `senada.liquid` (`rememberLiquidState`, `liquefiable`, `GlassPanel`), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-13-halaman-detail-sampul-penuh-design.md`. Baca spec ini dulu: semua nilai di bawah berasal darinya.

## Global Constraints

**Ukuran hero:**
- Sampul: `min(lebar, 0,52 × tinggi layar)`, paling kecil 200 dp.
- Artis: `min(lebar × 1,05, 0,55 × tinggi layar)`, paling kecil 200 dp.
- Favorit: `0,6 × lebar`.
- Layar lebar: lebar ≥ 600 dp, atau lebar > tinggi layar.

**Gambar dan latar:**
- Gambar hero 1080 px, atau 544 px saat hemat data, lewat `resizeGoogleArtwork`. URL non-Google tidak diubah.
- 45% bawah hero memudar ke `MaterialTheme.colorScheme.background`. Tidak ada blur, parallax, atau piringan.
- Tanpa gambar: gradasi `surfaceContainerHigh` ke latar, dengan ikon pengganti 96 dp alpha 0,5.
- Favorit: gradasi `SenadaPalette.Favorite` alpha 0,55 ke latar, dengan hati 96 dp.
- Gradasi status bar: hitam alpha 0,35 sampai 0, setinggi status bar + 24 dp, hanya di halaman tepi ke tepi.

**Tombol:**
- Tombol atas: lingkaran kaca 44 dp dengan sasaran sentuh 48 dp, 12 dp dari tepi, di bawah status bar. Kembali di kiri, unduh dan ⋯ di kanan.
- Putar/Acak: dua pil kaca sama lebar, tinggi 48 dp, jarak 10 dp. Saat koleksi diputar, "Putar" (`action_play`) menjadi "Jeda" (`action_pause`). Tombol nonaktif tampil dengan alpha 0,38.
- Artis: putar bundar 56 dp. Acak bundar 40 dp dengan sasaran 48 dp. Ikuti berupa pil kaca. Pada `fontScale ≥ 1,5`, tombol putar pindah ke baris Ikuti.

**Teks:**
- Judul hero: 24 sp ExtraBold, maksimal 2 baris, heading.
- Nama artis di hero artis: 32 sp.
- Baris nama: 14 sp Bold.
- Baris keterangan: 12 sp, alpha 0,55.

**Bar judul:**
- Bar: kembali 44 dp dan judul 15 sp Bold dalam pil kaca. Tidak ada ⋯. Memudar dalam 180 ms, atau langsung bila `look.animationScale == 0f`.
- Bar tidak ada di Favorit.

**Proses:**
- Tidak ada ripple di tombol hero (`indication = null`).
- Bukti hanya WebP atau JPEG kecil (~540 px, ≤150 KB), tidak pernah PNG.
- Commit memakai conventional commits tanpa trailer Co-Authored-By.
- Jangan menyentuh `PlaybackController`.

**Build dan uji:**

```
JAVA_HOME="C:/Users/adity/AppData/Local/Temp/senada-jank-tools/jdk-17.0.21.1+2" ./gradlew -q :composeApp:testDebugUnitTest :composeApp:assembleDebug
```

## Review Focus

1. **Judul sangat panjang** (album 80 karakter, nama artis dua kata panjang) harus terpotong rapi di 2 baris dan tidak menimpa tombol atas maupun area sampul yang terang. Ini diuji di emulator dengan album berjudul panjang (Task 4, langkah bukti).
2. **Rotasi lanskap** di halaman album dan artis menampilkan sampul persegi di tengah, bukan strip tipis. Diuji di Task 1 lewat `heroIsWide` dan `coverHeroHeight(800.dp, 400.dp)`, dan diperiksa di emulator (Task 6, langkah bukti).
3. **Hero belum punya letak judul** (pertama kali tampil, atau `titleBottomPx == 0`): bar tidak boleh muncul selama hero masih terlihat. Diuji di Task 1 (`titleBarHiddenWhileTitlePositionUnknown`).
4. **Berpindah dari halaman detail ke Beranda atau Pustaka** mengembalikan inset atas dan padding normal, dan bar judul hilang. Diuji di Task 2 lewat tabel `detailPageKind`.
5. **Playlist kosong, album tanpa lagu, dan artis tanpa foto** tetap menampilkan hero dengan ikon pengganti, dengan Putar dan Acak nonaktif. Diperiksa di emulator (Task 5, langkah bukti), dan diuji di Task 1 lewat `heroArtworkUrl` untuk URL kosong.

---

### Task 1: Aturan hero murni dan baris keterangan

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/DetailHeroRules.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/CollectionHeader.kt` (`albumCollectionMeta`, `youTubePlaylistCollectionMeta`, fungsi baru `withTypeLabel`)
- Test: `composeApp/src/commonTest/kotlin/senada/app/detail/DetailHeroRulesTest.kt`, `composeApp/src/commonTest/kotlin/senada/app/CollectionHeaderTest.kt`

**Interfaces:**
- Produces (di `DetailHeroRules.kt`):
  - `internal val HeroMinHeight: Dp = 200.dp`
  - `internal val HeroWideWidth: Dp = 600.dp`
  - `internal fun coverHeroHeight(width: Dp, screenHeight: Dp): Dp`
  - `internal fun artistHeroHeight(width: Dp, screenHeight: Dp): Dp`
  - `internal fun favoritesHeroHeight(width: Dp): Dp`
  - `internal fun heroIsWide(width: Dp, screenHeight: Dp): Boolean`
  - `internal fun heroArtworkUrl(url: String?, dataSaver: Boolean): String?`: kosong atau blank menjadi `null`, selain itu `resizeGoogleArtwork(url, if (dataSaver) 544 else 1080)`.
  - `internal fun detailTitleBarVisible(heroVisible: Boolean, heroScrollPx: Int, titleBottomPx: Int, barBottomPx: Int): Boolean`
- Produces (di `CollectionHeader.kt`):
  - `albumCollectionMeta(detail, fallbackSubtitle, language, includeArtists: Boolean = true)`
  - `youTubePlaylistCollectionMeta(detail, isMix, fallbackSubtitle, language, includeOwner: Boolean = true)`
  - `internal fun withTypeLabel(meta: CollectionMeta?, label: String?): CollectionMeta?`

- [ ] **Step 1: Tulis uji yang gagal** di `DetailHeroRulesTest.kt`

```kotlin
@Test fun coverHeroFollowsWidthOnTallPhones() = assertEquals(390.dp, coverHeroHeight(390.dp, 844.dp))
@Test fun coverHeroCapsAtHalfTheScreen() = assertEquals(332.8.dp, coverHeroHeight(360.dp, 640.dp))
@Test fun coverHeroInLandscapeIsShortButNeverBelowMinimum() {
    assertEquals(208.dp, coverHeroHeight(800.dp, 400.dp))
    assertEquals(200.dp, coverHeroHeight(300.dp, 300.dp))
}
@Test fun artistHeroIsSlightlyTaller() {
    assertEquals(409.5.dp, artistHeroHeight(390.dp, 844.dp))
    assertEquals(220.dp, artistHeroHeight(800.dp, 400.dp))
}
@Test fun favoritesHeroIsSixTenthsOfWidth() = assertEquals(234.dp, favoritesHeroHeight(390.dp))
@Test fun wideMeansTabletOrLandscape() {
    assertFalse(heroIsWide(390.dp, 844.dp)); assertFalse(heroIsWide(599.dp, 900.dp))
    assertTrue(heroIsWide(600.dp, 1000.dp)); assertTrue(heroIsWide(700.dp, 400.dp))
}
@Test fun heroArtworkSizeFollowsDataSaver() {
    val g = "https://lh3.googleusercontent.com/abc=w120-h120"
    assertEquals("https://lh3.googleusercontent.com/abc=w1080-h1080", heroArtworkUrl(g, dataSaver = false))
    assertEquals("https://lh3.googleusercontent.com/abc=w544-h544", heroArtworkUrl(g, dataSaver = true))
    assertEquals("https://example.com/a.jpg", heroArtworkUrl("https://example.com/a.jpg", false))
    assertNull(heroArtworkUrl("  ", false)); assertNull(heroArtworkUrl(null, false))
}
@Test fun titleBarShowsOnceTheTitlePassesUnderTheBar() {
    assertFalse(detailTitleBarVisible(heroVisible = true, heroScrollPx = 0, titleBottomPx = 900, barBottomPx = 300))
    assertFalse(detailTitleBarVisible(true, heroScrollPx = 599, titleBottomPx = 900, barBottomPx = 300))
    assertTrue(detailTitleBarVisible(true, heroScrollPx = 600, titleBottomPx = 900, barBottomPx = 300))
    assertTrue(detailTitleBarVisible(heroVisible = false, heroScrollPx = 0, titleBottomPx = 900, barBottomPx = 300))
}
@Test fun titleBarHiddenWhileTitlePositionUnknown() =
    assertFalse(detailTitleBarVisible(true, heroScrollPx = 5_000, titleBottomPx = 0, barBottomPx = 300))
```

Bandingkan nilai `Dp` dengan toleransi kecil bila pembulatan float membuat `332.8.dp` atau `409.5.dp` meleset (misalnya `assertEquals(expected.value, actual.value, 0.01f)`).

- [ ] **Step 2: Tulis uji meta yang gagal** di `CollectionHeaderTest.kt`

```kotlin
@Test fun heroMetaCanDropTheNameShownAbove() {
    val album = AlbumDetail(id = "a", title = "T", artists = listOf("Nadira"), year = "2025", tracks = listOf(track("1", 200_000)))
    val withArtist = albumCollectionMeta(album, null, AppLanguage.Indonesian)!!
    val without = albumCollectionMeta(album, null, AppLanguage.Indonesian, includeArtists = false)!!
    assertTrue("Nadira" in withArtist.display)
    assertFalse("Nadira" in without.display); assertFalse("Nadira" in without.spoken)
    assertTrue("2025" in without.display)
    val playlist = PlaylistDetail(id = "p", title = "P", owner = "Rani", tracks = listOf(track("1", 200_000)))
    assertFalse("Rani" in youTubePlaylistCollectionMeta(playlist, isMix = false, fallbackSubtitle = null, AppLanguage.Indonesian, includeOwner = false)!!.display)
}
@Test fun typeLabelIsPrependedOnce() {
    val meta = CollectionMeta(display = "3 lagu · 9 mnt", spoken = "3 lagu, 9 menit")
    assertEquals(CollectionMeta("Playlist · 3 lagu · 9 mnt", "Playlist, 3 lagu, 9 menit"), withTypeLabel(meta, "Playlist"))
    val already = CollectionMeta(display = "Album · 2025", spoken = "Album, 2025")
    assertEquals(already, withTypeLabel(already, "Album"))
    assertEquals(meta, withTypeLabel(meta, null)); assertEquals(meta, withTypeLabel(meta, " "))
    assertEquals(CollectionMeta("Favorit", "Favorit"), withTypeLabel(null, "Favorit"))
    assertNull(withTypeLabel(null, null))
}
```

Pakai helper `track(id, durationMs)` yang sudah ada di `CollectionHeaderTest`. Sesuaikan nama enum bahasa dengan `AppLanguage` yang ada.

- [ ] **Step 3: Jalankan uji dan pastikan gagal**

Run: perintah build di Global Constraints. Expected: kompilasi gagal karena fungsi belum ada.

- [ ] **Step 4: Implementasikan** fungsi-fungsi di Interfaces.
  - `detailTitleBarVisible` = `!heroVisible || (titleBottomPx > 0 && titleBottomPx - heroScrollPx <= barBottomPx)`.
  - `withTypeLabel` menyambung dengan `" · "` di `display` dan `", "` di `spoken`. Fungsi ini tidak menambah label bila `display` sudah diawali label itu.
  - `includeArtists`/`includeOwner = false` hanya membuang bagian nama dari `prefix`.

- [ ] **Step 5: Jalankan uji dan pastikan lulus**

Run: perintah build. Expected: semua uji lulus. Uji meta lama tetap lulus, karena nilai bawaan parameter baru adalah `true`.

- [ ] **Step 6: Commit**

```bash
git add composeApp/src/commonMain/kotlin/senada/app/detail composeApp/src/commonMain/kotlin/senada/app/CollectionHeader.kt composeApp/src/commonTest/kotlin/senada/app
git commit -m "feat: add detail hero sizing and meta rules"
```

---

### Task 2: Shell tepi ke tepi, gradasi status bar, dan bar judul

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/shell/DetailPageChrome.kt`
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/HeroBleed.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/shell/AppShell.kt` (padding atas, inset atas, `horizontalPadding`, overlay di dekat `ShellHomeTopScrim`)
- Test: `composeApp/src/commonTest/kotlin/senada/app/shell/DetailPageChromeTest.kt`

**Interfaces:**
- Consumes: `detailTitleBarVisible` dari Task 1.
- Produces:
  - `internal enum class DetailPageKind { None, Catalog, LibraryPlaylist, Favorites }`
  - `internal fun detailPageKind(destination: AppDestination, catalogRoute: CatalogRoute?, openedPlaylistId: String?, librarySection: LibraryFilter): DetailPageKind`
  - `internal val DetailPageKind.edgeToEdge: Boolean` (true untuk `Catalog` dan `LibraryPlaylist`)
  - `internal class DetailHeroAnchor { var titleBottomPx: Int }` (didukung `mutableIntStateOf`)
  - `internal val LocalDetailHeroAnchor = staticCompositionLocalOf<DetailHeroAnchor?> { null }`
  - `@Composable internal fun BoxScope.DetailStatusScrim(visible: Boolean)`
  - `@Composable internal fun BoxScope.DetailTitleBar(visible: Boolean, title: String, onBack: () -> Unit)`
  - `internal val DetailPagePadding: Dp = 16.dp`, di `HeroBleed.kt`. `AppShell` memakai nilai ini untuk cabang `else` di `horizontalPadding`.
  - `internal fun Modifier.heroBleed(horizontal: Dp = DetailPagePadding): Modifier`: ukur dengan lebar maksimum + 2 × `horizontal`, laporkan lebar asli, dan tempatkan di x = −`horizontal`.

- [ ] **Step 1: Tulis uji tabel yang gagal** di `DetailPageChromeTest.kt`

```kotlin
@Test fun detailPageKindCoversEveryPage() {
    val album = CatalogRoute.Album(id = "a", title = "T")
    assertEquals(DetailPageKind.Catalog, detailPageKind(AppDestination.Home, album, null, LibraryFilter.All))
    assertEquals(DetailPageKind.Catalog, detailPageKind(AppDestination.Library, CatalogRoute.Artist(id = "x", name = "N"), "pl", LibraryFilter.Favorites))
    assertEquals(DetailPageKind.Catalog, detailPageKind(AppDestination.Search, CatalogRoute.Playlist(id = "p", title = "P"), null, LibraryFilter.All))
    assertEquals(DetailPageKind.LibraryPlaylist, detailPageKind(AppDestination.Library, null, "pl", LibraryFilter.Playlists))
    assertEquals(DetailPageKind.Favorites, detailPageKind(AppDestination.Library, null, null, LibraryFilter.Favorites))
    assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Library, null, null, LibraryFilter.All))
    assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Home, null, null, LibraryFilter.Favorites))
    assertEquals(DetailPageKind.None, detailPageKind(AppDestination.Profile, null, "pl", LibraryFilter.All))
    assertTrue(DetailPageKind.Catalog.edgeToEdge); assertTrue(DetailPageKind.LibraryPlaylist.edgeToEdge)
    assertFalse(DetailPageKind.Favorites.edgeToEdge); assertFalse(DetailPageKind.None.edgeToEdge)
}
```

Tambahkan satu baris yang memastikan `CatalogRoute.Mood` dan `CatalogRoute.DailyMix` memberi `None` dan `Catalog`, dengan konstruktor yang ada di `AppNavigator.kt`. Daily Mix memakai halaman playlist, jadi hasilnya `Catalog`.

- [ ] **Step 2: Jalankan uji dan pastikan gagal.** Expected: kompilasi gagal.

- [ ] **Step 3: Implementasikan `DetailPageChrome.kt` dan `HeroBleed.kt`**
  - **Aturan `detailPageKind`:**
    - `catalogRoute` Artist, Album, Playlist, atau DailyMix memberi `Catalog`, apa pun tabnya;
    - `catalogRoute` lain memberi `None`;
    - tanpa route katalog, `Library` dengan `openedPlaylistId != null` memberi `LibraryPlaylist`;
    - tanpa route katalog, `Library` dengan `librarySection == Favorites` memberi `Favorites`;
    - selain itu `None`.
  - **`DetailStatusScrim`** adalah `Box` di `TopCenter` dengan gradasi seperti di Global Constraints.
  - **`DetailTitleBar`** adalah `Row` di `TopCenter` dengan padding atas setinggi status bar + 6 dp dan padding samping 12 dp. Isinya `GlassPanel(CircleShape, kind = GlassKind.Lens)` 44 dp dengan ikon kembali (sasaran 48 dp, `clickable(indication = null)`, deskripsi dari string kembali yang dipakai `CollectionBackButton`), lalu judul dalam `GlassPanel(RoundedCornerShape(50))`. Seluruhnya dibungkus `AnimatedVisibility(fadeIn/fadeOut(tween(180)))`, atau tanpa animasi bila `LocalSenadaLook.current.animationScale == 0f`.

- [ ] **Step 4: Sambungkan di `AppShell.kt`**
  - **Jenis halaman:** `val detailKind = detailPageKind(navigator.destination, currentCatalogRoute, openedPlaylistId, librarySection)`.
  - **Inset atas:** bila `detailKind.edgeToEdge`, modifier inset daftar hanya memakai `WindowInsetsSides.Horizontal` (seperti cabang `homePage`), dan padding atas `contentPadding` menjadi `0.dp`.
  - **Anchor:** `val heroAnchor = remember(pageKey) { DetailHeroAnchor() }`, lalu sediakan `LocalDetailHeroAnchor provides heroAnchor` di sekitar `LazyColumn`.
  - **Overlay**, setelah `ShellHomeTopScrim`:
    - `DetailStatusScrim(visible = detailKind.edgeToEdge)`;
    - `DetailTitleBar(visible = titleBarVisible, title = …, onBack = { navigator.back() })`.
  - **`titleBarVisible`** berasal dari `derivedStateOf`:
    - `detailKind.edgeToEdge && detailTitleBarVisible(heroVisible = listState.firstVisibleItemIndex == 0, heroScrollPx = listState.firstVisibleItemScrollOffset, titleBottomPx = heroAnchor.titleBottomPx, barBottomPx = safeTop + 56.dp dalam px)`.
  - **Judul bar:** `currentCatalogRoute.label(appLanguage)` untuk `Catalog`, atau nama playlist yang terbuka untuk `LibraryPlaylist` (cari `Playlist` dengan `openedPlaylistId` yang sama seperti yang dioper ke `LibraryTab`).

- [ ] **Step 5: Jalankan uji dan build.** Expected: semua lulus. Di emulator, halaman album lama (masih kartu) kini mulai di bawah status bar. Itu wajar sampai Task 4.

- [ ] **Step 6: Commit** dengan pesan `feat: run detail pages edge to edge with a glass title bar`.

---

### Task 3: Lapisan sampul, tombol kaca hero, dan `CoverHero`

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/HeroBackdrop.kt`
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/HeroGlassButtons.kt`
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/CoverHero.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/CollectionHeader.kt`. Ekstrak lembar menu dari `CollectionActionRow` menjadi `CollectionMenuSheet`, dan ekstrak routing aksi unduhan menjadi `routeCollectionMenuAction`. `CollectionHeader` lama memakai keduanya, agar perilakunya sama sampai dihapus di Task 7.
- Test: `composeApp/src/commonTest/kotlin/senada/app/CollectionHeaderTest.kt`

**Interfaces:**
- Consumes: Task 1 (`coverHeroHeight`, `favoritesHeroHeight`, `heroIsWide`, `heroArtworkUrl`) dan Task 2 (`heroBleed`, `LocalDetailHeroAnchor`).
- Produces:

```kotlin
@Composable internal fun HeroBackdrop(
    artworkUrl: String?, placeholderUrl: String?, fallbackIcon: ImageVector, height: Dp, wide: Boolean,
    accent: Color?, tint: Color? = null, imageAlignment: Alignment = Alignment.Center,
    liquidState: LiquidState?, modifier: Modifier = Modifier,
)
@Composable internal fun HeroGlassCircle(icon: ImageVector, contentDescription: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, size: Dp = 44.dp, enabled: Boolean = true)
@Composable internal fun HeroGlassPill(text: String, icon: ImageVector?, contentDescription: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true)
@Composable internal fun CollectionMenuSheet(title: String, subtitle: String?, cover: CollectionCover,
    menuItems: List<CollectionMenuItem>, onDismiss: () -> Unit, onAction: (CollectionMenuAction) -> Unit)
internal fun routeCollectionMenuAction(action: CollectionMenuAction, download: CollectionDownloadController?,
    onMenuAction: (CollectionMenuAction) -> Unit)
internal data class CoverHeroModel(
    val title: String, val nameLine: String? = null, val nameIsAccent: Boolean = false,
    val detail: CollectionMeta?, val artworkUrl: String?, val placeholderUrl: String? = null,
    val fallbackIcon: ImageVector, val favoritesTint: Color? = null,
    val menuItems: List<CollectionMenuItem>, val canPlay: Boolean, val isPlaying: Boolean = false,
)
@Composable internal fun CoverHero(
    model: CoverHeroModel, onMenuAction: (CollectionMenuAction) -> Unit, onPlay: () -> Unit, onShuffle: () -> Unit,
    onBack: (() -> Unit)?, download: CollectionDownloadController?, onNameClick: (() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
)
```

- [ ] **Step 1: Tulis uji routing yang gagal**: `menuActionsRouteDownloadsToTheController`.
  - Dengan `CollectionDownloadController` palsu (pola gateway palsu di uji `collectionDownloadDialogStateGates…` yang sudah ada), `DownloadAll`, `CancelDownloads`, `RetryFailedDownloads`, dan `RemoveDownloads` memanggil controller dan tidak memanggil `onMenuAction`.
  - `EnqueueAll` memanggil `onMenuAction(EnqueueAll)`.
  - Tanpa controller (`null`), `DownloadAll` diteruskan ke `onMenuAction`.
- [ ] **Step 2: Jalankan uji dan pastikan gagal.**
- [ ] **Step 3: Implementasikan `routeCollectionMenuAction` dan `CollectionMenuSheet`** dengan memindahkan kode yang ada (blok `when` di `CollectionHeader` dan `OverflowActionSheet` beserta pemetaan ikonnya di `CollectionActionRow`), lalu jalankan uji sampai lulus.
- [ ] **Step 4: Implementasikan `HeroBackdrop`**
  - **Gambar:** `AsyncImage(heroArtworkUrl(artworkUrl, LocalDataSaverActive.current))`, `ContentScale.Crop` dengan `imageAlignment`. `placeholderUrl` digambar di bawahnya, agar sampul kecil dari cache tampil selama gambar besar dimuat.
  - **Pudar:** gradasi ke latar pada 45% bawah.
  - **`wide`:** gambar menjadi persegi `height × height` di tengah. Sisi kiri dan kanannya diisi `accent` alpha 0,25 memudar ke latar, atau latar saja bila `accent == null`.
  - **Tanpa gambar:** gradasi `tint ?: surfaceContainerHigh` (alpha 0,55 bila `tint`) ke latar, dengan ikon 96 dp alpha 0,5 di tengah.
  - **Kaca:** lapisan gambar dan isian diberi `liquefiable(liquidState)` bila tidak null, seperti `LanjutkanCoverGlow`.
- [ ] **Step 5: Implementasikan tombol kaca.**
  - `HeroGlassCircle` memakai `GlassPanel(CircleShape, kind = GlassKind.Lens)`. `HeroGlassPill` memakai `GlassPanel(RoundedCornerShape(50), kind = GlassKind.Panel)`.
  - Keduanya `clickable(interactionSource = null, indication = null, role = Role.Button)` dengan `contentDescription`.
  - Isinya putih, dengan alpha 0,38 dan tidak bisa diklik bila `!enabled`.
  - Pil berisi ikon 18 dp dan teks `labelLarge` 14 sp ExtraBold.
- [ ] **Step 6: Implementasikan `CoverHero`**
  - **Wadah:** `Column(Modifier.heroBleed())`.
  - **Liquid state:** `val heroLiquid = if (LocalSenadaLook.current.glass) rememberLiquidState() else null`.
  - **Ukuran:** lebar dan tinggi layar dari `BoxWithConstraints` dan `LocalWindowInfo`/`LocalConfiguration` yang sudah dipakai di proyek. Tinggi: `favoritesHeroHeight` bila `model.favoritesTint != null`, selain itu `coverHeroHeight`. Aksen: `rememberResolvedLanjutkanAccent(model.artworkUrl, null)`, dan bila null `model.favoritesTint`.
  - **Lapisan, dalam satu `Box`:**
    1. `HeroBackdrop`.
    2. Tombol atas, dibungkus `CompositionLocalProvider(LocalLiquidState provides heroLiquid)`. Jaraknya 12 dp dari tepi. Padding atasnya status bar + 6 dp, kecuali Favorit yang memakai 12 dp.
       - Kiri: `HeroGlassCircle` kembali, bila `onBack != null`.
       - Kanan: `CollectionDownloadIconButton(title, download)` dan `HeroGlassCircle(SenadaIcons.More)` yang membuka `CollectionMenuSheet`.
    3. Kolom teks, berpusat dan menimpa bagian sampul yang memudar. Padding samping 16 dp. Bawahnya diletakkan agar berakhir tepat pada `height`.
       - **Judul.** Tulis `LocalDetailHeroAnchor.current?.titleBottomPx` dari `onGloballyPositioned`: bawah judul dikurangi atas `Column` hero, keduanya dalam koordinat root.
       - **Baris nama.** Warnanya `accessibleAccent(accent, background)` bila `nameIsAccent`, selain itu putih 70%. Bisa diketuk bila `onNameClick != null`.
       - **Keterangan.**
  - **Di bawah `Box`,** dengan padding samping 16 dp dan jarak atas 16 dp:
    - `Row` berisi dua `HeroGlassPill` dengan `weight(1f)` dan jarak 10 dp, dibungkus `LocalLiquidState provides heroLiquid`. Teks dan deskripsinya: `action_play`/`action_pause` dengan `a11y_play_track`/`a11y_pause_track` ditambah judul, dan `action_shuffle` dengan `a11y_shuffle_play`.
    - `CollectionDownloadStatusCard(download)` bila ada.
    - `below()`.
  - **Dialog:** `CollectionDownloadDialogs(title, download)` di akhir.
- [ ] **Step 7: Build.** Expected: lulus, dengan hero baru belum dipakai.
- [ ] **Step 8: Commit** dengan pesan `feat: add cover hero, glass hero buttons and hero backdrop`.

---

### Task 4: Album dan playlist katalog memakai `CoverHero`

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/CatalogPages.kt` (`albumDetailScreen`)
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/PlaylistCatalogPage.kt` (item header)

**Interfaces:**
- Consumes: `CoverHero`, `CoverHeroModel` (Task 3), serta `withTypeLabel` dan parameter `includeArtists`/`includeOwner` (Task 1).

- [ ] **Step 1: Album.** Ganti `CollectionHeader` dengan `CoverHero`. Model:
  - `title = displayTitle`;
  - `nameLine = primaryArtist` (null bila kosong), `nameIsAccent = true`;
  - `detail = albumCollectionMeta(detail, route.subtitle, language, includeArtists = false)`, karena tipenya sudah di depan;
  - `artworkUrl = detail?.artworkUrl`, `placeholderUrl = route.artworkUrl`, `fallbackIcon = SenadaIcons.Album`.

  `onNameClick` membuka artis bila `artistId != null`. Hapus `AlbumArtistChip` dan item `album-tracks-heading-*`.
- [ ] **Step 2: Playlist katalog.** Ganti `CollectionHeader` dengan `CoverHero`. Model:
  - `nameLine = detail?.owner` (tidak beraksen, tidak bisa diketuk);
  - `detail = withTypeLabel(youTubePlaylistCollectionMeta(..., includeOwner = false), label)`. `label` adalah `catalog_type_playlist` bila bukan mix dan bukan Daily Mix. Untuk mix, label sudah ada di meta. Untuk Daily Mix, `label` null.

  Isi `footer` yang sekarang (catatan mix, status simpan, terpotong) pindah ke `below`. Hapus judul bagian "Daftar lagu" playlist bila ada, seperti di album.
- [ ] **Step 3: Build dan uji.** Expected: lulus.
- [ ] **Step 4: Periksa di emulator.**
  - Buka album dari Cari. Sampul penuh mulai di bawah status bar, dan tombol kembali, unduh, ⋯, Putar, dan Acak bekerja.
  - Gulir sampai judul hilang di balik bagian atas. Bar judul kaca muncul, dan tombol kembalinya bekerja.
  - Buka album dengan judul panjang. Judul terpotong di 2 baris (Review Focus 1).
  - Buka playlist katalog dan Daily Mix dari Beranda.
- [ ] **Step 5: Commit** dengan pesan `feat: full cover hero on catalog album and playlist pages`.

---

### Task 5: Playlist sendiri dan Favorit memakai `CoverHero`

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/LibraryViews.kt` (`favoritesTab` header, `PlaylistHeader`)

- [ ] **Step 1: Playlist sendiri.**
  - `CoverHero` dengan `onBack = onClose` (perilaku sekarang) dan `detail = withTypeLabel(playlistCollectionMeta(...), appString(Res.string.catalog_type_playlist))`.
  - `artworkUrl` adalah sampul lagu pertama, dan `fallbackIcon = SenadaIcons.Library`.
  - Chip Ubah urutan pindah ke `below`.
  - Dialog ganti nama dan hapus tetap di tempatnya.
- [ ] **Step 2: Favorit.** `CoverHero` dengan:
  - `onBack = null`, `artworkUrl = null`;
  - `fallbackIcon = SenadaIcons.HeartFilled`, `favoritesTint = SenadaPalette.Favorite`;
  - `detail = withTypeLabel(favoritesCollectionMeta(...), appString(Res.string.library_favorites_eyebrow))`.
- [ ] **Step 3: Build dan uji.** Expected: lulus.
- [ ] **Step 4: Periksa di emulator** (Review Focus 5).
  - Playlist sendiri: tutup lewat tombol kembali hero, lewat bar judul, dan lewat gestur kembali. Coba Ubah urutan, ganti nama, dan hapus.
  - Playlist kosong: ikon pengganti tampil, dan Putar serta Acak nonaktif.
  - Favorit: hero merah dengan hati, di bawah chip yang lengket, tanpa tombol kembali dan tanpa bar judul.
- [ ] **Step 5: Commit** dengan pesan `feat: full cover hero on own playlists and favorites`.

---

### Task 6: `ArtistHero` dan lagu populer tanpa kartu

**Files:**
- Create: `composeApp/src/commonMain/kotlin/senada/app/detail/ArtistHero.kt`
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/CatalogPages.kt` (`artistDetailScreen`)

**Interfaces:**
- Consumes: `HeroBackdrop`, `HeroGlassCircle`, `HeroGlassPill` (Task 3), `artistHeroHeight` dan `heroIsWide` (Task 1), `heroBleed` dan `LocalDetailHeroAnchor` (Task 2), serta `artistFollowControlState` (yang sudah ada).
- Produces:

```kotlin
@Composable internal fun ArtistHero(
    name: String, monthlyListeners: String?, artworkUrl: String?, placeholderUrl: String?,
    canPlay: Boolean, followed: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit,
    onToggleFollow: () -> Unit, onBack: () -> Unit,
)
```

- [ ] **Step 1: Implementasikan `ArtistHero`**
  - **Latar:** `HeroBackdrop` dengan `imageAlignment = Alignment.TopCenter` dan `fallbackIcon = SenadaIcons.Person`. Tingginya `artistHeroHeight`.
  - **Atas:** tombol kembali kaca di kiri atas, tanpa ⋯.
  - **Nama:** di kiri bawah, 32 sp ExtraBold, maksimal 2 baris, heading. Laporkan bawahnya ke `LocalDetailHeroAnchor`. Di bawahnya pendengar bulanan.
  - **Putar:** `HeroGlassCircle(SenadaIcons.Play, size = 56.dp)` di kanan, sejajar nama, dengan deskripsi `catalog_artist_play_top_a11y`.
  - **Di bawah nama:**
    - `HeroGlassPill(artistFollowControlState(name, followed).label, …)` dengan deskripsi `accessibilityLabel` dan `stateDescription` dari `stateLabel`;
    - `HeroGlassCircle(SenadaIcons.Shuffle, size = 40.dp)` dengan sasaran 48 dp dan deskripsi `catalog_artist_shuffle_top_a11y`.
  - **Font besar:** saat `LocalDensity.current.fontScale >= 1.5f`, lingkaran putar pindah ke ujung baris Ikuti.
- [ ] **Step 2: Pakai di `artistDetailScreen`.**
  - Hapus item `artist-back-*`. Item `artist-header-*` (dengan `LaunchedEffect` metadata yang ada) memanggil `ArtistHero` dengan `placeholderUrl = route.artworkUrl` dan `onBack`.
  - `artist-songs-card-*` tidak lagi memakai `SenadaCard` dan `HorizontalDivider`. Setiap `TrackRow` memakai padding vertikal 6 dp tanpa padding samping tambahan. Baris "lihat semua" langsung di bawahnya.
- [ ] **Step 3: Build dan uji.** Expected: lulus.
- [ ] **Step 4: Periksa di emulator.**
  - Buka artis dari Cari: putar, acak, ikuti dan berhenti mengikuti, "lihat semua", album.
  - Bar judul muncul setelah nama tergulir.
  - Putar emulator ke lanskap: sampul dan foto persegi di tengah dengan sisi berwarna (Review Focus 2).
  - Setel ukuran font terbesar: tombol putar pindah ke baris Ikuti.
- [ ] **Step 5: Commit** dengan pesan `feat: full photo hero on the artist page`.

---

### Task 7: Hapus kode lama, bukti, dan PR

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/senada/app/CollectionHeader.kt`. Hapus `CollectionHeader`, `CollectionCoverTile`, `CollectionActionRow`, dan `CollectionTopBar`. Pertahankan `CollectionBackButton`, `CollectionPlayButtons`, `CompactCollectionHeader`, `CollectionCover`, `CollectionMenuSheet`, dan `routeCollectionMenuAction`.
- Modify: `composeApp/src/commonMain/kotlin/senada/app/tabs/CatalogPages.kt`. Hapus `ArtistHeroCard`, `ArtistFollowButton` (bila tidak dipakai lagi), dan `AlbumArtistChip`.
- Create: `docs/superpowers/evidence/detail-full-cover/*.webp`
- Hapus juga string yang tidak dipakai lagi dari `values/strings.xml` dan `values-id/strings.xml`. Periksa dengan `grep` di `composeApp/src`.

- [ ] **Step 1: Hapus kode dan string mati.** Pastikan tidak ada pemanggil dengan `grep -rn "CollectionHeader(\|CollectionTopBar(\|ArtistHeroCard(\|AlbumArtistChip(" composeApp/src`. Expected: tidak ada hasil, kecuali `CompactCollectionHeader(`.
- [ ] **Step 2: Build dan uji.** Expected: lulus. Laporkan jumlah uji dari `composeApp/build/test-results/testDebugUnitTest/*.xml`.
- [ ] **Step 3: Ambil bukti dari emulator.**
  - Ambil tangkapan untuk album, playlist katalog, artis, Favorit, playlist sendiri, bar judul saat menggulir, dan lanskap.
  - Simpan sebagai WebP ~540 px, ≤150 KB per berkas, di `docs/superpowers/evidence/detail-full-cover/`. Jangan pernah PNG.
- [ ] **Step 4: Commit** (`refactor: remove the old collection and artist header cards` dan `docs: add detail full cover screenshots`), push cabang `feat/detail-full-cover`, lalu buka PR ke `main`.
  - Isi PR: ringkasan, tangkapan layar, uji, dan rencana uji perangkat.
  - Jangan merge.
