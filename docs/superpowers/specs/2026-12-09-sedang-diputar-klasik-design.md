# Sedang diputar klasik: disegarkan dengan kaca

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan
Bergantung pada:
- `2026-12-09-fondasi-liquid-glass-design.md`, untuk komponen kaca, `GlassStyle`, dan mode padat;
- `2026-12-09-beranda-piringan-design.md`, untuk `NowPlayingTargetState`.

## Maksud

Sedang diputar adalah layar yang paling lama dilihat pengguna. Tampilan klasiknya sekarang sudah lengkap (sampul, judul, suka, menu, lirik aktif, bilah posisi, kontrol, dan empat tombol bawah), tetapi gayanya belum ikut bahasa kaca yang baru. Pengguna memilih **mockup A, "Klasik disegarkan"**: susunan yang sudah dikenal tetap, hanya gayanya diperbarui.

Mockup ada di `.superpowers/brainstorm/456-1796822880/content/sedang-diputar.html`, pilihan A.

## Sasaran

**Susunan tetap seperti sekarang:**

1. kepala (tutup, "diputar dari", tema);
2. sampul besar;
3. judul dan artis, dengan tombol suka dan ⋯;
4. baris lirik aktif;
5. bilah posisi dengan waktu;
6. sebelumnya, putar, berikutnya;
7. empat tombol bawah.

**Perubahan gaya:**

- **Kepala:**
  - tombol tutup (panah ke bawah) dan tombol tema menjadi kaca bulat 40 dp;
  - di tengahnya label kecil **"DIPUTAR DARI"** dan nama sumbernya, seperti sekarang.
- **Suka dan ⋯** di samping judul menjadi kaca bulat 36 dp.
- **Tombol putar dan jeda** menjadi **lensa kaca** besar (68 dp, `GlassKind.Lens`) dengan ikon putih. Tombol sebelumnya dan berikutnya tetap ikon putih tanpa latar.
- **Empat tombol bawah** (Lirik, Pengatur tidur, Audio Lab, Antrean) disatukan dalam **satu kapsul kaca** setinggi 52 dp selebar konten.
  - Tombol pengatur tidur tetap menandai keadaan aktif seperti sekarang (ikon berwarna dan label aksesibilitas). Tidak ada tampilan sisa waktu baru. *(Keputusan Claude.)*
  - Ikon aktif memakai warna sampul (`primary`), seperti sekarang.
- **Kaca di Sedang diputar benar-benar membiaskan.**
  - Sedang diputar mendapat `LiquidState` lokal sendiri. Sumbernya adalah latar, sampul, dan teks.
  - Tombol-tombol di atas menjadi kaca yang membiaskan sumber itu.
  - **Sheet modal** yang dibuka dari Sedang diputar (Pengatur tidur, menu ⋯, pemilih tema) **tetap padat**, sesuai fondasi. Mereka tidak boleh menemukan `LiquidState` lokal ini.
  - **Tampilan Lirik dan Antrean** bukan sheet modal. Ia menggantikan isi utama di atas latar yang sama.
    - Tombol bulat di kepalanya (sinkron, setelan, tutup) menjadi kaca yang membiaskan, sama seperti tombol lain.
    - **Baris antrean** tetap tembus pandang seperti sekarang: isi putih 12% langsung di atas latar, tanpa biasan dan tanpa salinan latar. Tampilannya sama seperti sekarang, tetapi lebih ringan. *(Keputusan Claude: menghindari daftar kaca yang digulir, yang berat.)*
  - Saat "Kurangi transparansi" aktif, atau di Android 12 ke bawah, semua kaca memakai mode padat atau cadangan dari fondasi.
- **Tombol di tampilan penuh vinyl** juga menjadi kaca yang sama, karena vinyl memakai komponen yang sama dengan klasik (`NowPlayingControls`, `PlayerTrack`, `SleepTimerButton`): tutup, tema, sinkron lirik, setelan lirik, pengatur tidur, antrean, suka, ⋯, dan **lensa tombol putar**. Susunan vinyl tidak berubah. *(Keputusan Claude: pengguna menyetujui "hanya tombolnya ikut menjadi kaca", dan satu gaya untuk dua tampilan menghindari percabangan.)*
- **Di vinyl, piringan yang berputar bukan sumber biasan.** Sumbernya hanya latar dan teks, agar kaca tidak digambar ulang setiap frame selama lagu diputar. *(Keputusan Claude.)*
- **Latar** tetap seperti sekarang: gradien dari warna sampul (`playerBackdropFromCover`). Warna sampul tidak berubah.

**Bilah posisi gaya iOS:**

- **Saat diam:** tebal 4 dp, isi putih di atas putih 22%, sudut bulat, tanpa ibu jari.
- **Saat disentuh atau digeser:**
  - bilah menebal ke 10 dp;
  - isinya menjadi putih penuh dan latar bilahnya putih 30%;
  - animasinya spring singkat;
  - saat dilepas, bilah kembali ke 4 dp.
- **Ketuk di mana saja** pada bilah melompat ke posisi itu.
- **Geser:** posisi mengikuti jari secara langsung. Waktu kiri (posisi) dan kanan (sisa, "-1:26") ikut berubah selama digeser.
  - Lagu **baru dipindah saat jari diangkat** (`seekTo` sekali), sehingga suara tidak tersendat selama digeser. Ini sama seperti sekarang.
- **Waktu:** posisi di kiri dan sisa waktu di kanan, putih 60%. Saat digeser, keduanya menjadi putih penuh.
- **Durasi tidak diketahui:** bilah tampil kosong dan tidak bisa digeser. Hanya posisi yang tampil.
- **Area sentuh** setinggi 48 dp, dan tetap mengecualikan gestur sistem (`excludeSystemGestures`) seperti sekarang.
- **Aksesibilitas tetap setara dengan `Slider` sekarang:**
  - `progressBarRangeInfo`;
  - aksi `setProgress`;
  - `contentDescription` dan `stateDescription` memakai teks yang sama dengan sekarang;
  - TalkBack dan VoiceOver bisa menggeser dalam langkah 5 detik.
- Bilah yang sama dipakai di tampilan penuh vinyl, bila vinyl memakai `NowPlayingPosition`.

## Bukan sasaran

- **Mengubah susunan,** isi menu ⋯, isi sheet, atau perilaku lirik.
- **Mengubah tampilan penuh vinyl,** selain tombol kaca dan bilah posisi yang sama.
- **Mengubah latar dari warna sampul** atau warna `primary` di Sedang diputar.
- **Gestur baru** seperti geser sampul untuk ganti lagu.
- **Mengubah `PlaybackController`.** Cukup memakai `seekTo`, `pause`, `resume`, `previous`, dan `next` yang ada.

## Anti-sasaran

- **Suara tersendat atau berulang** saat bilah digeser.
- **Bilah melompat balik sesaat** setelah dilepas, sebelum posisi baru datang dari pemutar.
- **Sheet dari Sedang diputar tampil sebagai kaca** dengan biasan yang salah.
- **Pembaca layar tidak bisa lagi menggeser posisi.**
- **Sedang diputar lebih tersendat** dari sekarang saat dibuka atau ditarik.
- **Animasi terbang dari Beranda rusak** karena sampul klasik tidak lagi melaporkan posisinya.

## Batasan

- Bergantung pada fondasi (`GlassIconButton`, `GlassPanel`, `GlassKind`, mode padat) dan pada proyek Beranda (`NowPlayingTargetState`, `LocalNowPlayingTarget`). Proyek ini dimulai setelah keduanya tersedia di branch dasarnya.
- **`Cover` klasik harus tetap memanggil `reportTarget`** dan tetap tersembunyi saat terbang aktif, seperti ditetapkan proyek Beranda.
- Animasi mengikuti `LocalSenadaLook`. Saat animasi mati, bilah berganti tebal tanpa animasi.
- Aturan proyek: berkas di bawah 800 baris, fungsi di bawah 50 baris, dan tes untuk logika baru. Teks baru dalam EN dan ID.

## Keadaan sekarang yang disentuh

- **`app/nowplaying/NowPlayingControls.kt`:**
  - `PlayerGlassStyle`, `playerGlass()`, `PlayerGlassButton`;
  - `NowPlayingControls` dan `TransportButton`;
  - `NowPlayingPosition`, yang memakai Material `Slider` tanpa ibu jari, dengan `scrubState`, `seekTo` saat dilepas, dan semantik aksesibilitas;
  - `NowPlayingProgressBar`.
- **`app/nowplaying/NowPlayingScreen.kt`:** `PlayerMainContent`, `PlayerHeader`, `PlayerTrack`, dan `Cover`.
- **`app/nowplaying/VinylNowPlaying.kt`:** 5 pemakaian `PlayerGlassButton`.
- **`app/nowplaying/SleepTimerButton.kt`.**
- **`app/nowplaying/NowPlayingSheets.kt`:** 4 pemakaian `playerGlass`: tiga tombol di kepala tampilan Lirik/Antrean (menjadi kaca) dan latar setiap baris antrean (menjadi isi putih 12% tanpa salinan latar).
- **`app/nowplaying/NowPlayingBackdrop.kt`:** `playerGlassBackdrop()`, teknik kaca lama yang menyalin latar. Ia tidak dipakai lagi setelah tombol pindah ke kaca fondasi.

## Pendekatan

Untuk bilah posisi, tiga cara dipertimbangkan:

1. **Bilah buatan sendiri (dipilih pengguna).**
   - Digambar sendiri, dengan `pointerInput` untuk ketuk dan geser.
   - Tebalnya dianimasikan, dan `seekTo` dipanggil saat dilepas.
   - Hitungan "posisi jari ke detik" dibuat sebagai fungsi murni dan dites.
   - Semantik aksesibilitas ditambahkan sendiri agar setara dengan `Slider`.
2. **Material `Slider` yang digambar ulang.** Ditolak, karena area sentuh dan tebal trek sulit dianimasikan dengan halus, dan mudah rusak saat Compose diperbarui.
3. **`GlassSlider` dari fondasi.** Ditolak, karena dibuat untuk pengaturan dan punya ibu jari kaca, sedangkan pengguna ingin tanpa ibu jari.

## Desain

### Bilah posisi

- **Fungsi murni (misalnya di `PositionBarMath.kt`):**
  - `fun scrubFraction(x: Float, width: Float): Float`: dijepit ke 0..1, dan 0 bila `width <= 0`.
  - `fun scrubPositionMs(fraction: Float, durationMs: Long): Long`.
  - `fun remainingLabelMs(positionMs: Long, durationMs: Long): Long`: tidak pernah negatif.
  - `fun shownFraction(scrub: Float?, positionMs: Long, durationMs: Long?): Float`: nilai geser bila ada; bila tidak, posisi dibagi durasi; 0 bila durasi tidak diketahui.
  - `fun accessibilityStepMs(durationMs: Long): Long`: 5 detik.
- **Komposabel `PositionBar`:**
  - `pointerInput` menangani ketuk (`detectTapGestures`) dan geser (`detectHorizontalDragGestures`).
  - Selama disentuh, `scrub` berisi nilai 0..1. Saat dilepas, `seekTo` dipanggil sekali.
  - **Agar bilah tidak melompat balik**, `scrub` tetap dipakai sampai posisi dari pemutar berada dalam 1,5 detik dari tujuan, atau sampai 800 ms lewat, mana yang lebih dulu. Aturan ini juga fungsi murni: `fun holdScrub(target: Long, reported: Long, elapsedMs: Long): Boolean`.
- **Tebal bilah** dianimasikan dari 4 dp ke 10 dp dengan `spring` (`dampingRatio` 0.7, `StiffnessMediumLow`), mengikuti skala animasi.

### Kaca di Sedang diputar

- `NowPlayingScreen` membuat `rememberLiquidState()` lokal. Latar, sampul, dan teks diberi `liquefiable`.
- **Isi utama** (bukan sheet) dibungkus `CompositionLocalProvider(LocalLiquidState provides lokal)`.
- **Sheet** dirender di luar pembungkus itu, sehingga tetap memakai `LocalLiquidState = null` dan tampil padat seperti yang ditetapkan fondasi.
- `PlayerGlassButton` diganti `GlassIconButton`. Kapsul bawah memakai `GlassPanel` dengan bentuk kapsul. Tombol putar memakai `GlassIconButton` dengan `GlassKind.Lens`.
  - Bila fondasi belum punya parameter jenis kaca di `GlassIconButton`, tambahkan parameter `kind` di sana, tanpa mengubah perilaku pemakai lain.
- Tampilan Lirik/Antrean berada **di dalam** pembungkus `LiquidState` lokal, sehingga tombol kepalanya membiaskan. Baris antrean memakai isi putih 12% biasa.
- Setelah semua pemakaian pindah, `playerGlass`, `PlayerGlassStyle`, dan `playerGlassBackdrop` dihapus bila tidak dipakai lagi.

### Ukuran

- Ukuran mengikuti mockup A pada lebar 360 dp. Semuanya dikalikan `scale` yang sudah ada di `PlayerMainContent`.
- Area sentuh setiap tombol minimal 48 dp.

## Tes dan verifikasi

**Tes unit:**

- `scrubFraction`: tepi kiri, tengah, dan tepi kanan; nilai di luar bilah dijepit; lebar 0.
- `scrubPositionMs`: 0.5 dari 220.000 ms menghasilkan 110.000.
- `remainingLabelMs` tidak negatif.
- `shownFraction`:
  - memakai nilai geser bila ada;
  - memakai posisi dibagi durasi bila tidak;
  - durasi null menghasilkan 0.
- `holdScrub`:
  - tetap selama posisi dari pemutar belum dekat;
  - lepas setelah dalam 1,5 detik dari tujuan;
  - lepas setelah 800 ms.
- `accessibilityStepMs` bernilai 5.000.

**Verifikasi di emulator:**

- Geser bilah: menebal, waktu ikut berubah, dan suara tidak tersendat. Lepas: lagu pindah sekali dan bilah tidak melompat balik.
- Ketuk di tengah bilah: lagu melompat ke tengah.
- TalkBack bisa menggeser posisi.
- Tombol-tombol membiaskan sampul dan latar. Sheet Antrean dan Pengatur tidur tetap padat.
- "Kurangi transparansi" membuat semua kaca padat.
- Tampilan penuh vinyl memakai tombol kaca yang sama.
- Terbang dari Beranda ke tampilan klasik masih berjalan.

**Kinerja:** ukur `dumpsys gfxinfo` di tiga keadaan, dibanding sebelum proyek ini. Persentil ke-90 tidak boleh lebih buruk dari 10%.
- Membuka dan menarik panel klasik.
- Tampilan vinyl selama 10 detik saat lagu diputar.
- Menggulir daftar antrean.

## Risiko

- **Tujuh lebih elemen kaca** di satu layar menambah beban GPU. Bila melewati batas kinerja, turunkan dulu kaca kecil (suka, ⋯) ke mode padat, lalu ukur lagi. Lensa tombol putar dan kapsul bawah dipertahankan.
- **Sumber biasan yang sedang bergerak** (lirik aktif yang berganti, latar yang berganti warna) memaksa kaca digambar ulang. Ini dapat diterima karena hanya terjadi saat isi berubah.

## Diserahkan ke pembangun

- Nama berkas, dan pembagian `NowPlayingControls.kt` bila terlalu besar.
- Ikon tombol tutup, selama panah ke bawah.
- Detail tampilan sisa waktu di tombol pengatur tidur, selama kapsul tidak berubah ukuran.
- Jarak kecil yang tidak disebut, mengikuti mockup A.
