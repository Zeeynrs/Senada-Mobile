# Koleksi: rak piringan

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan
Bergantung pada:
- `2026-12-09-fondasi-liquid-glass-design.md`, untuk tema gelap, putih sebagai penanda, dan kaca;
- `2026-12-09-beranda-piringan-design.md`, untuk gambar piringan `VinylSleeve`.

## Maksud

Tampilan "Semua" di Koleksi sekarang adalah satu daftar panjang: Favorit, Offline, semua playlist, semua artis, Riwayat, dan Impor. Ia fungsional tetapi datar, dan tujuh chip penyaringnya tidak muat satu layar.

Pengguna memilih **mockup C, "Rak piringan"**. Playlist tampil sebagai sampul piringan di rak yang digeser ke samping, dengan piringan mengintip seperti di Beranda. Bentuk ini membawa ciri vinyl Senada ke Koleksi.

Mockup ada di `.superpowers/brainstorm/456-1796822880/content/koleksi.html`, pilihan C.

## Sasaran

**Kepala:**
- judul besar **"Koleksi"** di kiri;
- tombol **+** (buat playlist, `LibraryAddPlaylistButton` yang sama) dan avatar profil di kanan.

Sekarang avatar ada di kiri judul. Ia pindah ke kanan mengikuti mockup. *(Keputusan Claude.)*

**Chip penyaring** hanya tiga: **Semua · Playlist · Artis**.
- Chip aktif putih dengan teks hitam. Yang lain putih 8%.
- Saat salah satu halaman pintasan (Favorit, Offline, Riwayat, Impor) terbuka, chip keempat muncul di ujung deret: nama halaman itu, aktif, dengan tanda **×**.
  - Mengetuk × atau tombol kembali sistem kembali ke Semua.
  - Mengetuk Semua, Playlist, atau Artis juga menutupnya.

**Tampilan Semua, dari atas ke bawah:**

1. **Deret pil pintasan:** Favorit (merah muda, dengan ikon hati), Offline, Riwayat, Impor. Masing-masing membuka halamannya sendiri, sama seperti pintasan sekarang. Deretnya bisa digeser bila tidak muat.
2. **Playlist:** judul rak, dan "Semua" di kanan yang membuka chip Playlist.
   - Raknya digeser ke samping. Setiap playlist adalah sampul 110 dp dengan piringan mengintip ke kanan (sekitar 90% ukuran sampul), lalu nama dan jumlah lagu di bawahnya.
   - Sampulnya sama dengan sampul playlist sekarang (`selectPlaylistCover`, termasuk kolase). Label tengah piringan memakai warna sampul, atau abu-abu bila tidak ada.
   - Piringan **tidak berputar**. Putaran hanya untuk lagu yang sedang diputar di Beranda.
   - Ketuk membuka playlist. **Tekan lama** membuka menu playlist yang sama dengan menu ⋯ di baris playlist sekarang.
   - Rak menampilkan **paling banyak 12 playlist** sesuai urutan sekarang. Sisanya ada di "Semua". *(Keputusan Claude.)*
   - **Bila belum ada playlist**, rak berisi satu sampul kosong bertanda + bertuliskan "Buat playlist", yang menjalankan aksi buat playlist yang sama.
3. **Artis:** judul rak dan "Semua" yang membuka chip Artis, lalu deret foto bulat 64 dp dengan nama di bawahnya, digeser ke samping.
   - Ketuk membuka halaman artis.
   - Paling banyak 12 artis. *(Keputusan Claude.)*
   - **Bila belum ada artis yang diikuti**, bagian ini tidak tampil.
   - **Saat daftar artis masih dimuat**, tampil tiga lingkaran kosong redup.

**Halaman lain** (Playlist, Artis, Favorit, Offline, Riwayat, Impor) tetap berisi daftar seperti sekarang. Mereka hanya ikut token baru dari fondasi (gelap, putih).

## Bukan sasaran

- **Mengubah isi atau logika halaman Playlist, Artis, Favorit, Offline, Riwayat, dan Impor.**
- **Mengubah navigasi** (`AppNavigator`, tumpukan kembali). Halaman pintasan tetap berupa nilai `LibraryFilter`.
- **Mengubah urutan playlist atau artis,** atau menambah pengurutan baru.
- **Halaman playlist yang dibuka** (detail playlist).

## Anti-sasaran

- **Sebuah halaman tidak bisa dicapai lagi,** misalnya Impor atau Riwayat hilang dari layar.
- **Tombol kembali** di halaman pintasan keluar dari aplikasi atau pindah tab, alih-alih kembali ke Semua.
- **Pintasan Favorit di Beranda** tidak lagi membuka halaman Favorit di Koleksi.
- **Menu playlist** (ganti nama, hapus, dan lainnya) tidak bisa dicapai lagi dari tampilan Semua.
- **Menggeser rak ke samping memindah tab** atau tersangkut dengan gestur lain.

## Batasan

- Bergantung pada fondasi dan proyek Beranda. Gambar piringan diambil dari `VinylSleeve` di Beranda dalam ukuran lain, tanpa putaran.
- Teks baru dalam EN dan ID lewat `appString`.
- Aturan proyek: berkas di bawah 800 baris, fungsi di bawah 50 baris, dan tes untuk logika baru.
- Semua target sentuh minimal 48 dp. Pil dan chip punya label aksesibilitas, dan rak bisa dijelajahi pembaca layar satu per satu.

## Keadaan sekarang yang disentuh

- **`app/tabs/LibraryTab.kt`:**
  - `LibraryFilter` (7 nilai, beserta label);
  - `libraryTab(...)`;
  - `LibraryFilterChips`;
  - `importedTracksTab`.
- **`app/tabs/LibraryOverview.kt`:**
  - `LibraryToolbar` (avatar, judul, tombol +);
  - `libraryOverviewRows`, `libraryArtistRows`, `LibraryShortcutRow`, `LibraryBrowseRow`.
- **`app/LibraryViews.kt:824`:** `libraryPlaylistRows`, dengan sampul `selectPlaylistCover` dan menu playlist (`a11y_open_playlist_menu`).
- **`app/shell/AppShell.kt:298`:** `librarySection` disimpan di `rememberSaveable`. Ia diubah oleh chip dan oleh pintasan Beranda (baris 575, 664, 668, 673).

## Pendekatan

Tiga cara dipertimbangkan:

1. **Tetap satu state `LibraryFilter`, hanya tampilannya diubah (dipilih pengguna).**
   - Chip menampilkan tiga nilai. Pil mengubah state ke salah satu dari empat halaman pintasan.
   - Saat halaman pintasan terbuka, chip keempat dengan × tampil, dan tombol kembali sistem kembali ke Semua.
   - Ketujuh tampilan yang ada tetap dipakai, dan pintasan Beranda tetap berjalan.
2. **Empat pintasan menjadi halaman navigasi sungguhan** dengan panah kembali. Ditolak, karena mengubah `AppNavigator`, penyimpanan halaman, dan pintasan Beranda, untuk hasil yang hampir sama.
3. **Menghapus halaman pintasan** dan hanya menampilkannya sebagai rak. Ditolak, karena Favorit dan Riwayat bisa sangat panjang dan butuh daftar penuh.

## Desain

### State dan aturan

Fungsi murni, mudah dites:

- `fun primaryChips(): List<LibraryFilter>` bernilai `[All, Playlists, Artists]`.
- `fun LibraryFilter.isShortcutPage(): Boolean` bernilai true untuk `Favorites`, `Offline`, `History`, dan `Imported`.
- `fun visibleChips(current: LibraryFilter): List<LibraryFilter>` bernilai tiga chip utama, ditambah `current` bila ia halaman pintasan.
- `fun libraryBackTarget(current: LibraryFilter): LibraryFilter?` bernilai `All` untuk setiap tampilan selain `All` (Playlist, Artis, dan keempat halaman pintasan), dan `null` untuk `All` (kembali berjalan seperti sekarang). Dengan begitu, membuka Playlist lewat "Semua" di rak lalu menekan kembali akan kembali ke Semua, bukan pindah tab. *(Keputusan Claude.)*
- `fun <T> shelfItems(items: List<T>, limit: Int = 12): List<T>`.

**Tombol kembali:** `AppShell` menangani kembali saat `libraryRoot` dan `libraryBackTarget(librarySection) != null`, sebelum aturan kembali yang lain. Ini memakai `backSwipe`/`BackHandler` yang sudah ada.

### Rak

- **Rak playlist** memakai `LazyRow`, dengan `contentPadding` horizontal sama dengan margin halaman. Setiap item lebarnya 110 dp ditambah ruang piringan yang mengintip (sekitar 30 dp), dan jarak antar item 16 dp.
- **Piringan** digambar dengan komponen piringan Beranda tanpa putaran.
- **Tekan lama** memakai `combinedClickable` dan membuka menu yang sama dengan `libraryPlaylistRows`. Bila menu itu sekarang terikat pada tombol ⋯ di baris, pisahkan isinya menjadi komposabel yang bisa dipakai keduanya.
- **Agar geser rak tidak memindah tab:** `LazyRow` mengonsumsi gestur horizontal, seperti rak Beranda sekarang. Tidak ada gestur geser antar tab di Koleksi.
- **Pengecualian iOS:** geser dari tepi kiri layar (24 dp pertama, `BackSwipe.kt`) tetap menjadi gestur kembali iOS, juga bila dimulai di atas rak, sama seperti rak Untukmu di Pencarian sekarang. Gestur kembali sistem diutamakan, dan kode gestur shell tidak diubah. *(Keputusan Claude.)*

## Tes dan verifikasi

**Tes unit:**

- `primaryChips` bernilai tiga nilai, dengan urutan yang benar.
- `visibleChips`:
  - untuk `All` dan `Playlists`, tiga chip;
  - untuk `Favorites`, empat chip dengan `Favorites` di akhir.
- `isShortcutPage` untuk ketujuh nilai.
- `libraryBackTarget`:
  - `All` untuk keenam nilai selain `All`;
  - `null` untuk `All`.
- `shelfItems`: 20 item menjadi 12; 3 item tetap 3; daftar kosong tetap kosong.

**Verifikasi di emulator:**

- Semua pil membuka halamannya. × dan tombol kembali kembali ke Semua.
- Pintasan Favorit di Beranda membuka Favorit.
- Rak playlist: ketuk membuka, tekan lama membuka menu, dan menggeser tidak memindah tab.
- Koleksi kosong (data dihapus): sampul "Buat playlist" tampil, dan bagian Artis tidak tampil.
- TalkBack membaca pil, chip, dan setiap sampul.

## Risiko

- **Piringan di rak menambah gambar per item.** Gambar alurnya sekali ke cache (`drawWithCache`), tidak setiap frame.

## Diserahkan ke pembangun

- Nama berkas, dan pembagian `LibraryOverview.kt`.
- Ikon pil, selama sama dengan ikon pintasan sekarang.
- Teks kosong dan label aksesibilitas baru, mengikuti gaya teks sekarang.
- Jarak kecil yang tidak disebut, mengikuti mockup C.
