# Halaman detail: sampul penuh

Tanggal: 2026-12-13 · Status: desain, menunggu persetujuan
Bergantung pada: `2026-12-09-fondasi-liquid-glass-design.md` (gelap saja, kaca, dock; di main lewat #130, #137, #138) dan `2026-12-09-beranda-piringan-design.md` (Beranda tanpa padding tepi untuk "Lanjutkan"; di main lewat #131, #139).

## Maksud

Halaman artis, album, dan playlist masih memakai kartu lama: sampul 184 dp di tengah kartu, tombol M3, dan baris tombol kembali teks. Halaman ini satu-satunya bagian penting yang belum ikut desain ulang gelap dan kaca.

Pengguna memilih **mockup A, "Sampul penuh"** (`.superpowers/brainstorm/3049-1797170664/content/detail.html`, pilihan A). Gayanya seperti Apple Music:
- sampul album, atau foto artis, memenuhi bagian atas layar dan memudar ke latar;
- judul ada di bawah sampul;
- tombol kaca untuk Putar dan Acak;
- tombol kembali melayang;
- daftar lagu langsung di bawah, tanpa kartu.

Pengguna juga memilih agar **Favorit dan playlist milik sendiri** di Pustaka memakai gaya A. Cara membangunnya juga dipilih pengguna: **pilihan 1**.
- Satu hero bersama untuk koleksi lagu, ditambah satu hero artis.
- Halaman detail berjalan dari tepi ke tepi seperti Beranda.
- Bar judul kaca saat menggulir ada di shell.
- Satu PR.

## Sasaran

### Halaman yang berubah

| Halaman | Sekarang | Hero baru |
|---|---|---|
| Album katalog (`albumDetailScreen`) | `CollectionHeader` | `CoverHero` |
| Playlist katalog, termasuk Mix YouTube dan Daily Mix (`PlaylistCatalogPage`) | `CollectionHeader` | `CoverHero` |
| Playlist milik sendiri yang dibuka di Pustaka (`playlistsTab` dengan playlist terbuka, `LibraryViews.kt`) | `CollectionHeader` | `CoverHero` |
| Favorit di Pustaka (`favoritesTab`) | `CollectionHeader` | `CoverHero`, varian Favorit |
| Artis (`artistDetailScreen`) | `CollectionTopBar` + `ArtistHeroCard` | `ArtistHero` |

Setelah ini `CollectionHeader`, `CollectionCoverTile`, `CollectionActionRow`, `CollectionTopBar`, `ArtistHeroCard`, dan `AlbumArtistChip` tidak dipakai lagi dan dihapus. `CollectionBackButton` tetap ada karena dipakai `MoodCatalogPage`. `CollectionPlayButtons` tetap ada bila masih dipakai `CompactCollectionHeader` (Riwayat, Offline, Impor).

### Tepi ke tepi

Untuk album, playlist katalog, artis, dan playlist milik sendiri:
- **Bagian atas:** halaman tidak memakai inset status bar dan padding atas daftar, seperti Beranda. Sampul mulai dari tepi atas layar, di bawah status bar.
- **Tepi kiri dan kanan:** hanya item hero yang keluar dari padding samping. Item lain (daftar lagu, bagian artis, kartu status) tetap memakai padding samping 16 dp yang ada sekarang. *(Keputusan Claude: lebih kecil dari cara Beranda, yang membuat padding nol dan memberi padding di tiap item.)*
- **Status bar:** gradasi gelap tipis menutupinya agar ikon jam dan baterai tetap terbaca di atas sampul yang terang. Tingginya status bar ditambah 24 dp, dengan alpha 0,35 di atas memudar ke 0. *(Keputusan Claude.)*

**Favorit** adalah bagian di bawah toolbar Pustaka dan chip filter yang lengket. Karena itu heronya tetap di bawah chip dan tidak masuk ke bawah status bar. Hanya lebar penuhnya yang keluar dari padding samping. *(Keputusan Claude: memindahkan Favorit menjadi halaman sendiri akan mengubah navigasi Pustaka.)*

### `CoverHero`: album, playlist, Favorit

Dari atas ke bawah:

1. **Sampul.**
   - **Ukuran dan posisi:** lebar layar penuh. Tingginya `min(lebar, 0,52 × tinggi layar)`, dengan crop di tengah.
   - **Pudar:** 45% bagian bawah memudar ke warna latar, tanpa blur.
   - **Gambar:** diminta pada 1080 px lewat `resizeGoogleArtwork`, atau 544 px bila hemat data aktif. URL bukan Google tidak diubah. Selama gambar besar dimuat, sampul dari route (yang sudah ada di cache) tampil dulu. *(Keputusan Claude.)*
   - **Tanpa sampul:** gradasi dari `surfaceContainerHigh` ke latar, dengan ikon pengganti 96 dp di tengah (Album, atau Library untuk playlist), alpha 0,5.
   - **Playlist milik sendiri:** sampulnya sampul lagu pertama (seperti sekarang). Bila playlist kosong, dipakai ikon pengganti.
   - **Favorit:** tidak memakai gambar, tetapi gradasi dari `SenadaPalette.Favorite` (alpha 0,55 di atas) ke latar, dengan hati besar 96 dp. Tingginya `0,6 × lebar`, karena tidak ada status bar di atasnya.
2. **Tombol atas**, dalam lingkaran kaca 44 dp (sasaran sentuh 48 dp), dengan jarak 12 dp dari tepi di bawah status bar.
   - **Kiri: kembali.** Ada di semua halaman kecuali Favorit, yang tidak punya tombol kembali karena merupakan bagian Pustaka. Untuk playlist milik sendiri, tombol ini menutup playlist, seperti `onClose` sekarang.
   - **Kanan: unduh dan ⋯.** Tombol unduh (`CollectionDownloadIconButton`, dengan cincin progres) muncul bila ada pengontrol unduhan. Tombol ⋯ membuka `OverflowActionSheet` yang sama dengan isi `collectionMenuItems` yang sama.
   - **Favorit:** kedua tombol kanan ini ada di sudut kanan atas hero.
   - **Saat menggulir:** semua tombol ini ikut bergulir bersama hero.
3. **Judul**, di tengah: 24 sp ExtraBold, paling banyak 2 baris, dengan semantik heading. Judul menimpa bagian sampul yang memudar. Posisinya ditentukan pembangun, asalkan bagian bawah teks tidak pernah menimpa area sampul yang masih terang.
4. **Baris nama**, di tengah: 14 sp Bold.
   - **Album:** nama artis utama, berwarna aksen sampul. Warnanya `loadArtworkAccent` lalu `accessibleAccent` terhadap latar, atau putih 80% bila tidak ada. Bila ada `artistId`, mengetuknya membuka halaman artis (menggantikan `AlbumArtistChip`).
   - **Playlist katalog:** `owner` bila ada, berwarna putih 70% dan tidak bisa diketuk.
   - **Playlist sendiri dan Favorit:** tidak ada baris ini.
5. **Baris keterangan**, 12 sp, alpha 0,55. Isinya teks meta yang sudah ada (`albumCollectionMeta`, `youTubePlaylistCollectionMeta`, `playlistCollectionMeta`, `favoritesCollectionMeta`), dengan label jenis (eyebrow sekarang) di depannya bila meta belum memuatnya.
   - **Nama yang sudah tampil di baris nama dibuang dari baris ini:** artis untuk album, `owner` untuk playlist katalog.
   - **Contoh:** "Album · 2025 · 11 lagu, 42 mnt".
6. **Putar dan Acak**: dua tombol kaca sama lebar, tinggi 48 dp, jarak 10 dp, di dalam padding samping 16 dp.
   - **Teks:** "Putar" (`action_play`) dengan ikon play. Saat koleksi itu sedang diputar (`isPlaying`), teksnya "Jeda" (`action_pause`) dengan ikon jeda. Tombol kedua "Acak" (`action_shuffle`) dengan ikon acak.
   - **Nonaktif** bila tidak ada lagu: isi dengan alpha 0,38, tidak bisa diketuk.
   - **Deskripsi aksesibilitas:** sama dengan sekarang (`a11y_play_track`/`a11y_pause_track` dan `a11y_shuffle_play` bersama judul).
7. **Di bawah tombol**, dalam padding samping dan urutan yang sama seperti sekarang:
   - kartu status unduhan (`CollectionDownloadStatusCard`);
   - chip Ubah urutan (playlist sendiri);
   - catatan simpan dan teks terpotong (playlist katalog).

   Dialog unduhan, ganti nama, dan hapus tetap sama.

**Item daftar.** Hero tetap satu item daftar, seperti header sekarang, karena status dialog unduhan hanya hidup di satu item. Hero melaporkan letak bawah judulnya, diukur dari atas item, ke shell. Aturan bar judul memakai letak itu. *(Keputusan Claude.)*

**Layar lebar dan lanskap** (lebar ≥ 600 dp, atau lebar lebih besar dari tinggi layar):
- **Sampul:** digambar sebagai persegi setinggi hero, di tengah. Ruang di kiri dan kanannya diisi warna aksen sampul dengan alpha 0,25, memudar ke latar, sehingga sampul tidak terpotong menjadi strip tipis.
- **Tinggi hero:** `min(lebar, 0,52 × tinggi layar)`, paling kecil 200 dp.
- **Artis:** foto juga digambar seperti itu, dengan crop berpusat di atas di dalam perseginya.

*(Keputusan Claude.)*

Daftar lagu di bawahnya tidak berubah: `CatalogTrackRow` untuk katalog dan `trackList` untuk Pustaka. Judul bagian "Daftar lagu" dengan jumlah lagu di album dan playlist katalog dihapus, karena jumlahnya sudah ada di baris keterangan. *(Keputusan Claude, mengikuti mockup.)*

### `ArtistHero`

1. **Foto.**
   - **Ukuran dan posisi:** lebar penuh, tinggi `min(lebar × 1,05, 0,55 × tinggi layar)`, dengan crop berpusat di atas (`Alignment.TopCenter`) agar wajah tidak terpotong.
   - **Pudar:** sama dengan `CoverHero`.
   - **Tanpa foto:** gradasi dengan ikon orang 96 dp.
   - **Ukuran gambar:** sama dengan `CoverHero`.
2. **Tombol kembali** kaca di kiri atas. Tidak ada ⋯, karena halaman artis tidak punya menu.
3. **Nama**, di kiri bawah, menimpa foto yang memudar: 32 sp ExtraBold, paling banyak 2 baris, heading. Di bawahnya pendengar bulanan (12 sp, alpha 0,55), bila ada.
4. **Tombol putar kaca bundar 56 dp** di kanan, sejajar dengan nama. Tombol ini memutar lagu populer seperti tombol Putar sekarang, dengan deskripsi `catalog_artist_play_top_a11y`.
5. **Di bawah nama:**
   - **Ikuti:** pil kaca dengan teks "Ikuti" atau "Diikuti" dan logika `artistFollowControlState`/`toggleFollowArtist` yang sudah ada.
   - **Acak:** lingkaran kaca 40 dp (sasaran 48 dp) dengan deskripsi `catalog_artist_shuffle_top_a11y`.
6. **Font besar** (`fontScale ≥ 1,5`): tombol putar pindah ke baris Ikuti dan Acak, agar nama punya seluruh lebar.

Bagian di bawahnya (Lagu populer, Album populer, Album terbaru, kosong, galat) tetap sama, dengan satu perubahan: **lagu populer tidak lagi di dalam `SenadaCard`**. Baris-barisnya, beserta baris "lihat semua", berdiri langsung di halaman tanpa garis pemisah, dengan jarak antarbaris sama seperti daftar lagu album.

### Kaca di dalam hero

Tombol kaca di hero berada di dalam daftar yang menjadi sumber kaca shell, jadi tidak bisa membiaskan daftar itu sendiri. Pola yang dipakai sama dengan kartu Lanjutkan:
- hero membuat `LiquidState` sendiri (`rememberLiquidState()` bila `look.glass`);
- lapisan sampul atau foto ditandai `liquefiable` ke state itu;
- tombol-tombol memakai state itu lewat `CompositionLocalProvider(LocalLiquidState provides …)`.

Bila kaca mati, tombol memakai isian solid putih 12% dengan garis tepi, seperti fallback `GlassPanel` sekarang.

### Bar judul saat menggulir

Saat judul hero sudah tergulir ke belakang bagian atas layar, sebuah bar kaca muncul di shell, tetap di atas. Bar ini ada di album, playlist katalog, artis, dan playlist sendiri, tetapi tidak di Favorit, karena di sana chip filter sudah lengket di atas.
- **Isi:** tombol kembali kaca 44 dp di kiri dan judul halaman satu baris (15 sp Bold, dipotong) dalam pil kaca, di bawah status bar.
- **Kapan tampil:** bila bawah judul hero sudah tergulir ke atas melewati bawah bar (status bar + 56 dp), atau bila item hero sudah tidak terlihat. Bar memudar masuk dan keluar dalam 180 ms, atau langsung bila animasi mati.
- **Data:** judul dan aksi kembali diambil shell dari yang sudah diketahuinya (`currentCatalogRoute.label` atau nama playlist yang terbuka, `navigator.back()` atau penutupan playlist). Bar tidak punya tombol ⋯. *(Keputusan Claude: menu tiap halaman tinggal di hero, agar shell tidak perlu membawa menu dan dialog tiap halaman.)*
- **Gradasi status bar** tetap tampil di bawah bar.

### Memuat dan galat

Hero langsung tampil dari data route (judul, sampul, subjudul), lalu diperbarui saat detail datang. Skeleton dan kartu galat tetap di bawah hero, seperti sekarang.

## Bukan sasaran

- **Halaman lain:** halaman Mood, header ringkas Riwayat, Offline, dan Impor (`CompactCollectionHeader`), hasil pencarian, Beranda, dan Profil.
- **Isi dan perilaku:** isi menu ⋯, logika unduhan, simpan playlist, urutan ulang, mengikuti artis, dan cara memutar.
- **Piringan:** tidak ada piringan di hero. Itu pilihan B, yang tidak dipilih.
- **Blur dan efek lain:** tidak ada blur pada sampul, dan tidak ada animasi parallax atau perbesaran saat menarik ke bawah.

## Anti-sasaran

- Lagu pertama tertutup tombol atau bar, atau tidak bisa dicapai.
- Teks putih tidak terbaca di atas sampul yang terang.
- Item selain hero ikut keluar dari padding samping.
- Gulir terasa berat karena gambar 1080 px. Gambar dimuat sekali per halaman dan tidak dihitung ulang saat menggulir.

## Pendekatan yang dipertimbangkan

1. **Tepi ke tepi seperti Beranda, satu PR** (dipilih pengguna). Hero bersama dan hero artis, shell memperlakukan halaman detail seperti Beranda di bagian atas, dan bar judul di shell.
2. **Sampul tetap di dalam padding**, sebagai kartu besar membulat. Lebih sederhana, tetapi tidak sesuai mockup A.
3. **Seperti 1, dalam dua PR** (koleksi dulu, artis kemudian). Ulasan lebih kecil, tetapi tampilan antarhalaman tidak seragam sementara, dan perlu dua putaran perangkat.

## Diserahkan ke pembangun

- **Kode:** nama berkas dan fungsi kecil di dalam hero, cara hero keluar dari padding samping (misalnya modifier `layout` yang melebarkan ukuran ukur dan menggeser penempatan), dan cara shell mengetahui halaman mana yang tepi ke tepi.
- **Uji:** fungsi murni untuk tinggi hero, ukuran gambar menurut hemat data, kapan bar judul tampil, dan isi baris nama serta keterangan.
- **Bukti:** tangkapan layar emulator dalam WebP kecil (sekitar 540 px, ≤150 KB) untuk album, playlist, artis, Favorit, dan bar judul.
