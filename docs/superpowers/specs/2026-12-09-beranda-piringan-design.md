# Beranda baru: Lanjutkan sebagai piringan

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan
Bergantung pada: `2026-12-09-fondasi-liquid-glass-design.md` (komponen kaca, tema gelap, putih sebagai penanda)

## Maksud

Saat membuka Senada, pengguna paling ingin **langsung melanjutkan lagu terakhir**. Beranda sekarang membuka dengan kartu hero untuk playlist terakhir, lalu deretan rak bergaya aplikasi musik pada umumnya. Lagu yang sebenarnya terakhir diputar hanya tampil kecil di mini player.

Beranda baru menjadikan lagu terakhir sebagai bagian paling besar di atas, dalam bentuk **piringan hitam yang keluar dari sampulnya**. Bentuk ini menyambung langsung ke tampilan penuh vinyl yang sudah menjadi ciri Senada. Saat piringan diketuk, ia terbang dan membesar menjadi tampilan penuh vinyl, sehingga Beranda dan pemutar terasa satu kesatuan.

Pengguna memilih bentuk ini (mockup B, "Piringan") dari tiga pilihan di `.superpowers/brainstorm/.../beranda-lanjutkan.html`.

## Sasaran

**Susunan Beranda dari atas ke bawah:**

1. **Lanjutkan** (bagian terbesar);
2. **Baru saja diputar**;
3. **Daily Mix**;
4. **Rak YouTube Music** seperti sekarang (Quick picks, daftar lagu, kartu, artis), beserta keadaan muat, galat, dan Hemat data.

**Lanjutkan:**

- **Sampul lagu terakhir sebagai sampul piringan.** Ukurannya 178 dp untuk lebar layar 360 dp, dengan sudut sesuai setelan radius sampul. Piringan hitam mengintip keluar ke kanan, sekitar 90% diameter sampul, dengan label tengah memakai warna sampul.
- **Piringan berputar pelan saat lagu diputar** (satu putaran per 1,8 detik, 33⅓ rpm) dan berhenti saat dijeda. Saat Reduce Motion atau kecepatan animasi "mati", piringan diam.
- **Latar bagian atas** adalah **gambar sampul yang dikaburkan** (cahaya berwarna-warni seperti di mockup B), memudar ke latar gelap. Ini satu-satunya blur di Beranda, karena ini latar dekoratif, bukan kaca. Karena `Modifier.blur` tidak bekerja di bawah Android 12, sampul dimuat sangat kecil lewat Coil (sekitar 12 px) lalu diperbesar dengan penyaringan bilinear, sehingga tampak kabur tanpa blur waktu nyata. Cara ini berjalan di minSdk 26. (Latar Sedang diputar sekarang tidak bisa dipakai ulang di sini, karena ia hanya gradien dari satu warna sampul.) *(Keputusan Claude: mengikuti mockup B yang dipilih.)*
- **Teks dan kontrol:**
  - label kecil **"LANJUTKAN"**;
  - judul besar;
  - baris kedua: artis, ditambah sumbernya ("dari Daily Mix 1") bila sumbernya diketahui;
  - bilah posisi dengan waktu sekarang dan durasi (2:14 / 3:40);
  - **tombol putar kaca** bulat (`GlassIconButton`, 60 dp). Tombol ini melanjutkan **dari detik yang sama, di antrean yang sama** (`QueueSnapshot` yang sudah dipulihkan), dan berubah menjadi tombol jeda saat lagu diputar.
- Bila lagu sedang diputar, bagian ini menjadi tampilan langsung: posisi berjalan, dan tombolnya menjeda.
- **Mengetuk sampul atau piringan membuka Sedang diputar:**
  - Bila tema tampilan penuhnya **vinyl**, piringan **terbang** dari Beranda ke posisi piringan di tampilan penuh vinyl sambil membesar, mengikuti `progress` panel Sedang diputar. Saat panel ditarik turun atau ditutup, piringan terbang kembali ke sampulnya.
  - Bila temanya **klasik**, sampul terbang dan membesar menjadi sampul di tampilan klasik dengan cara yang sama. *(Keputusan Claude: menghormati pilihan tema pengguna.)*
- **Pengguna baru** (antrean kosong) melihat kartu sambutan seperti `HomeHero.Welcome` sekarang, dengan tombol mencari lagu. Kartu ini memakai gaya baru: sampul kosong berbentuk piringan polos.
- **Bilah atas lama** (`HomeTopBar` di `HomeHeroCard`, berisi nama "Senada" dan avatar profil) dihapus, seperti mockup B. Profil tetap bisa dibuka dari dock. *(Keputusan Claude.)*
- **Layar lebar dan lanskap:** ukuran sampul piringan dibatasi paling besar 220 dp. Bila lebar konten 600 dp atau lebih, sampul dan teks (judul, bilah posisi, tombol putar) diletakkan berdampingan, dengan sampul di kiri. *(Keputusan Claude.)*

**Mini player** disembunyikan selama bagian Lanjutkan masih terlihat di layar (lebih dari 30% tingginya), karena isinya sama. Ia muncul lagi saat pengguna menggulir melewatinya atau berpindah tab.

**Baru saja diputar** tetap berisi yang sama seperti sekarang (`HomeSection.Recent`, termasuk kartu Favorit di depan), dengan gaya baru:

- kartu persegi 104 dp, sudut sesuai setelan;
- judul tebal 12 sp, keterangan putih 55%;
- tautan "Semua" di kanan judul rak membuka riwayat (halaman yang sama dengan yang dibuka sekarang).

**Daily Mix** tetap berisi yang sama (`dailyMixShelf`), dengan kartu tegak 150×190 dp:

- kolase 2×2 sampul;
- gradasi gelap di bawah;
- nama mix tebal 16 sp, dan nama lagu atau artis singkat di bawahnya.

**Rak YouTube Music** tetap memakai komponen dan logika sekarang, hanya ikut token baru (gelap, putih), dan ditempatkan setelah Daily Mix.

**Untukmu** (`HomeSection.Personal`) dihapus dari Beranda. Ia sudah tampil di Pencarian saat kolom cari kosong.

**Moods** (`HomeSection.Moods`) pindah ke Pencarian, tampil di bawah Untukmu saat kolom cari kosong, dengan komponen chip yang sama. Data mood tetap datang dari feed YouTube Music yang dimuat untuk Beranda, sehingga Pencarian memakai data yang sama tanpa permintaan baru.

## Bukan sasaran

- **Menyimpan sumber lagu (`PlaySource`) agar bertahan setelah aplikasi ditutup.** Sekarang sumber hanya diingat di memori (`PlaySourceState`). Setelah aplikasi dibuka ulang, baris kedua hanya menampilkan artis. *(Keputusan Claude.)*
- **Merancang ulang Pencarian.** Proyek Pencarian nanti akan menata ulang Untukmu dan Moods. Di sini Moods hanya dipindah apa adanya.
- **Mengubah isi atau urutan rak YouTube Music, atau logika Daily Mix.**
- **Mengubah tampilan penuh vinyl atau tampilan klasik Sedang diputar.** Sedang diputar hanya perlu melaporkan posisi piringan atau sampulnya untuk animasi terbang.
- **Memutar otomatis saat aplikasi dibuka.** Pengguna memilih satu ketukan, bukan putar otomatis.
- **Mengubah `HomeHero` di data** (`PlayStats.kt`). Kartu hero playlist dihapus dari tampilan. Logikanya boleh dihapus bila tidak dipakai lagi.

## Anti-sasaran

Hal-hal ini berarti gagal meski fiturnya berjalan:

- **Tombol putar di Lanjutkan memulai lagu dari awal,** atau memulai antrean yang berbeda dari yang terakhir diputar.
- **Piringan terbang ke posisi yang salah,** tersangkut setengah jalan, atau berkedip saat panel Sedang diputar ditarik bolak-balik.
- **Mini player dan Lanjutkan tampil bersamaan** untuk lagu yang sama di layar pertama Beranda.
- **Beranda tersendat saat digulir** karena piringan berputar atau latar cahaya.
- **Moods hilang sama sekali** karena tidak muncul di Pencarian.
- **Pengguna baru melihat bagian Lanjutkan kosong** atau rusak.

## Batasan

- Bergantung pada fondasi (`GlassIconButton`, `GlassPanel`, tema putih). Pekerjaan ini dimulai dari branch fondasi, atau dari `main` setelah fondasi di-merge.
- Teks baru ("Lanjutkan", "dari %s", "Semua") dalam EN dan ID lewat `appString`.
- Animasi mengikuti `LocalSenadaLook` (kecepatan animasi dan Reduce Motion). Saat animasi mati, panel membuka seperti biasa tanpa piringan terbang.
- Aturan proyek: berkas di bawah 800 baris, fungsi di bawah 50 baris, dan tes untuk logika baru.

## Keadaan sekarang yang disentuh

- **`app/tabs/HomeTab.kt`:** susunan `LazyColumn` dari `buildHomeSections`. Kartu hero dibuat dari `HomeHero`.
- **`app/tabs/HomeShelvesViews.kt`:**
  - `HomeSection` (`Hero`, `Recent`, `Personal`, `Moods`, `YouTube*`);
  - `buildHomeSections()`, yang sudah dites.
- **`app/tabs/HomeHeroCard.kt`:** kartu hero sekarang, termasuk pil kaca. Ia diganti kartu Lanjutkan.
- **`app/tabs/SearchTab.kt` (sekitar baris 334):** `discoverSection` tampil saat kolom cari kosong. Moods ditambahkan di sini.
- **`app/shell/AppShell.kt`:**
  - `showsMiniPlayer(state)` dan `BottomOverlayVisibility`;
  - panel Sedang diputar (`NowPlayingPanelState.progress` 0..1, `rememberNowPlayingPanel`).
- **`app/shell/MiniPlayer.kt`:** `showsMiniPlayer`.
- **`app/nowplaying/VinylNowPlaying.kt` dan `VinylTurntable.kt`:** piringan di tampilan penuh vinyl (`VinylGeometry`: `center`, `radius`).
- **`app/nowplaying/NowPlayingScreen.kt`:** sampul klasik (`Cover`).
- **`app/nowplaying/PlaySource.kt`:** `PlaySource`, `label()`, dan `PlaySourceState` (hanya di memori).
- **`playback/QueuePersistence.kt`:** `QueueSnapshot(queue, selectedEntryId, positionMs)`, dipulihkan saat aplikasi dibuka.

## Pendekatan

Untuk animasi dari Beranda ke Sedang diputar, tiga cara dipertimbangkan:

1. **Piringan terbang yang mengikuti progres panel (dipilih pengguna).**
   - Saat diketuk, posisi piringan di Beranda dicatat.
   - Salinan piringan digambar di lapisan teratas `AppShell` dan bergerak ke posisi piringan di Sedang diputar memakai `progress` panel yang sama, sehingga menarik panel turun juga mengembalikan piringan.
   - Hitungan posisi dibuat sebagai fungsi murni yang dites.
2. **`SharedTransitionLayout` Compose.** Ditolak, karena masih eksperimental di Compose 1.9 dan dirancang untuk perpindahan layar tampil atau hilang, bukan panel yang bisa ditarik. Panel Sedang diputar harus dirombak, padahal itu di luar proyek Beranda.
3. **Tanpa animasi terbang.** Ditolak, karena kehilangan kesan "Beranda dan piringan adalah satu" yang disetujui pengguna.

## Desain

### Data Lanjutkan

- **`LanjutkanState`:** keadaan turunan murni dari `PlaybackState`. Ia berisi:
  - lagu terpilih di antrean;
  - `positionMs` dan `durationMs`;
  - sedang diputar atau tidak;
  - sumber (`PlaySourceState.current`, boleh `null`).

  Bila antrean kosong, keadaannya `Welcome`. Fungsi pembentuknya murni dan dites.
- **Tombol putar** memanggil `PlaybackController.resume()`, yang sudah melanjutkan entri antrean yang dipulihkan dari `positionMs` tersimpan. Saat diputar, tombolnya menjeda lewat aksi jeda yang sudah ada. Pekerjaan ini **tidak mengubah `PlaybackController`**.

### Kartu Lanjutkan

Kartu Lanjutkan memakai komponen fondasi:

- `GlassIconButton` untuk putar dan jeda;
- token putih untuk bilah posisi (isi putih di atas putih 22%).

**Piringan di Beranda** digambar sendiri dengan `Canvas`, tanpa jarum dan tanpa lengan:

- alur lingkaran;
- label tengah berwarna sampul;
- lubang tengah.

Bentuknya mengikuti gaya `VinylTurntable`. Bagian yang bisa dipakai bersama boleh diambil.

Rotasi memakai `rememberInfiniteTransition`, yang hanya aktif saat lagu diputar dan kartu terlihat.

### Piringan terbang

- **`fun flightFrame(source: Rect, target: Rect, progress: Float): FlightFrame`:** fungsi murni. `FlightFrame` berisi pusat, diameter, dan alfa sampul, diinterpolasi dengan easing yang sama seperti panel.
  - `progress` 0 berarti tepat di `source`, dan 1 tepat di `target`.
  - Nilai di luar 0..1 dijepit.
- **Posisi target:**
  - Untuk tampilan penuh vinyl, `target` adalah lingkaran piringan dari `VinylGeometry` (`center`, `radius`), dalam koordinat jendela.
  - Untuk tampilan klasik, `target` adalah kotak `Cover`.

  Sedang diputar melaporkan target ini lewat state bersama di `AppShell` bernama `NowPlayingTargetState` (berisi `Rect` target dan jenisnya, piringan atau sampul). Proyek ini menambahkan pelaporan itu ke `Cover` klasik dan ke `VinylNowPlaying` yang sekarang.
- **Urutan dengan proyek Sedang diputar:** proyek Beranda dikerjakan lebih dulu. Proyek Sedang diputar yang menata ulang tampilan klasik nanti **wajib tetap melaporkan** `NowPlayingTargetState` dari sampul barunya, dan rencananya harus mencantumkan itu. *(Keputusan Claude.)*
- **Siklus terbang:**
  - Salinan terbang hanya digambar selama `0 < progress < 1` **dan** panel dibuka dari kartu Lanjutkan.
  - Selama itu, piringan asli di Beranda dan piringan di Sedang diputar disembunyikan.
  - Saat `progress` mencapai 1, salinan hilang dan piringan di Sedang diputar tampil.
  - Bila panel dibuka dari mini player atau cara lain, tidak ada piringan terbang.

### Mini player

- `HomeTab` melaporkan apakah kartu Lanjutkan terlihat lebih dari 30% (dari `LazyListState.layoutInfo`) ke `AppShell`.
- `AppShell` menyembunyikan mini player bila **tab Beranda aktif dan kartu Lanjutkan terlihat**, lalu menampilkannya kembali dengan animasi yang sudah ada.
- Aturan ini sebaiknya fungsi murni dan dites, misalnya `fun showsMiniPlayerOnHome(hasQueue: Boolean, lanjutkanVisible: Boolean): Boolean`.

### Susunan bagian

`buildHomeSections()` diubah:

- `Hero` diganti `Lanjutkan`;
- `Personal` dan `Moods` dihapus;
- `DailyMix` menjadi bagian tersendiri setelah `Recent`. Sekarang ia disisipkan langsung di dalam `Recent`.

Urutan barunya: `Lanjutkan`, `Recent`, `DailyMix`, lalu bagian YouTube sesuai logika sekarang (data saver, muat, galat, rak). Tes `buildHomeSections` yang ada diperbarui.

### Moods di Pencarian

`SearchTab` menampilkan chip Moods dari feed Beranda yang sama, di bawah `discoverSection`, saat kolom cari kosong dan filter bukan Lirik. Bila feed belum dimuat atau ditunda Hemat data, bagian Moods tidak tampil.

## Tes dan verifikasi

**Tes unit:**

- `LanjutkanState`:
  - antrean kosong menghasilkan `Welcome`;
  - antrean yang dipulihkan menghasilkan lagu, posisi, dan durasi yang benar;
  - sumber ada dan tidak ada.
- `flightFrame`:
  - `progress` 0, 0.5, dan 1;
  - nilai di luar rentang dijepit;
  - `source` dan `target` berukuran berbeda.
- `showsMiniPlayerOnHome`: keempat kombinasi.
- `buildHomeSections`: urutan baru, tanpa `Personal` dan `Moods`, dengan `DailyMix` setelah `Recent`, dan dengan keadaan Hemat data, muat, serta galat seperti sekarang.

**Verifikasi di emulator:**

- Buka aplikasi setelah memutar lagu sampai tengah, lalu tutup. Beranda menampilkan lagu itu dengan posisi yang benar, dan tombol putar melanjutkan dari detik itu.
- Piringan berputar saat diputar dan berhenti saat dijeda.
- Ketuk piringan:
  - piringan terbang ke tampilan penuh vinyl;
  - tarik panel turun, dan piringan kembali ke sampulnya;
  - ulangi dengan tema klasik.
- Mini player tersembunyi saat Lanjutkan terlihat, dan muncul saat digulir.
- Moods tampil di Pencarian.
- Pengguna baru (data aplikasi dihapus) melihat kartu sambutan.

**Kinerja:** ukur `dumpsys gfxinfo` saat menggulir Beranda, dibandingkan dengan angka fondasi. Persentil ke-90 tidak boleh lebih buruk dari 10%.

## Risiko

- **Koordinat target dari Sedang diputar** harus tersedia sebelum animasi mulai. Bila belum terukur pada frame pertama, terbang dimulai satu frame kemudian. Jangan sampai terbang ke (0,0).
- **Latar sampul kabur** bisa berat bila dibuat dengan blur waktu nyata. Muat sampul berukuran sangat kecil dan perbesar dengan penyaringan bilinear, bukan blur setiap frame.

## Diserahkan ke pembangun

- Nama berkas dan pembagian berkas kartu Lanjutkan dan lapisan terbang.
- Detail gambar alur piringan, selama mirip mockup B.
- Easing terbang, selama sama dengan panel Sedang diputar.
- Jarak dan ukuran kecil yang tidak disebut, mengikuti mockup B.
