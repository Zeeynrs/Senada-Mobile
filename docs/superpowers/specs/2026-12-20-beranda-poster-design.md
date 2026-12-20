# Beranda: Lanjutkan sebagai poster penuh

Tanggal: 2026-12-20. Menggantikan bagian "Kartu Lanjutkan" dari
`2026-12-09-beranda-piringan-design.md`. Bagian lain di spesifikasi itu tetap berlaku: data
Lanjutkan, mini player, susunan bagian, dan Moods di Pencarian.

## Maksud

Pengguna tidak suka kartu Continue yang sekarang, yaitu sampul dengan piringan hitam yang mengintip
di sampingnya. Dari empat mockup (A Panggung Sampul, B Kartu Lirik, C Tumpukan Antrean, D Poster
Penuh), pengguna memilih **D**. Mockup ada di `.superpowers/brainstorm/773-1797724118/content/continue-v2.html`.

Bagian atas Home menjadi poster. Sampul lagu terakhir tampil selebar layar dan memudar ke
halaman di bawahnya. Judulnya besar di atas gambar, dan tombol putar kaca ada di kanan.

## Sasaran

- **Poster lanjutkan:**
  - Sampul selebar layar berbentuk persegi, mulai dari tepi atas layar di bawah status bar.
  - Sepertiga bawah sampul memudar ke warna latar halaman.
  - Chip kaca di kiri atas bertuliskan "LANJUTKAN · <SUMBER>", atau "LANJUTKAN" saja bila
    sumbernya tidak ada.
  - Di bagian bawah poster, di atas gambar:
    - judul besar, dua baris, dipotong dengan elipsis;
    - nama artis;
    - `GlassIconButton` putar/jeda di kanan;
    - bilah progres tipis dengan waktu berjalan di kiri dan sisa waktu (`−2:46`) di kanan.
- **Poster sambutan** (antrean kosong):
  - Poster dengan gradasi gelap, tanpa sampul.
  - Logo Senada.
  - Tulisan sambutan besar dari string yang sudah ada: `home_hero_welcome_reason` ("Welcome to
    Senada") sebagai teks besar, dan `home_hero_welcome_title` ("Start listening") di bawahnya.
    Tidak ada string baru.
  - Kolom cari kaca di bawahnya, perilakunya sama dengan `WelcomeSearchPill` sekarang.
- **Ketuk poster** membuka Now Playing, dan sampulnya terbang ke sana. Rinciannya di bagian
  "Terbang".
- **Mutu sampul:** poster meminta sampul beresolusi tinggi lewat `resizeGoogleArtwork(url, 1080)`.
  Sampul offline memakai berkas lokal seperti sekarang.

## Bukan sasaran

- Piringan di Profil (Top tracks) dan di rak Library tidak diubah.
- Tema Vinyl di Now Playing tetap ada.
- Perilaku tombol putar, data `LanjutkanState`, aturan mini player, dan urutan bagian Home tidak
  berubah.

## Anti-sasaran

- Piringan hitam masih muncul di bagian atas Home dalam keadaan apa pun.
- Sampul tampak tertarik atau gepeng, di Home maupun selama terbang.
- Teks di atas poster sulit dibaca pada sampul terang.
- Menggulir Home terasa lebih berat daripada sekarang.

## Pendekatan

Ada dua jalan:

1. **Ganti isi `LanjutkanCard` dan pakai ulang sistem terbang.** Komponen kartu tetap ada, tetapi
   isinya menjadi poster. Sistem terbang (`VinylFlight.kt`, `NowPlayingTargetState`) tetap
   dipakai, dan Home tetap melaporkan kotak sumber.
2. **Buat komponen baru dari nol.** Cara ini tidak memberi kelebihan apa pun, dan sistem terbang
   harus ditulis ulang.

Dipakai jalan 1. Pengguna menyetujui pendekatan ini.

## Desain

### Ukuran dan tata letak

- **Layar sempit** (lebar konten di bawah 600 dp):
  - Sisi sampul sama dengan lebar layar penuh, tanpa padding horizontal.
  - Teks dan kontrol berada di dalam poster, dengan padding 20 dp.
  - Poster berakhir di bawah bilah progres. Rak "Recently played" mulai sekitar 24 dp di bawahnya.
- **Layar lebar** (600 dp ke atas):
  - Sisi sampul dibatasi 420 dp dan diletakkan di kiri.
  - Judul, artis, progres, dan tombol putar disusun di kanannya, seperti baris lebar sekarang.
  - *(Keputusan Claude: pengguna tidak membahas tablet.)*
- **Status bar:** poster menembus ke belakang status bar. `HomeTopScrim` tetap dipakai seperti
  sekarang.

### Keterbacaan

Agar teks tetap terbaca di atas sampul terang, ada dua lapisan:

- Gradasi gelap di bawah poster: dari transparan pada 45% tinggi poster sampai warna latar
  halaman di dasar.
- Gradasi tipis di atas, dengan alfa sekitar 0.35, di belakang status bar dan chip.

Nilai persisnya diserahkan ke pembangun. Syaratnya, teks putih tetap terbaca pada sampul putih
polos.

### Terbang

- **Sumber terbang:** persegi sampul poster, dalam koordinat jendela.
  - Karena sampul digambar persegi, terbang ke sampul persegi Now Playing tidak gepeng.
  - Home melaporkan persegi yang sama untuk `disc` dan `sleeve` lewat `onSourceBounds` yang sudah
    ada, jadi `NowPlayingTargetState` tidak perlu diubah. *(Keputusan Claude.)*
- **Tema Standard** (`FlightKind.Cover`): tetap memakai `FlyingCover`, yang mengecil dari poster ke
  sampul Now Playing.
- **Tema Vinyl** (`FlightKind.Disc`): salinan terbang adalah `FlyingCover` yang memudar keluar
  (alfa `1 − p`), di atas `FlyingDisc` yang memudar masuk (alfa `p`), keduanya di kotak yang
  sama. Sampul seakan berubah menjadi piringan.
- **Penyembunyian:** selama terbang, untuk `FlightHidden` apa pun selain `None`, sampul poster di
  Home disembunyikan. Gradasi, teks, dan kontrol tetap terlihat.

### Yang dihapus

Bagian berikut tidak dipakai lagi di Home:

- `VinylSleeve` dan sampul-plus-piringan Home;
- `LanjutkanCoverGlow` (latar poster sudah menjadi sampul itu sendiri);
- `vinylSpins`, beserta jalur `covered` yang hanya dipakai untuk menghentikan putaran.

Hapus kode yang menjadi mati. Jangan hapus `drawCachedVinylDisc` dan `VinylDisc` bila masih
dipakai di tempat lain (terbang, Profil, Library).

## Tes dan verifikasi

**Tes unit (kotlin.test):**

- Fungsi murni ukuran poster, misalnya `posterArtworkSide(contentWidth: Dp): Dp`:
  - 360 dp menghasilkan 360 dp;
  - 800 dp menghasilkan 420 dp.
- Label chip, misalnya `lanjutkanChipLabel(source, language)`:
  - dengan sumber playlist, artis, dan album;
  - tanpa sumber, hanya "LANJUTKAN".
- Sisa waktu, misalnya `remainingLabel(positionMs, durationMs)`:
  - `91_000` dan `257_000` menghasilkan `−2:46`;
  - durasi 0 tidak membuat crash.
- Tes lama yang memakai `lanjutkanSleeveSize` atau `vinylSpins` diperbarui atau dihapus bersama
  kodenya.

**Verifikasi di emulator** (API 34, screenshot WebP kecil sebagai bukti):

- Poster dengan lagu terakhir pada sampul gelap dan sampul terang.
- Poster sambutan, setelah data aplikasi dihapus.
- Terbang ke Now Playing di tema Standard dan tema Vinyl, direkam pada animator scale 5 lalu
  dicek per frame: tidak gepeng, tanpa kedipan, dan sampul Home kembali saat panel ditutup.
- Mini player tetap tersembunyi selama poster terlihat.
- `dumpsys gfxinfo` saat menggulir Home: persentil ke-90 tidak lebih buruk dari 10% dibanding
  `main`.
- Build iOS (`compileKotlinIosSimulatorArm64`) lulus.

## Risiko

- **Sampul beresolusi rendah** (sebagian sampul YouTube berukuran 544 px) tampak agak lembut pada
  layar 1080 px. Ini sudah disebut di mockup dan diterima.
- **Kaca di atas poster:** chip dan tombol putar di atas gambar terang membuat kaca membiaskan
  gambar. Itu memang diinginkan, tetapi pastikan ikon putar tetap kontras.

## Diserahkan ke pembangun

- Nama berkas dan pembagian berkas, asalkan setiap berkas di bawah 800 baris dan setiap fungsi
  di bawah 50 baris.
- Ukuran huruf, jarak, dan radius kecil, mengikuti mockup D.
- Gradasi sambutan, asalkan gelap dan senada dengan aksen aplikasi.
