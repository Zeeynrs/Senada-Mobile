# Senada Mobile

Senada Mobile adalah aplikasi musik untuk **Android dan iOS** yang dibangun dengan **Kotlin Multiplatform dan Compose Multiplatform**. Aplikasi ini sedang disiapkan untuk beta komunitas.

Kode sumber tersedia di [Zeeynrs/Senada-Mobile](https://github.com/Zeeynrs/Senada-Mobile).

## Status

Senada sudah bisa mencari dan memutar lagu dari YouTube Music serta menampilkan sampul dan lirik sinkron dari LRCLIB. Audio tetap berjalan di latar belakang, dengan kontrol di layar kunci pada kedua platform dan di notifikasi media pada Android. Antrean tersimpan saat aplikasi ditutup. Mode ulangi dan acak, favorit, playlist lokal, serta riwayat juga sudah tersedia.

Saat antrean habis, Senada melanjutkan dengan lagu serupa dari radio YouTube Music, dan radio juga bisa dimulai dari menu ⋯ sebuah lagu. Lagu yang tidak tersedia dilewati otomatis paling banyak tiga kali berturut-turut, sedangkan saat koneksi bermasalah lagu tidak dilewati dan tombol **Coba lagi** muncul. Lagu berikutnya dimuat lebih awal sehingga pergantian lagu tanpa jeda, dengan crossfade opsional. Volume lagu disamakan memakai data kenyaringan YouTube Music, dan kecepatan putar bisa diatur dari 0,5× hingga 2×. Lagu, playlist, album, dan favorit bisa diunduh untuk didengar offline dari Library › Unduhan. Semua pilihan ini ada di kartu **Pemutaran** pada tab Pengaturan.

- **Hanya Android.** Lewati bagian senyap dan cache audio stream (512 MB, yang paling lama tidak diputar dihapus lebih dulu). Di iOS, lagu offline memakai Unduh.
- **iOS belum diuji di iPhone.** Dua jalur AVPlayer untuk crossfade, kecepatan putar, dan folder unduhan baru diperiksa lewat build CI.

- **Emulator Android di CI.** Uji dengan lagu contoh mencakup pemutaran saat layar mati, perpindahan otomatis, kontrol media sistem, dan penggeseran posisi saat dijeda. [Hasil uji emulator Android](https://github.com/Zeeynrs/Senada-Mobile/pull/14)
- **iPhone fisik.** Pencarian dan pemutaran YouTube Music, kontrol layar kunci, sampul, pemulihan antrean, lirik sinkron, ulangi dan acak, serta favorit, playlist, dan riwayat sudah diuji. [YouTube Music](https://github.com/Zeeynrs/Senada-Mobile/pull/9) · [Sampul](https://github.com/Zeeynrs/Senada-Mobile/pull/10) · [Antrean](https://github.com/Zeeynrs/Senada-Mobile/pull/11) · [Lirik](https://github.com/Zeeynrs/Senada-Mobile/pull/12) · [Ulangi dan acak](https://github.com/Zeeynrs/Senada-Mobile/pull/15) · [Library](https://github.com/Zeeynrs/Senada-Mobile/pull/16)
- **Cadangan library.** Ekspor dan impor library dalam format Senada Desktop versi 1 tersedia di tab **Pengaturan**, dengan ringkasan sebelum impor diterapkan. Format dan aturan penggabungan tercakup dalam tes otomatis; pemilih file dan pertukaran dengan Senada Desktop belum diuji di iPhone fisik. [Lapisan data](https://github.com/Zeeynrs/Senada-Mobile/pull/18) · [Layar ekspor dan impor](https://github.com/Zeeynrs/Senada-Mobile/pull/20)

## Sumber audio dan distribusi

Senada mengakses YouTube Music langsung dari ponsel tanpa server Senada. Cara akses ini tidak diizinkan oleh Ketentuan Layanan YouTube. Karena itu, distribusi Senada Mobile hanya melalui sideload (APK langsung di Android dan IPA lewat AltStore di iOS), di luar Google Play dan App Store. [Evaluasi sumber audio](docs/superpowers/research/2026-11-21-evaluasi-sumber-audio.md) · [Ketentuan Layanan YouTube](https://www.youtube.com/static?template=terms)

## Memasang untuk pengujian

- **Android.** Pasang APK debug dari artefak **Mobile checks** atau buat dan pasang APK dari kode sumber. [Panduan Android](docs/setup.md#android) · [Pemeriksaan di GitHub](docs/setup.md#pemeriksaan-di-github)
- **iOS.** Pasang IPA uji di iPhone fisik lewat AltStore atau jalankan aplikasi di simulator melalui Xcode di Mac. [Uji di iPhone dari Windows](docs/setup.md#uji-di-iphone-dari-windows) · [Panduan iOS](docs/setup.md#ios)

## Rencana pengembangan

- [Rencana implementasi Senada Mobile](docs/superpowers/plans/2026-11-18-senada-mobile.md) — arsitektur, delapan tahap pengerjaan, pengujian, dan kriteria selesai.
- [Studi Mochy Music dan Metrolist](docs/superpowers/research/2026-11-18-mochy-metrolist-lessons.md) — temuan dari kode sumber dan usulan yang relevan untuk Senada.

## Teknologi

| Bagian | Teknologi |
|---|---|
| Tampilan bersama | Compose Multiplatform |
| Logika fitur | Kotlin Multiplatform, Coroutines dan Flow |
| Jaringan | Ktor Client 3.3.3 |
| Library lokal | SQLite melalui SQLDelight 2.2.1 |
| Sampul | Coil Multiplatform 3.3.0 |
| Lirik | LRCLIB |
| Audio Android | Media3/ExoPlayer |
| Audio iOS | AVPlayer |
| Build iOS | Mesin macOS, termasuk layanan CI |

Versi dependensi lainnya tercatat di [version catalog](gradle/libs.versions.toml).

## Target beta pertama

- [x] Pencarian lagu dan hasil berhalaman dari YouTube Music.
- [x] Pemutar, antrean tersimpan, ulangi, acak, serta kontrol media sistem saat layar terkunci.
- [x] Favorit, playlist lokal, dan riwayat.
- [x] Lirik sinkron per baris.
- [x] Tema terang dan gelap yang mengikuti pengaturan sistem.
- [x] Warna tema yang mengikuti sampul lagu, dengan transisi halus saat lagu berganti.
- [x] Ekspor dan impor cadangan library yang kompatibel dengan Senada Desktop (uji di perangkat masih berjalan).
- [ ] Impor satu file audio lewat pemilih dokumen.

## Langkah berikutnya

1. Uji layar cadangan di iPhone dan Android, termasuk pertukaran data dengan Senada Desktop.
2. Uji crossfade, kecepatan putar, dan unduhan offline di iPhone fisik.
3. Uji sesi pemutaran panjang, kestabilan, dan performa dengan build rilis di perangkat Android dan iPhone fisik.
4. Bagikan build beta lewat sideload ke komunitas kecil setelah memastikan pembaruan mempertahankan data pengguna.

## Proyek terkait

- [Senada Desktop](https://github.com/Zeeynrs/Senada)
- [Mochy Music](https://github.com/realidkroo/Mochy-Music)
- [Metrolist](https://github.com/MetrolistGroup/Metrolist)

## Lisensi

Repositori ini menggunakan [MIT License](LICENSE). Informasi asal dan lisensi proyek pembanding tercatat dalam dokumen studi.
