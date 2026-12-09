# Pencarian: kolom cari di bawah

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan
Bergantung pada:
- `2026-12-09-fondasi-liquid-glass-design.md`, untuk kaca dan dock kaca;
- `2026-12-09-beranda-piringan-design.md`, karena proyek Beranda memindah Moods ke Pencarian (`searchMoodChips`, `MoodChipsRow` di bawah `discoverSection`).

## Maksud

Kolom cari sekarang ada di atas daftar, jauh dari jempol, sedangkan dock (#127) sudah punya tombol Cari di bawah. Pencarian juga sedang menerima Moods dari Beranda, dan butuh susunan yang memberi tempat untuk Untukmu dan Moods.

Pengguna memilih **mockup B, "Kolom di bawah"**, seperti iOS 26. Saat tab Cari dibuka, dock menyusut menjadi satu tombol bulat, tombol Cari memanjang menjadi kolom cari kaca di bawah dekat jempol, dan kolom itu naik bersama keyboard.

Mockup ada di `.superpowers/brainstorm/456-1796822880/content/pencarian.html`, pilihan B.

## Sasaran

### Dock dalam mode cari

**Mode cari aktif** saat tab Cari terbuka di akarnya, yaitu tidak sedang membuka halaman artis, album, atau playlist dari hasil cari. *(Keputusan Claude: halaman katalog yang dibuka dari hasil cari memakai dock biasa, dengan tombol Cari terpilih.)*

Dalam mode cari:
- **Bar tiga tab menyusut menjadi satu tombol bulat kaca.**
  - Tombol itu menampilkan **ikon tab asal**: tab utama (Beranda, Koleksi, Profil) yang terakhir dibuka sebelum Cari, atau Beranda bila belum ada.
  - Mengetuknya kembali ke tab itu.
  - **Tombol kembali sistem dan geser tepi iOS** di akar Cari juga kembali ke tab asal, sama dengan tombol bulat. *(Keputusan Claude: satu jalan keluar yang konsisten.)*
- **Selama mode cari, menggulir tidak menyusutkan dock.** Kolom cari tetap penuh, dan dock yang sedang menyusut di tab lain kembali normal saat Cari dibuka. *(Keputusan Claude.)*
- **Tombol Cari memanjang menjadi kolom cari kaca** yang mengisi sisa lebar baris dock.
  - Isinya ikon kaca pembesar dan teks petunjuk.
  - Saat ada teks, tombol × muncul untuk menghapusnya.
- **Perubahan bentuk** dari dock biasa ke mode cari, dan kembali, dianimasikan sebagai satu bentuk yang berubah. Animasinya memakai gerak susut dock #127 yang sudah ada, bukan dua bar yang bertukar.
- **Teks petunjuk:**
  - "Lagu, artis, atau lirik" untuk filter selain Lirik;
  - "Ketik sepotong lirik" saat filter Lirik dipilih.

  Pakai teks yang sudah ada bila sudah ada.

### Keyboard

- Mengetuk kolom membuka keyboard. **Kolom naik dan menempel tepat di atas keyboard.**
- **Saat keyboard terbuka:**
  - mini player disembunyikan;
  - deret filter (Lagu, Lirik, Artis, Album, Playlist) mengapung tepat di atas kolom.
- **Saat keyboard tertutup:**
  - mini player tampil di atas kolom, seperti di atas dock pada tab lain;
  - deret filter pindah ke atas, di bawah judul "Cari".
- Menutup keyboard (tombol kembali, atau mengetuk di luar kolom) tidak menghapus teks.

### Isi di atas kolom

- **Kolom kosong dan tidak disentuh:**
  1. judul besar **"Cari"**;
  2. filter;
  3. **Untukmu**. Lagu-lagunya tampil sebagai deret sampul besar 120 dp yang digeser ke samping. Rak artis dan album Untukmu tetap seperti sekarang dengan token baru. Tombol Segarkan tetap ada.
  4. **Suasana & genre**: chip Moods menjadi kisi kotak berwarna dua kolom, tinggi 64 dp.
- **Kolom kosong dan sedang disentuh:** isinya berganti menjadi **riwayat pencarian** (daftar sekarang, beserta Hapus). **Bila riwayat masih kosong**, tampilan Jelajah (Untukmu dan Suasana & genre) tetap tampil. *(Keputusan Claude: pengguna baru tidak melihat layar kosong.)*
- **Filter Lirik dengan kolom kosong:** pengecualian yang ada sekarang dipertahankan. Untukmu dan Suasana & genre tidak tampil, dan sebagai gantinya tampil petunjuk singkat pencarian lirik. Pakai teks petunjuk yang sudah ada di `lyricSearchResults` bila ada; bila tidak, tambahkan "Ketik sepotong lirik untuk menemukan lagunya". *(Keputusan Claude.)*
- **Ada teks:** hasil tampil seperti sekarang, di atas kolom.
- **Suasana & genre menampilkan paling banyak 8 kotak.** Bila ada lebih, tombol "Tampilkan semua" membuka sisanya di tempat yang sama. *(Keputusan Claude.)*
- **Warna kotak Suasana & genre** dipilih dari palet enam gradien berdasarkan nama suasananya, sehingga suasana yang sama selalu berwarna sama. YouTube Music tidak memberi warna.

## Bukan sasaran

- **Mengubah mesin pencarian,** hasil, filter, pencarian lirik (#128), atau logika Untukmu dan Moods.
- **Pencarian suara.**
- **Mengubah dock di tab lain,** selain bagian yang dipakai bersama untuk mode cari.
- **Mengubah `AppNavigator`.** "Tab asal" disimpan sebagai state di shell.

## Anti-sasaran

- **Kolom tertutup keyboard,** atau melompat saat keyboard muncul atau hilang.
- **Teks hilang** saat keyboard ditutup atau saat pindah filter.
- **Tidak ada jalan keluar dari Cari** tanpa tombol kembali, misalnya tombol bulat yang tidak berbuat apa-apa.
- **Mini player dan filter bertumpuk menutupi hasil** saat mengetik.
- **Dock di tab lain berubah** atau rusak.
- **Moods hilang** dari Pencarian.

## Batasan

- Bergantung pada fondasi (kaca dock, `GlassPanel`) dan proyek Beranda (Moods sudah di Pencarian).
- Teks baru dalam EN dan ID lewat `appString`.
- Aturan proyek: berkas di bawah 800 baris (`AppShell.kt` sudah lewat, jadi kode baru masuk berkas baru), fungsi di bawah 50 baris, dan tes untuk logika baru.
- Animasi mengikuti `LocalSenadaLook`.
- Target sentuh minimal 48 dp.
- Kolom cari tetap bisa dicapai pembaca layar, dengan label "Cari".

## Keadaan sekarang yang disentuh

- **`app/shell/AdaptiveBottomDock.kt`:**
  - `DockScrollState` (`compact`);
  - `AdaptiveBottomDock`, dengan tata letak tabs, search, dan player, serta animasi `progress`.
- **`app/shell/FloatingNavBar.kt`:**
  - `FloatingNavBar`. Lingkaran ringkasnya di Cari sekarang menampilkan ikon More dengan chevron.
  - `DockSearchButton`.
- **`app/shell/AppShell.kt`:**
  - `bottomOverlayVisibility`, yang menyembunyikan dock dan mini player saat keyboard terbuka;
  - `imeVisible`;
  - pemanggilan `searchTab`.
- **`app/tabs/SearchTab.kt`:**
  - `SearchTabState` (`query`, `filter`);
  - `searchTab(...)`, dengan `SearchPillField`, `SearchFilterChips`, `searchHistoryItems`, dan `discoverSection`;
  - Moods dari proyek Beranda.
- **`app/tabs/DiscoverSection.kt`:** rak Untukmu.
- **`app/tabs/HomeShelvesViews.kt`:** `MoodChipsRow`.
- **`app/shell/AppNavigator.kt`:** `select()` dan `back()`. Tidak ada riwayat tab, sehingga tab asal perlu dicatat sendiri.

## Pendekatan

Tiga cara dipertimbangkan:

1. **Kolom cari tinggal di dock (dipilih pengguna).**
   - Dock mendapat mode cari. Tab menyusut memakai lingkaran yang sudah ada, dan tombol Cari memanjang menjadi kolom.
   - Dock dalam mode ini ikut naik bersama keyboard.
   - Teks tetap di `SearchTabState`.
2. **Kolom terpisah khusus Cari,** dengan dock disembunyikan. Ditolak, karena menggandakan logika dock dan perpindahannya terlihat seperti dua bar yang bertukar.
3. **Kolom tetap di daftar, dibuat menempel di bawah.** Ditolak, karena butir daftar tidak bisa andal mengikuti keyboard.

## Desain

### Aturan murni (dites)

- `fun dockSearchMode(destination: AppDestination, catalogDepth: Int): Boolean` bernilai true hanya untuk `Search` dengan `catalogDepth == 0`.
- `fun nextReturnTab(previous: AppDestination, newDestination: AppDestination): AppDestination` mengembalikan `newDestination` bila ia tab utama (`Home`, `Library`, `Profile`), dan `previous` bila tidak. Nilai awalnya `Home`.
- `fun searchContent(query: String, focused: Boolean, hasHistory: Boolean): SearchContent`, dengan `enum SearchContent { Browse, History, Results }`:
  - kosong dan tidak fokus menghasilkan `Browse`;
  - kosong, fokus, dan ada riwayat menghasilkan `History`;
  - kosong, fokus, dan tanpa riwayat menghasilkan `Browse`;
  - ada teks (bukan spasi saja) menghasilkan `Results`.
- `fun filtersFloatAboveField(searchMode: Boolean, imeVisible: Boolean): Boolean`.
- `fun searchMiniPlayerVisible(hasQueue: Boolean, imeVisible: Boolean): Boolean`.
- `fun moodPaletteIndex(title: String, size: Int = 6): Int` stabil untuk nama yang sama, dan selalu dalam `0 until size`.
- `fun searchBackTarget(searchRoot: Boolean, returnTab: AppDestination): AppDestination?` mengembalikan `returnTab` di akar Cari, dan `null` di tempat lain (kembali berjalan seperti sekarang). Shell menangani kembali ini sebelum `navigator.back()`, seperti penanganan kembali di Koleksi.
- `fun visibleMoods(moods: List<T>, expanded: Boolean, limit: Int = 8): List<T>`.

### Dock

- `AdaptiveBottomDock` mendapat parameter mode cari:
  - `searchMode: Boolean`;
  - `returnTab: AppDestination`;
  - `onReturn: () -> Unit`;
  - slot `searchField: @Composable (Modifier) -> Unit`;
  - slot `floatingFilters: (@Composable () -> Unit)?`.
- Dalam mode cari:
  - tab memakai lingkaran ringkas yang menampilkan ikon `returnTab`, dan mengetuknya memanggil `onReturn`;
  - posisi dan lebar tombol Cari diinterpolasi dari tombol bulat ke kolom penuh dengan progres animasi tersendiri (`searchProgress`), sejajar dengan `progress` yang sudah ada.
- **Dalam mode cari, dock tidak disembunyikan saat keyboard terbuka.** Ia diberi `imePadding()`.
  - `bottomOverlayVisibility` diperluas untuk mode cari: nav (dalam bentuk mode cari) tetap tampil, dan mini player mengikuti `searchMiniPlayerVisible`.
- **Kolom cari:**
  - `BasicTextField` di dalam `GlassPanel` kapsul, terhubung ke `SearchTabState.query`;
  - `FocusRequester` dan status fokusnya diangkat ke shell agar `searchContent` bisa membacanya;
  - Enter memanggil `onRecordSearch` seperti `SearchPillField` sekarang, lalu menutup keyboard.
- `SearchPillField` di dalam daftar dihapus.

### Isi tab Cari

- `searchTab(...)` merender susunan sesuai `searchContent(...)`:
  - `Browse`: judul, filter (bila tidak mengapung), Untukmu, dan kisi Suasana & genre;
  - `History`: judul dan riwayat;
  - `Results`: filter (bila tidak mengapung) dan hasil seperti sekarang.
- **Ruang bawah daftar** menyisakan tinggi dock mode cari, ditambah filter mengapung dan mini player bila tampil, agar hasil terakhir tidak tertutup.

## Tes dan verifikasi

**Tes unit** untuk keenam aturan murni:

- `dockSearchMode`: `Search` di akar; `Search` dengan halaman katalog; tab lain.
- `nextReturnTab`:
  - pindah dari `Library` ke `Search` menyimpan `Library`;
  - pindah ke `Profile` menyimpan `Profile`;
  - nilai awal `Home`.
- `searchContent`: keempat keadaan, termasuk teks yang hanya berisi spasi (dianggap kosong) dan fokus tanpa riwayat.
- `searchBackTarget`: akar Cari dengan tab asal `Library` menghasilkan `Library`; di luar akar menghasilkan `null`.
- `visibleMoods`: 12 suasana tertutup menghasilkan 8, terbuka menghasilkan 12; 5 suasana tetap 5.
- `filtersFloatAboveField` dan `searchMiniPlayerVisible`: keempat kombinasi masing-masing.
- `moodPaletteIndex`:
  - nama sama menghasilkan indeks sama;
  - selalu dalam rentang;
  - nama kosong menghasilkan 0.

**Verifikasi di emulator:**

- Buka Cari dari Koleksi:
  - dock berubah bentuk dengan halus;
  - lingkaran menampilkan ikon Koleksi dan kembali ke Koleksi.
- Ketuk kolom:
  - kolom naik di atas keyboard;
  - filter mengapung di atasnya;
  - mini player hilang;
  - riwayat tampil.
- Ketik: hasil tampil di atas kolom, dan hasil terakhir tidak tertutup.
- Tutup keyboard: teks tetap; filter pindah ke atas; mini player kembali di atas kolom.
- Pilih filter Lirik: teks petunjuk berubah.
- Buka artis dari hasil: dock biasa. Kembali: mode cari lagi.
- Dock di Beranda, Koleksi, dan Profil tidak berubah.
- TalkBack bisa mencapai kolom cari.

**Kinerja:** ukur `dumpsys gfxinfo` saat membuka dan menutup keyboard di Cari. Persentil ke-90 tidak boleh lebih buruk dari 10% dibanding sebelum proyek ini.

## Risiko

- **`imePadding` dan animasi keyboard** berbeda antara Android dan iOS. Di iOS, periksa lewat CI dan uji di perangkat nanti.
- **Mode cari menambah percabangan** di `AdaptiveBottomDock`. Bila berkasnya mendekati 800 baris, pisahkan tata letak mode cari ke berkas sendiri.

## Diserahkan ke pembangun

- Nama berkas, dan pembagian kode dock mode cari.
- Kurva dan durasi animasi perubahan bentuk, selama memakai gaya gerak dock yang ada.
- Enam warna gradien Suasana & genre, selama mirip mockup B.
- Jarak kecil yang tidak disebut, mengikuti mockup B.
