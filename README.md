<div align="center">

<img src="docs/images/logo.png" alt="Logo Senada" width="96">

# Senada

**Pemutar musik gratis untuk Android dan iPhone.**
Tanpa akun, tanpa iklan, tanpa langganan. Cari lagu apa saja, ikuti liriknya kata demi kata, lalu bagikan baris favoritmu.

[![Rilis terbaru](https://img.shields.io/github/v/release/Zeeynrs/Senada-Mobile?label=rilis&color=0E0E10)](https://github.com/Zeeynrs/Senada-Mobile/releases/latest)
[![Unduhan](https://img.shields.io/github/downloads/Zeeynrs/Senada-Mobile/total?label=unduhan&color=1f7a63)](https://github.com/Zeeynrs/Senada-Mobile/releases)
![Android dan iOS](https://img.shields.io/badge/platform-Android%20%7C%20iOS-555)
[![Lisensi GPL-3.0](https://img.shields.io/github/license/Zeeynrs/Senada-Mobile?label=lisensi&color=555)](LICENSE)

### [⬇ Unduh untuk Android](https://github.com/Zeeynrs/Senada-Mobile/releases/latest/download/Senada-Android.apk) · [Pasang di iPhone](#iphone)

<br>

<img src="docs/images/cari.png" alt="Layar Cari dengan lagu populer dari YouTube Music" width="200">
<img src="docs/images/sedang-diputar.png" alt="Layar Sedang diputar dengan piringan hitam" width="200">
<img src="docs/images/favorit.png" alt="Koleksi Favorit di Library" width="200">
<img src="docs/images/warna-aksen.png" alt="Pilihan tema dan warna aksen" width="200">

</div>

## Kenapa Senada?

### 🎵 Semua lagu YouTube Music, langsung di ponsel
- Cari lagu, artis, album, dan playlist. Beranda menampilkan lagu populer, rekomendasi, dan **Daily Mix** yang disusun dari lagu yang sering kamu putar dan favoritkan.
- Saat antrean habis, Senada **memutar lagu serupa** secara otomatis.
- **Pindahkan playlist** dari YouTube Music, Spotify, Apple Music, atau Deezer cukup dengan menempel tautannya. Tautan lagu yang dibagikan dari aplikasi lain juga langsung terbuka di Senada.
- **Unduh** lagu, playlist, atau album untuk didengar tanpa internet, atau putar file audio dari ponselmu sendiri.

### 🎤 Lirik yang ikut bernyanyi
- Lirik sinkron dengan **efek karaoke per kata**, diambil dari enam sumber (BetterLyrics, LyricsPlus, LRCLIB, NetEase, QQ Music, KuGou). Kalau hasilnya kurang pas, sumber lain bisa dipilih per lagu.
- **Terjemahan** lirik, dan **romanisasi** untuk lirik Korea, juga Jepang dan Mandarin bila sumber liriknya menyediakan.
- Lirik terlambat atau terlalu cepat? Geser waktunya per lagu.
- **Kartu lirik** *(rilis berikutnya)*: tekan lama sebuah baris, pilih hingga 4 baris, lalu bagikan sebagai gambar atau video pendek bergaya karaoke, bisa dengan suara lagunya, ke Instagram Story, WhatsApp, atau TikTok.

### 🎚️ Suara yang bisa kamu atur
- **Audio Lab** dengan equalizer dan efek suara, plus penyama volume agar lagu yang satu tidak lebih keras dari lagu berikutnya.
- **Crossfade** antarlagu, kecepatan putar, dan timer tidur.
- *(Rilis berikutnya)* Lagu yang tidak tersedia dilewati otomatis, tombol **Coba lagi** saat jaringan putus, dan **lewati bagian senyap** di Android.

### 🎨 Tampilan yang enak dilihat
- Warna aplikasi **mengikuti sampul lagu** yang sedang diputar, atau pilih sendiri dari belasan warna aksen. Tersedia tema terang dan gelap.
- Layar Sedang diputar layar penuh dengan sampul atau piringan hitam, efek kaca, dan mini player yang bisa digeser.
- **Widget layar utama** di Android dan iPhone untuk lagu yang sedang diputar dan Daily Mix.
- Tersedia dalam Bahasa Indonesia dan English.

### 🔒 Milikmu sendiri
- Tidak perlu daftar atau login. Favorit, playlist, riwayat, dan **statistik dengar** tersimpan di ponselmu.
- Cadangkan library ke satu file, lalu pulihkan di ponsel lain atau di [Senada Desktop](https://github.com/Zeeynrs/Senada).
- Di Android, versi baru bisa dipasang dari dalam aplikasi, dan unduhannya kecil karena hanya bagian yang berubah yang diunduh.

## Pasang Senada

Senada tidak ada di Play Store maupun App Store, jadi pasang langsung dari halaman ini.

### Android

1. Di ponsel Android, unduh **[Senada-Android.apk](https://github.com/Zeeynrs/Senada-Mobile/releases/latest/download/Senada-Android.apk)**.
2. Buka file yang sudah diunduh. Bila Android meminta izin, izinkan **Instal aplikasi tak dikenal** untuk browser atau aplikasi file yang dipakai, lalu kembali.
3. Ketuk **Instal**, lalu buka Senada.

Versi baru bisa dipasang dari dalam aplikasi lewat **Profil › Tentang Senada › Periksa pembaruan**.

### iPhone

Memasang di iPhone lebih repot. Apple tidak mengizinkan aplikasi dipasang langsung dari file, jadi perlu AltStore atau SideStore, dan untuk menyiapkannya perlu komputer (Windows atau Mac).

1. Siapkan AltStore di iPhone dengan [panduan AltStore untuk Windows](https://faq.altstore.io/altstore-classic/how-to-install-altstore-windows) atau [panduan AltStore untuk Mac](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos). SideStore juga bisa dipakai, dengan [panduannya sendiri](https://docs.sidestore.io/).
2. Dari [rilis terbaru](https://github.com/Zeeynrs/Senada-Mobile/releases/latest), unduh file `Senada-iPhone-…-unsigned.ipa` ke iPhone.
3. Di AltStore, buka **My Apps**, ketuk **+**, lalu pilih file `.ipa` tadi.

Dengan akun Apple gratis, Senada harus ditandatangani ulang setiap 7 hari agar tetap bisa dibuka. AltStore atau SideStore melakukannya lewat **Refresh**. Untuk AltStore, refresh hanya berjalan saat komputer dengan AltServer menyala di Wi-Fi yang sama. Langkah lengkapnya ada di [Uji di iPhone dari Windows](docs/setup.md#uji-di-iphone-dari-windows).

Di halaman rilis juga ada file `.delta` dan `.json`. File itu dipakai Senada untuk pembaruan dari dalam aplikasi dan tidak perlu diunduh.

## Tentang sumber musik

Senada memutar musik langsung dari YouTube Music di ponselmu, tanpa server Senada di tengahnya. Cara ini tidak diizinkan oleh [Ketentuan Layanan YouTube](https://www.youtube.com/static?template=terms), dan karena itulah Senada hanya dibagikan lewat halaman ini, bukan lewat Google Play atau App Store. Pertimbangannya ada di [evaluasi sumber audio](docs/superpowers/research/2026-11-21-evaluasi-sumber-audio.md).

## Untuk pengembang

Senada ditulis sekali dengan **Kotlin Multiplatform** dan **Compose Multiplatform**, lalu berjalan di Android dan iOS.

| Bagian | Teknologi |
|---|---|
| Tampilan | Compose Multiplatform |
| Logika | Kotlin Multiplatform, Coroutines, Flow |
| Jaringan | Ktor Client |
| Library lokal | SQLite lewat SQLDelight |
| Gambar | Coil |
| Audio | Media3/ExoPlayer di Android, AVPlayer di iOS |

Versi dependensi tercatat di [version catalog](gradle/libs.versions.toml). Cara membangun, menguji, dan merilis ada di [docs/setup.md](docs/setup.md). Setiap pull request diperiksa CI dengan tes Android dan iOS.

Kontribusi, laporan bug, dan ide fitur diterima lewat [Issues](https://github.com/Zeeynrs/Senada-Mobile/issues).

## Proyek terkait

- [Senada Desktop](https://github.com/Zeeynrs/Senada), versi desktop Senada
- [Mochy Music](https://github.com/realidkroo/Mochy-Music) dan [Metrolist](https://github.com/MetrolistGroup/Metrolist), yang menginspirasi sebagian fitur Senada

## Lisensi

Senada Mobile berlisensi [GNU General Public License v3.0 or later](LICENSE), hak cipta © 2026 Zeeynrs.

Rilis hingga dan termasuk versi 1.0.2 diterbitkan di bawah lisensi MIT. Kode dari [Mochy Music](https://github.com/realidkroo/Mochy-Music) (GPL-3.0) dapat diadaptasi, dan asal-usulnya dicatat pada header file terkait serta di [NOTICE.md](NOTICE.md).
