# Fondasi Liquid Glass

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan

## Maksud

Senada akan dirombak ulang supaya punya karakter sendiri: modern, gelap, dengan kaca bergaya Liquid Glass Apple. Perombakan dibagi menjadi beberapa proyek:

1. **Fondasi** (dokumen ini)
2. Beranda
3. Sedang diputar (tema klasik)
4. Library, Pencarian, Profil, dan halaman katalog
5. Pengaturan dan Audio Lab

Proyek 2 sampai 5 masing-masing membawa layout baru dan akan dirancang dengan mockup tersendiri.

Fondasi menyiapkan tiga hal yang dipakai semua proyek berikutnya:

- **Mesin kaca.** Kaca bening yang membiaskan isi di belakangnya, untuk Android dan iOS sekaligus.
- **Komponen kaca bersama.** Panel, tombol bulat, tab bar dengan lensa, sakelar, slider, dan sheet.
- **Tema baru.** Hanya gelap, dengan putih sebagai warna penanda.

Bagian aplikasi yang sudah melayang di atas isi langsung beralih ke kaca: dock, mini player, tombol cari, menu ⋯, dan sheet. Layout layar belum berubah. Tujuannya, setiap proyek layout nanti, termasuk yang dikerjakan beberapa agen secara paralel, cukup menyusun dari komponen yang sama sehingga tampilannya konsisten.

Arah tampilan sudah disetujui pengguna lewat mockup HTML dan percobaan di emulator (branch lokal `spike/liquid-glass-dock`, commit `8c75e96`, layar "Liquid Glass (uji)"):

- **Kaca bening seperti tetesan air, tanpa blur.**
- **Tepi seperti bevel kaca tebal.** Isi dari dalam ditarik ke tepi, lalu berbalik seperti cermin di pinggir paling luar.
- **Tengah sedikit diperbesar.**
- **Pelangi tipis hanya di pita tepi.**
- **Garis kilap tipis,** paling terang di sisi kiri atas.
- **Lensa di dock** bergeser antartab, memanjang saat bergerak, lalu kembali menjadi pil.

## Sasaran

- **Hanya tema gelap.** Mode terang dan pilihan "Ikuti sistem" dihapus dari aplikasi dan dari pengaturan.
- **Satu warna penanda: putih.** Pilihan warna aksen (13 warna) dan "Ikuti sampul" untuk aksen antarmuka dihapus. Warna di layar datang dari isi (sampul, foto), bukan dari antarmuka. Satu-satunya pengecualian adalah hati favorit, yang tetap merah muda (`Favorite`).
- **Mesin kaca `senada.liquid`:** salinan library Liquid (fletchmckee/liquid 1.1.0, Apache-2.0) dengan shader milik Senada, diambil dari branch percobaan. Haze dihapus dari proyek.
- **Komponen kaca bersama** di paket `senada.app.glass`, lihat bagian Desain.
- **Bagian yang langsung beralih ke kaca:**
  - dock adaptif #127 (bar tab dengan lensa dan tombol cari);
  - mini player;
  - pil di kartu hero Beranda;
  - semua sakelar (lewat `SenadaSwitch`);
  - slider horizontal Audio Lab (`AudioLabHorizontalSlider`: crossfade, preamp, Sound FX). Pita EQ vertikal hanya berganti warna menjadi putih, lihat bagian 3;
  - semua bottom sheet (menu ⋯, tema tampilan penuh, edit profil, offset lirik, pengaturan lirik, kartu lirik).
- **Android 12 ke bawah:** kaca tampil sebagai panel gelap semi-transparan dengan garis tepi. Bentuk dan layout tetap sama, tanpa pembiasan.
- **Pengaturan "Efek kaca"** diganti menjadi **"Kurangi transparansi"**. Bila aktif, semua kaca menjadi panel padat gelap dengan garis tepi.

## Bukan sasaran

- **Layout baru untuk layar mana pun.** Itu proyek 2 sampai 5.
- **Mengganti font.** Plus Jakarta Sans dan JetBrains Mono tetap dipakai. Proyek layout boleh meninjaunya lagi.
- **Mengubah warna Sedang diputar yang diambil dari sampul** (`playerBackdropFromCover`, `LocalArtworkAccent`, `nowPlayingColorScheme`). Itu warna isi, bukan aksen antarmuka. Di dalam Sedang diputar, `primary` tetap warna sampul (baris lirik aktif, ikon aktif, dan sheet yang dibuka dari sana). Hanya cadangan teal saat tidak ada sampul yang diganti, lihat bagian 4. Sedang diputar dirancang ulang di proyek 3. *(Keputusan Claude: mengganti semuanya dengan putih membuat ikon aktif dan nonaktif sama-sama putih, sehingga butuh tanda aktif baru di layar yang memang akan dirombak.)*
- **Mengubah bilah progres Sedang diputar** (`NowPlayingControls`, `Slider` tanpa ibu jari). Bilah ini dibiarkan sampai proyek 3.
- **Menambah label teks di tab dock.** Dock tetap hanya ikon, dengan avatar untuk Profil, seperti sekarang. Spike memakai label hanya untuk percobaan. *(Keputusan Claude: label mengubah tinggi dan layout dock, padahal fondasi tidak mengubah layout.)*
- **Mengubah gaya tampilan penuh vinyl.**
- **Tab bar asli SwiftUI di iOS 26.** Mungkin jadi tambahan khusus iOS nanti.
- **Mengubah warna kartu lirik** (`LyricCardSheet`). Warnanya juga warna isi.
- **Menyamakan perilaku pemutaran, navigasi, atau gerakan dock (menyusut saat menggulir).** Fondasi hanya mengganti tampilannya.

## Anti-sasaran

Hal-hal ini berarti gagal meski fiturnya berjalan:

- Pengguna kehilangan setelannya setelah pembaruan. Contohnya crossfade, lirik, bahasa, radius sampul, atau tema tampilan penuh kembali ke bawaan karena data tampilan lama tidak terbaca.
- Teks atau ikon di atas kaca tidak terbaca di atas sampul yang terang atau ramai.
- Menggulir Beranda atau Library terasa lebih tersendat dibanding sekarang.
- Kaca terlihat seperti blur buram biasa. Pengguna menolak blur dan meminta kaca bening seperti tetesan air.
- Tampilan kaca berbeda antarkomponen (rim, pelangi, atau pembiasan yang berbeda) karena tiap komponen menyetel nilainya sendiri-sendiri.
- Ada layar yang masih memakai warna aksen lama (teal) atau tampil terang.
- Aplikasi crash atau layar kosong di Android 12 ke bawah atau di iOS.

## Batasan

- Kotlin 2.2.21, Compose Multiplatform 1.9.3, minSdk 26, targetSdk 35. `senada.liquid` disalin dari Liquid **1.1.0**, karena 1.1.1 memaksa Kotlin 2.3 dan Compose 1.10.
- **Pembiasan berjalan di Android 13+ (API 33)** lewat AGSL `RuntimeShader`, dan di iOS lewat Skia `RuntimeEffect`. Android 12 ke bawah memakai `LiquidBackupElement` dari library.
- **Lisensi Apache-2.0:**
  - kepala hak cipta asli di setiap berkas tetap ada;
  - `LICENSE-liquid.txt` ikut disertakan;
  - `README.md` di `senada.liquid` mencatat perubahan Senada;
  - berkas yang diubah diberi baris "Modified for Senada".
- **Teks antarmuka berbahasa Indonesia dan Inggris** lewat `appString`. Label baru seperti "Kurangi transparansi" ditambahkan dalam dua bahasa.
- **Aturan proyek:** berkas di bawah 800 baris, fungsi di bawah 50 baris, tes untuk logika baru, dan cakupan 80% untuk kode logika baru.

## Keadaan sekarang yang disentuh

- **`app/shell/GlassSurface.kt`:** `GlassSurface` memakai Haze (blur 18 dp plus lapisan warna 72%). `LocalGlassState` diisi oleh `AppShell` (`hazeSource` pada isi tab). Ada `expect val glassBlurInputScale` beserta actual-nya.
- **Pemakai `GlassSurface`:**
  - `FloatingNavBar.kt` (bar tab dan tombol cari);
  - `MiniPlayer.kt`;
  - `tabs/HomeHeroCard.kt` (pil).
- **`app/shell/AdaptiveBottomDock.kt`:** dock adaptif #127. Ia menyusut saat menggulir (`DockScrollState`), dan mini player bisa tampil sebaris dengannya.
- **`app/theme/SenadaTokens.kt`:**
  - `SenadaPalette` (gelap dan terang), dengan `AccentDark` teal `#67CDB1`;
  - `senadaColorScheme(dark, accent)`;
  - tipografi Jakarta.
- **`app/theme/SenadaLook.kt`:** `SenadaLook.glass` dan durasi animasi.
- **`app/AppearanceStore.kt`:**
  - `Appearance.mode: ThemeMode` dan `Appearance.accent: AccentChoice` (bawaan `FollowCover`);
  - `Appearance.glass`;
  - JSON tersimpan dengan kunci `mode`, `accent`/`followCover`, `version`, dan seterusnya.
  - **Pembacaan sekarang memanggil `getValue("mode")`.** Bila kunci itu hilang, pembacaan melempar galat dan semua setelan kembali ke bawaan.
- **`app/Theme.kt`:** `AppearancePreferences.selectMode`, `selectAccent`, `setFollowCover`, dan `setGlass`.
- **Tampilan pengaturan:** `app/AppearanceViews.kt` dan `app/AccentPicker.kt`.
- **`app/theme/AccentChoice.kt`**, serta tesnya `AccentChoiceTest`, `AppearanceTest`, `SenadaSwitchTest`, dan `CollectionHeaderTest`.
- **`app/SenadaSwitch.kt`:** sakelar bersama.
- **Slider:**
  - `AutoplaySettings.kt` (crossfade);
  - `audiolab/AudioLabComponents.kt`, `EqualizerScreen.kt` (3), `SoundFxScreen.kt`;
  - `nowplaying/NowPlayingControls.kt` (progres).
- **`ModalBottomSheet`:**
  - `OverflowActionSheet.kt`;
  - `nowplaying/FullViewThemePicker.kt`;
  - `tabs/EditProfileSheet.kt`;
  - `lyrics/LyricsOffsetSheet.kt`;
  - `lyrics/LyricsSettings.kt`;
  - `share/LyricCardSheet.kt`.
- **`build.gradle.kts`:** dependensi `libs.haze`.

## Pendekatan

Tiga cara dipertimbangkan:

1. **Mengganti mesin di bawah `GlassSurface` saja.** Haze diganti `senada.liquid` di dalam `GlassSurface` dan `AppShell`, lalu mode terang dan aksen dihapus. Perubahannya paling kecil. Kekurangannya, komponennya tetap hanya satu persegi: tidak ada lensa, sakelar, slider, atau sheet kaca. Setiap proyek layout harus membuat komponennya sendiri, dan bila dikerjakan beberapa agen paralel hasilnya hampir pasti tidak seragam.
2. **Sistem desain kaca kecil di depan (dipilih pengguna).** Sumber kaca bersama di shell, komponen kaca bersama, token tema baru, lalu bagian yang melayang dipindahkan ke komponen itu. Langkah pertamanya lebih besar, tetapi semua proyek layout berikutnya menyusun dari komponen yang sama.
3. **Tema dulu, kaca belakangan.** Ditolak, karena kaca adalah inti identitas baru, dan proyek layout akan membuat kacanya masing-masing.

Pengguna memilih **pendekatan 2**.

## Desain

### 1. Mesin kaca `senada.liquid`

**Sumber.** Ambil dari branch lokal `spike/liquid-glass-dock` (commit `8c75e96`):

- `composeApp/src/commonMain/kotlin/senada/liquid/**` (termasuk `LICENSE-liquid.txt` dan `README.md`);
- `composeApp/src/androidMain/kotlin/senada/liquid/internal/*.android.kt`;
- `composeApp/src/iosMain/kotlin/senada/liquid/internal/LiquidElement.ios.kt`.

Berkas `senada/spike/**` dan perubahan `AndroidManifest.xml` dari branch itu **tidak** ikut. Layar uji tidak masuk produk.

**Arti parameter `LiquidScope` di shader Senada:**

| Parameter | Arti | Bawaan |
|---|---|---|
| `refraction` | lebar bevel, sebagai pecahan sisi terpendek | 0.22 |
| `curve` | kekuatan pembiasan di bevel | 0.5 |
| `dispersion` | beda pembiasan per kanal warna (pelangi tepi) | 0.1 |
| `edge` | terang garis kilap | 0.55 |
| `tint` | lapisan warna di atas kaca | tidak ada |
| `frost` | blur | 0 (tidak dipakai) |

Pembesaran tengah tetap 0.05 di dalam shader.

**Pembaruan 2026-12-20 (warna seperti Apple Music):** kaca bening tanpa blur terasa terlalu jernih. Sekarang semua panel memakai `frost` 2 dp, saturasi 1.6, `tint` hitam 12%, dan bevel panel diperlebar menjadi `refraction` 0.26. Hasilnya, warna dari belakang memenuhi kaca, sedangkan tulisan di belakangnya tetap terlihat terbias. Nilainya tercatat di `GlassStyle`.

**Hal yang wajib dibetulkan dari salinan:**

- **`edge` di Android 12 ke bawah.** `LiquidBackupElement` menafsirkan `edge` sebagai lebar garis, sedangkan di shader Senada `edge` adalah kecerahan. Pastikan garis tepi di cadangan tetap tipis (sekitar 1 dp) dan tidak menebal dengan nilai 0.55.
- **Komentar dan dokumen** di `LiquidScope` sudah diperbarui di spike. Pertahankan.

### 2. Sumber kaca bersama

- `LocalLiquidState`: `staticCompositionLocalOf<LiquidState?>`, diisi `AppShell` dari `rememberLiquidState()`. Ia menggantikan `LocalGlassState`.
- **Isi tab** (yang sekarang memakai `hazeSource`) diberi `Modifier.liquefiable(state)`.
- **Bar tab dock** diberi `liquefiable(state)` lalu `liquid(state)`, sehingga lensa di atasnya ikut membiaskan kaca bar dan ikonnya. Urutan ini sudah terbukti di spike.
- **Komponen yang tidak menemukan `LocalLiquidState`** (misalnya di dalam sheet atau di preview) jatuh ke panel padat (lihat bagian 5), bukan crash.

### 3. Komponen di `senada.app.glass`

Semua komponen mengambil nilai kaca dari satu objek **`GlassStyle`**. Tidak ada angka kaca yang disetel di tempat pemakaian. Semua komponen memakai ikon dan teks putih.

**Ragam kaca** (enum `GlassKind`):

| Ragam | Untuk | `refraction` | `curve` | `dispersion` | `edge` |
|---|---|---|---|---|---|
| `Panel` | panel, bar, tombol | 0.2 | 0.5 | 0.1 | 0.55 |
| `Lens` | lensa tab, ibu jari sakelar/slider saat ditekan | 0.22 | 0.6 | 0.12 | 0.7 |
| `Sheet` | sheet | 0.12 | 0.45 | 0.08 | 0.55 |

`Sheet` juga diberi `tint` hitam 60%.

**Keterbacaan.** Teks dan ikon di atas kaca `Panel` atau `Lens` diberi bayangan halus (hitam 35%, blur 6 dp, tanpa geser) lewat `LocalContentShadow` atau gaya teks bersama. Tujuannya agar tetap terbaca di atas sampul terang tanpa menggelapkan kacanya. *(Keputusan Claude: pengguna menolak blur, dan ini cara paling ringan menjaga keterbacaan.)*

**Komponen:**

- **`GlassPanel(shape, kind = GlassKind.Panel, modifier, content)`.** Pengganti `GlassSurface`. Garis tepi dan kilap datang dari shader, sehingga `border` 1 dp yang lama dihapus, kecuali di mode padat.
- **`GlassIconButton(onClick, size = 64.dp, contentDescription, content)`.** Lingkaran kaca. Saat ditekan, ia membesar ke 1.06 dengan pegas (`dampingRatio` 0.6), lalu kembali saat dilepas. Target sentuh minimal 48 dp.
- **`GlassTabBar(tabs, selected, onSelect, modifier)`.** Bar pil kaca dengan lensa.
  - **Lensa:** lebar 90 dp. Tingginya tinggi bar ditambah 6 dp, berpusat vertikal.
  - **Gerak lensa:** `Animatable` dengan `spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)`.
  - **Peregangan:** `stretch = min(0.28, |kecepatan| / 2600 dp/s)`. Lebar menjadi `× (1 + stretch)`, tinggi menjadi `× (1 − stretch × 0.25)`.
  - **Batas posisi:** pusat lensa dijepit sehingga tepinya paling jauh 3 dp di luar bar.
  - **Tab aktif:** ikon putih penuh. Tab lain putih 60%. Tidak ada label teks, dan avatar Profil tetap seperti sekarang.
  - **Saat dock menyusut** menjadi satu lingkaran (`AdaptiveBottomDock`), lensa memudar hilang selama animasi menyusut dan muncul lagi saat dock melebar. Lingkaran yang menyusut tetap `GlassPanel`. *(Keputusan Claude.)*
  - **Saat Pencarian aktif,** lensa memudar hilang dari bar tab. Tombol cari menjadi kaca ragam `Lens` dengan ikon putih penuh sebagai tanda terpilih. `selected` di `GlassTabBar` boleh `null`. *(Keputusan Claude.)*
  - Rumus peregangan dan penjepitan ditulis sebagai fungsi murni yang dites, lihat bagian Tes.
- **`GlassSwitch(checked, onCheckedChange, enabled)`.** Sakelar gaya iOS 26.
  - **Jalur:** putih saat aktif, putih 16% saat mati.
  - **Ibu jari:** lingkaran putih saat mati, dan gelap (`#0B0C0E`) saat aktif supaya tetap terlihat di atas jalur putih. *(Keputusan Claude.)* Saat ditekan atau diseret, ia berubah menjadi lensa kaca (`GlassKind.Lens`, sedikit lebih lebar) yang membiaskan jalur di bawahnya, lalu kembali putih saat dilepas.
  - `SenadaSwitch` memanggil komponen ini, sehingga semua sakelar ikut berubah.
- **`GlassSlider`.** Menggantikan tampilan `AudioLabHorizontalSlider` dan memakai API yang sama dengan komponen itu (`step`, `contentDescription`, `stateDescription`), sehingga crossfade, preamp, dan Sound FX ikut berubah.
  - **Jalur:** isi putih di atas putih 20%.
  - **Ibu jari:** pil putih kecil, yang berubah menjadi lensa kaca saat diseret.
  - **Pita EQ vertikal** (`VerticalBandSlider`) hanya berganti warna menjadi putih, tanpa lensa. *(Keputusan Claude: sepuluh lensa di satu layar mahal, dan Audio Lab dirancang ulang di proyek 5.)*
  - Bilah progres Sedang diputar tidak disentuh (lihat Bukan sasaran).
- **`GlassSheet(onDismissRequest, content)`.** Pembungkus `ModalBottomSheet`:
  - wadahnya `GlassPanel` dengan ragam `Sheet`;
  - sudut atas 32 dp;
  - pegangan putih 40%.
  - Keenam sheet diganti dengan komponen ini.
  - **Sumber biasan sheet** adalah isi tab (sumber bersama). Bila sheet dibuka saat Sedang diputar terbuka, isi tab tidak terlihat di belakangnya, sehingga biasannya akan salah. Dalam keadaan itu `GlassSheet` memakai mode padat dengan `tint` (`#1D1F23` 92%), tanpa shader. Sedang diputar menjadi sumber kaca di proyek 3. *(Keputusan Claude.)*
  - Bila sheet tidak bisa membiaskan isi di belakangnya (lihat Risiko), ia memakai mode padat dengan `tint`. Layar tidak boleh kosong atau transparan polos.

### 4. Tema dan token

**Warna:**

- `SenadaPalette` hanya menyisakan warna gelap. Warna `Light*` dan `AccentLight` dihapus.
- `senadaColorScheme(accent: Color? = null)`. Tanpa `accent` (seluruh aplikasi), skemanya:
  - `primary` putih, `onPrimary` hitam;
  - `secondary` dan `tertiary` putih 70%;
  - latar, permukaan, dan teks tetap seperti warna gelap sekarang;
  - `Favorite` tetap `#FF5A6E`.
  - Dengan `accent` (hanya `nowPlayingColorScheme` di Sedang diputar), `primary` adalah warna sampul seperti sekarang. Saat tidak ada sampul, cadangannya putih, bukan teal. Ikon aktif di Sedang diputar yang warnanya sama dengan ikon nonaktif saat cadangan putih ini dipakai diberi lingkaran putih 20% di belakangnya sebagai tanda aktif.
- `AccentDark` teal tidak dipakai lagi di mana pun. Cari semua pemakai `colorScheme.primary` yang bergantung pada aksen, lalu pastikan tampilannya masuk akal dengan putih. Contohnya teks putih di atas tombol `primary` harus menjadi hitam.

**Token kaca.** `GlassStyle` (bagian 3) berada di `senada.app.glass` dan menjadi satu-satunya tempat angka kaca.

### 5. Kurangi transparansi dan cadangan

- `Appearance.glass` tetap disimpan dengan kunci yang sama. Di antarmuka, setelannya tampil sebagai **"Kurangi transparansi"**, dengan nilai terbalik (aktif berarti `glass = false`).
- **Mode padat:** panel `#1D1F23` (`DarkSurfaceHigh`) dengan garis tepi putih 8% dan tanpa shader. Mode padat dipakai saat:
  - "Kurangi transparansi" aktif;
  - `LocalLiquidState` tidak ada.
- **Android 12 ke bawah** memakai cadangan bawaan library (`LiquidBackupElement`: panel bening dengan garis tepi), ditambah `tint` gelap yang nilainya disimpan di `GlassStyle`, sehingga tampil sebagai panel gelap semi-transparan. Pengecualiannya bila "Kurangi transparansi" aktif.
- **Pil kartu hero Beranda** berada di dalam isi tab, yang merupakan sumber bersama, sehingga sumber itu tersaring untuk pil ini. Kartu hero diberi `LiquidState` lokal sendiri (gambar hero sebagai `liquefiable`), seperti Haze sekarang.

### 6. Menghapus mode terang dan aksen

**Model data:**

- `Appearance.mode`, `ThemeMode`, `Appearance.accent`, `AccentChoice`, dan `AccentPicker` dihapus, beserta `AppearancePreferences.selectMode`, `selectAccent`, dan `setFollowCover`.
- Bagian pengaturan Tampilan untuk mode dan aksen juga dihapus.

**Penyimpanan:**

- `AppearanceStore` tidak lagi menulis `mode`, `accent`, atau `followCover`.
- Pembacaan harus **menerima JSON lama** (dengan kunci itu, diabaikan) dan **JSON baru** (tanpa kunci itu). Semua setelan lain tetap terbaca.
- `getValue("mode")` diganti dengan pembacaan opsional.
- **Nilai `version` dinaikkan.** Bila logika versi lama hanya dipakai untuk aksen, sederhanakan.

**Dibiarkan:** `LocalArtworkAccent`, `loadArtworkAccent`, dan `ArtworkAccentCache` tetap ada, karena dipakai latar Sedang diputar, kartu hero Beranda, dan kartu lirik sebagai warna isi.

**Tes lama:**

- tes yang menguji mode terang atau aksen (`AccentChoiceTest` dan bagian `AppearanceTest`) dihapus atau ditulis ulang;
- tes yang hanya memakai `ThemeMode` sebagai data (`AppLanguageTest`, `VinylTest`, `SenadaSwitchTest`, `CollectionHeaderTest`) disesuaikan.

### 7. Memindahkan bagian yang melayang

- **`FloatingNavBar`:** bar tab memakai `GlassTabBar`, tombol cari memakai `GlassIconButton`.
- **`MiniPlayer`:** memakai `GlassPanel(CircleShape)`.
- **`HomeHeroCard`:** pilnya memakai `GlassPanel`.
- `GlassSurface`, `LocalGlassState`, `glassBlurInputScale` beserta actual-nya, dan dependensi `libs.haze` dihapus.

## Tes dan verifikasi

**Tes unit (commonTest):**

- `AppearanceStore`:
  - membaca JSON lama lengkap dengan `mode` dan `accent`: semua setelan lain utuh;
  - membaca JSON baru tanpa kunci itu;
  - menulis tidak menyertakan `mode`, `accent`, atau `followCover`;
  - JSON rusak tetap kembali ke bawaan seperti sekarang.
- **Geometri lensa** (fungsi murni):
  - peregangan pada kecepatan 0, sedang, dan sangat tinggi (dijepit di 0.28);
  - penjepitan pusat lensa di tab pertama dan terakhir;
  - lensa tidak tampil (opasitas 0) saat dock menyusut atau saat `selected` bernilai `null` (Pencarian aktif).
- **`GlassStyle`:** setiap `GlassKind` menghasilkan nilai yang ditulis di bagian 3.
- **Mode padat** dipilih saat "Kurangi transparansi" aktif atau `LocalLiquidState` tidak ada.

**Verifikasi manual di emulator Android 14** (alat lokal sudah dicatat):

- Beranda digulir: dock dan mini player membiaskan sampul di belakangnya, dan lensa bergeser antartab.
- Semua sakelar dan slider horizontal di pengaturan dan Audio Lab berfungsi, dengan ibu jari menjadi lensa saat diseret. Pita EQ berwarna putih.
- Lensa dock memudar saat dock menyusut dan saat Pencarian aktif.
- Sheet yang dibuka dari Sedang diputar tampil padat, sedangkan sheet di atas tab tampil sebagai kaca.
- Keenam sheet terbuka dan terbaca.
- "Kurangi transparansi" mengubah semua kaca menjadi padat.
- Tidak ada warna teal yang tersisa.

**Kinerja.** Ukur `dumpsys gfxinfo` saat menggulir Beranda dengan dock dan mini player tampil, sebelum dan sesudah, di emulator yang sama. Sasarannya, persentil ke-90 waktu frame tidak lebih buruk dari 10% dibanding versi Haze sekarang. Angkanya dilaporkan di PR.

Bila sasaran itu meleset, turunkan bertahap dan ukur ulang setiap langkah:

1. Lensa hanya membiaskan saat bergerak, dan menjadi pil kaca biasa saat diam.
2. `dispersion` dimatikan untuk ragam `Panel`.

Bila masih meleset, PR tetap dibuka dengan angkanya, dan pengguna memutuskan saat merge. Tidak ada layar yang dibuat padat diam-diam. *(Keputusan Claude.)*

**iOS** dicek oleh CI di PR (kompilasi dan tes iOS). Uji di iPhone fisik dicatat sebagai butir terbuka. IPA dibuat hanya atas permintaan pengguna.

## Risiko

- **Sheet ada di jendela terpisah.** `ModalBottomSheet` digambar di jendela tersendiri. Library memakai `positionOnScreen()` agar dialog dan popup ikut terbiaskan, tetapi ini belum dicoba di spike. Bila gagal di Android atau iOS, `GlassSheet` memakai mode padat dengan `tint`, dan hal ini dilaporkan di PR.
- **Dua lapis kaca** (lensa di atas bar) menambah beban. Lihat urutan penurunan di bagian Kinerja.
- **Bagian iOS tidak bisa dikompilasi di Windows.** CI menjadi pemeriksa pertama.

## Diserahkan ke pembangun

- Nama berkas dan pembagian berkas di dalam `senada.app.glass`.
- Cara teknis bayangan teks, selama nilainya sesuai bagian 3.
- Bentuk animasi ibu jari sakelar dan slider saat berubah menjadi lensa, selama mengikuti pegas yang sama dengan lensa dock.
- Penyesuaian kecil pada nilai `GlassStyle` bila hasilnya di perangkat jelas lebih dekat ke spike yang disetujui. Perubahan harus disebut di PR.
