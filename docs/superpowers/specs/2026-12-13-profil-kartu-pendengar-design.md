# Profil: kartu pendengar

Tanggal: 2026-12-13 · Status: desain, menunggu persetujuan
Bergantung pada: `2026-12-09-fondasi-liquid-glass-design.md` (gelap saja, token, dock kaca; sudah di main lewat #130) dan `2026-12-09-beranda-piringan-design.md` (piringan `VinylSleeve.kt`/`drawCachedVinylDisc`; sudah di main lewat #131).

## Maksud

Halaman Profil sekarang berupa sapaan, kartu "PASS", kartu waktu dengar bulanan, dua kartu peringkat, lalu daftar pengaturan. Pengguna ingin Profil menjadi **identitas mendengarkan** yang menonjol, dengan pengaturan di bawah.

Pengguna memilih **mockup A, "Kartu pendengar"**: `.superpowers/brainstorm/1292-1797128340/content/profil.html`, pilihan A. Kartu PASS menjadi kartu besar, yang di bawahnya diikuti lagu teratas sebagai piringan bernomor dan artis teratas sebagai lingkaran.

Halaman Statistik, Audio Lab, dan halaman pengaturan lain bukan bagian proyek ini; mereka dirancang terpisah nanti.

## Sasaran

Urutan halaman Profil (akar tab Profil), dari atas:

1. **Judul "Profil" dan ikon roda gigi.**
   - Roda gigi menggantikan ikon cari yang ada sekarang.
   - Mengetuknya menggulir ke bagian Pengaturan dan membuka pencarian pengaturan yang sudah ada.
   - Kolom cari muncul di bawah judul "Pengaturan".
   - Kartu dan rak **tetap tampil** selama mencari (berbeda dari sekarang, yang menyembunyikannya).
   - Ketukan kedua pada roda gigi menutup pencarian. *(Keputusan Claude.)*
2. **Kartu pendengar**, satu kartu besar:
   - **Foto dan nama.** Mengetuk foto atau nama membuka `EditProfileSheet` yang sudah ada. Nama kosong memakai sapaan anonim yang sudah ada.
   - **"Mendengarkan sejak …".** Teks dan tanggalnya sama seperti sekarang (`profile_listening_since`).
   - **Pemilih rentang** Minggu · Bulan · Tahun · Semua (`ListenPeriod`). Bawaannya Bulan.
   - **Waktu dengar besar** dalam jam dan menit.
   - **Baris kecil:** "N putaran · M artis" (`plays`, `distinctArtists`).
   - **Grafik batang**, dengan aturan yang sama seperti halaman Statistik: per hari untuk Minggu dan Bulan, per bulan untuk Tahun dan Semua. Batang tertinggi berwarna putih.
   - **Piringan samar di sudut kanan atas**, sebagian terpotong. Labelnya berwarna dari sampul lagu teratas pada rentang itu, atau label polos bila belum ada.
   - **Label piringan, di sini dan di rak lagu, memakai warna sampul** (`loadArtworkAccent`), bukan gambar sampulnya, sama seperti piringan di Beranda. *(Keputusan Claude: `drawCachedVinylDisc` hanya mewarnai label, dan mengubahnya akan menyentuh Beranda serta animasi terbang yang baru disetel kinerjanya. Mockup A menampilkan gambar; ini sengaja disederhanakan.)*
   - **Mengetuk kartu** (di luar foto, nama, dan pemilih) membuka halaman Statistik.
3. **Lagu teratas.**
   - Paling banyak 5 piringan bernomor yang digeser ke samping, masing-masing dengan judul di bawahnya ("1 · Judul", satu baris dan dipotong).
   - Mengetuk piringan memutar lagu itu.
   - Tautan "Lihat semua" membuka **halaman Statistik**, yang menampilkan 10 lagu teratas untuk rentang yang sama. *(Keputusan Claude: Paling Sering Diputar memakai jendela 30 hari tetap dari tabel lain, sehingga angkanya akan berbeda dari rak saat rentangnya Minggu, Tahun, atau Semua. Itu melanggar anti-sasaran "rentang berbeda untuk angka yang sama".)*
4. **Artis teratas.**
   - Paling banyak 8 lingkaran 56 dp yang digeser ke samping, dengan nama di bawahnya.
   - Mengetuk lingkaran membuka halaman artis. Bila artis tidak bisa dibuka (`canOpenArtist` false atau tidak ditemukan), ketukan membuka Statistik.
5. **Pengaturan.**
   - Judul "Pengaturan" dan daftar yang sama seperti sekarang:
     - Audio Lab, Tampilan (bila masih ada setelah gelap saja), Lirik, Pemutaran, Bahasa;
     - Cadangan, Penyimpanan.
   - Pencarian pengaturan tetap bekerja seperti sekarang, termasuk Tentang dan Developer saat mencari.
6. **Kartu versi** dengan Tentang, dan **Developer** bila terbuka. Perilaku ketuk versi tujuh kali tetap sama.

**Pemilih rentang** mengubah seluruh bagian identitas: kartu, lagu teratas, dan artis teratas. Rentangnya **sama dengan rentang di halaman Statistik**: mengubahnya di satu tempat mengubah yang lain. Pilihan disimpan bersama pengaturan lain, sehingga bertahan setelah aplikasi ditutup.

**Belum ada dengaran pada rentang itu:**
- kartu menampilkan 0 j 0 m dan kalimat ajakan pendek "Putar lagu untuk mulai mengisi kartumu". Kalimat itu menggantikan baris "putaran · artis" dan grafik, yang keduanya disembunyikan. *(Keputusan Claude.)*
- baris lagu dan artis teratas disembunyikan.

**Saat data rentang baru sedang dimuat,** angka lama tetap tampil sampai yang baru datang, agar tidak berkedip ke kosong.

## Bukan sasaran

- Mengubah halaman Statistik, Paling Sering Diputar, halaman pengaturan, Edit profil, atau Tentang (selain berbagi rentang dengan Statistik).
- Mengubah cara statistik dihitung (`listeningStats`).
- Membuat piringan berputar. Piringan di Profil diam.

## Anti-sasaran

- **Pengaturan sulit ditemukan.** Roda gigi harus selalu membawa ke sana.
- **Profil dan Statistik menunjukkan rentang berbeda** untuk angka yang sama.
- **Kartu berkedip kosong** saat rentang diganti.
- **Membuka Profil memicu banyak permintaan jaringan**, terutama saat hemat data aktif.
- **Layar pengguna baru terlihat rusak**, karena baris kosong atau grafik tanpa batang.

## Batasan

- Gelap saja, memakai token dan `LocalSenadaLook` dari fondasi.
- Kartu memakai permukaan padat, bukan kaca. Kaca untuk kontrol yang mengapung.
- Piringan memakai `drawCachedVinylDisc` dari `VinylSleeve.kt`, bukan gambar disk baru.
- Teks baru dalam EN dan ID lewat `appString`.
- Berkas di bawah 800 baris; `AppShell.kt` sudah 732 baris, jadi kode Profil baru masuk berkas baru.
- Fungsi di bawah 50 baris, dan ada tes untuk logika baru.
- Target sentuh minimal 48 dp.
- Pembaca layar: kartu dibaca sebagai satu ringkasan (nama, rentang, waktu, putaran, artis); setiap piringan dan lingkaran punya label.

## Keadaan sekarang yang disentuh

- `app/tabs/ProfileTab.kt` (267 baris): `ProfileTab`, `profileSettingGroups`, `SettingRow`, pencarian, dan kartu versi.
- `app/tabs/ProfileSummaryCards.kt` (312 baris): `ListenerCard`, `ProfileListeningCard`, `ProfileRankings`. Ketiganya diganti oleh kartu dan rak baru.
- `app/tabs/ListeningStatsScreen.kt`: `ListeningChart(summary, period)` (private) dan `chartDate`. Grafik dipakai ulang di kartu.
- `app/shell/AppShell.kt`:
  - `listenPeriod` (`rememberSaveable`, hanya Statistik);
  - `profileSummary` dengan rentang **tetap** `ListenPeriod.Month`;
  - `profileArtist`, yang hanya me-resolve **satu** artis teratas (`knownArtist`, lalu `resolve` bila tidak hemat data dan layar terlihat).
- `app/AppearanceStore.kt`: pengaturan tersimpan (`Appearance`, kunci JSON).
- `library/ListeningStats.kt`: `ListenPeriod`, `ListeningSummary`, `ListeningTrack`, `ListeningArtist`.

## Pendekatan

Tiga cara dipertimbangkan:

1. **Satu rentang bersama Profil dan Statistik, dari query yang sudah ada (dipilih pengguna).**
   - Profil membaca `listeningStats(rentang)`.
   - Rentang disimpan di pengaturan dan dipakai bersama halaman Statistik.
   - Grafik kartu memakai ulang grafik Statistik.
2. **Hitung keempat rentang sekaligus.** Ditolak, karena empat query setiap Profil dibuka demi peralihan yang sedikit lebih cepat.
3. **Profil sebagai halaman Statistik yang ditanam.** Ditolak, karena tata letak Statistik tidak cocok dengan kartu dan rak, sehingga A hanya tinggal nama.

## Desain

### Aturan murni (dites)

- `const val PROFILE_TOP_TRACKS = 5`, `const val PROFILE_TOP_ARTISTS = 8`.
- `fun profileTopTracks(summary: ListeningSummary?): List<ListeningTrack>` dan `fun profileTopArtists(summary: ListeningSummary?): List<ListeningArtist>`. Keduanya memotong ke batasnya; `null` menghasilkan daftar kosong.
- `fun profileCardEmpty(summary: ListeningSummary?): Boolean` bernilai true bila `summary` ada dan `listenedMs == 0` dan `plays == 0`. Saat `null` (memuat pertama kali) hasilnya false, dan kartu menampilkan kerangka.
- `fun hoursAndMinutes(listenedMs: Long): Pair<Long, Long>`.
- `fun parseListenPeriod(name: String?): ListenPeriod` memakai Bulan untuk nilai kosong atau yang tidak dikenal.

### Data

- Rentang pindah dari `rememberSaveable` di `AppShell` ke `Appearance` sebagai `listenPeriod` (kunci JSON `"listenPeriod"`, bawaan Bulan, dibaca lewat `parseListenPeriod`).
  - Halaman Statistik dan Profil sama-sama membaca dan menulisnya.
  - Pengaturan lama tanpa kunci ini menghasilkan Bulan.
- `profileSummary` memakai rentang itu.
  - Untuk "angka lama tetap tampil", simpan ringkasan terakhir yang bukan null, dan pakai sampai yang baru datang.
- **Foto artis teratas:**
  - setiap lingkaran memakai `knownArtist` (tembolok, tanpa jaringan) bila ada;
  - selebihnya di-resolve di latar **hanya** bila tidak hemat data dan Profil terlihat, berurutan, dengan paling banyak 8 per rentang;
  - artis tanpa foto memakai avatar inisial `ProfileAvatar` yang sudah ada.
- **Mengetuk artis** yang belum ter-resolve me-resolve saat diketuk, lalu membuka halaman artis, atau membuka Statistik bila gagal atau artis tidak bisa dibuka.
- **Memutar dari piringan lagu** memakai aksi putar yang sudah dipakai halaman Statistik untuk lagu teratas.

### Tampilan

- **Berkas baru:**
  - `ProfileIdentityCard.kt`: kartu;
  - `ProfileTopShelves.kt`: rak lagu dan artis;
  - `ProfileRules.kt`: aturan murni.
- `ProfileTab` menyusun: judul dan roda gigi, kartu, rak, lalu pengaturan dan kartu versi.
- `ListenerCard`, `ProfileListeningCard`, dan `ProfileRankings` dihapus bila tidak dipakai lagi.
- `ListeningChart` dibuat `internal`, atau diekstrak, agar bisa dipakai kartu dalam ukuran kecil, dengan tinggi sekitar 34 dp dan tanpa sumbu.
- **Ukuran mengikuti mockup A:**
  - kartu dengan sudut 24 dp;
  - foto 52 dp;
  - waktu 40 sp tebal;
  - piringan lagu 78 dp;
  - lingkaran artis 56 dp.

## Tes dan verifikasi

**Tes unit:**
- `profileTopTracks` dan `profileTopArtists`: 7 lagu menjadi 5; 12 artis menjadi 8; `null` menjadi kosong.
- `profileCardEmpty`: ringkasan nol menghasilkan true; `null` menghasilkan false; ada dengaran menghasilkan false.
- `hoursAndMinutes`: `2_486_000 ms` menjadi `(0, 41)`; `9_000_000 ms` menjadi `(2, 30)`; 0 menjadi `(0, 0)`.
- `parseListenPeriod`: `"Year"` menjadi Year; `null`, `""`, dan `"Decade"` menjadi Month.
- `AppearanceStore`: membaca dan menulis `listenPeriod` bolak-balik; JSON lama tanpa kunci menghasilkan Month.

**Di emulator `senada_jank`:**
- Profil menampilkan kartu, rak, pengaturan, lalu versi.
- Ganti ke Tahun: kartu, lagu, dan artis berubah. Buka Statistik: rentangnya Tahun. Tutup dan buka lagi aplikasi: tetap Tahun.
- Ketuk roda gigi: halaman bergulir ke Pengaturan dan pencarian terbuka.
- Ketuk piringan lagu: lagu diputar. Ketuk artis: halaman artis terbuka.
- Rentang Minggu pada data uji tanpa dengaran minggu ini: kartu nol dan rak tersembunyi.
- Hemat data aktif: membuka Profil tidak me-resolve artis lewat jaringan.
- TalkBack membaca kartu sebagai satu ringkasan.

**Kinerja:** ukur `dumpsys gfxinfo` saat menggulir Profil, sebelum dan sesudah proyek ini. Persentil ke-90 tidak boleh lebih buruk dari 10%.

## Risiko

- **Me-resolve sampai 8 artis** bisa lambat atau gagal. Avatar inisial menjadi cadangan, dan tidak ada yang menunggu hasilnya.
- **Halaman Statistik ikut membaca rentang dari pengaturan.** Perubahan ini kecil, tetapi menyentuh halaman di luar Profil.

## Diserahkan ke pembangun

- Nama fungsi composable dan pembagian berkas, selain yang disebut di atas.
- Gradien kartu dan letak tepat piringan samar, selama mirip mockup A.
- Kerangka (skeleton) saat memuat pertama kali.
- Jarak kecil yang tidak disebut, mengikuti mockup A.
