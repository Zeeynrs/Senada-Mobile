# Menjalankan Senada Mobile

Kedua platform membuka `SenadaApp()`. Saat kolom cari kosong, layar menampilkan dua lagu katalog contoh yang ikut di dalam aplikasi. Ketik judul atau artis untuk mencari di YouTube Music (perlu internet). Pilih **Tambah** dua kali pada lagu yang sama, lalu **Hapus** salah satu entri. Satu entri tetap ada. Antrean disimpan di penyimpanan lokal aplikasi dan dipulihkan saat Senada dibuka kembali.

## Struktur kode

| Lokasi | Tanggung jawab |
|---|---|
| `composeApp/src/commonMain/kotlin/senada/model` | Metadata dan ID lagu. Dua entri antrean boleh merujuk ke ID lagu yang sama. |
| `composeApp/src/commonMain/kotlin/senada/catalog` | Katalog contoh, kontrak pencarian berhalaman dan resolusi alamat audio, serta `catalog/youtube` untuk pencarian dan alamat audio YouTube Music lewat Innertube. |
| `composeApp/src/commonMain/kotlin/senada/playback` | Model antrean dan ID per entri, serta `PlaybackController` yang memiliki antrean dan pemutaran selama proses aplikasi berjalan. |
| `composeApp/src/commonMain/kotlin/senada/library`, `composeApp/src/commonMain/sqldelight` | Library lokal di SQLite (SQLDelight) menyimpan favorit, playlist, riwayat 200 lagu, hitungan putar 30 hari (skema versi 4), dan item tersimpan. Beranda memakai hitungan putar. Favorit, Playlist, dan Riwayat ada di tab Library (`app/LibraryViews.kt`). |
| `composeApp/src/commonMain/kotlin/senada/backup` | Backup library dalam format Senada desktop (`format` 1): ekspor, impor gabung dengan pratinjau, tanpa pengaturan desktop. Layarnya di tab **Pengaturan** (`app/SettingsViews.kt`, pemilih file di `BackupFiles.*.kt`). |
| `composeApp/src/commonMain/kotlin/senada/app` | Layar Compose, data contoh dan `SenadaSources` (klien HTTP, katalog dan resolver bersama). Layar membaca status dari `PlaybackController`, bukan memiliki pemutar sendiri. |
| `composeApp/src/androidMain`, `composeApp/src/iosMain` | Titik masuk platform, adapter ExoPlayer dan AVPlayer, `PlaybackService` (MediaSession Android), serta Now Playing dan kontrol layar kunci iOS. |
| `iosApp` | Host SwiftUI dan spesifikasi proyek Xcode. |
| `composeApp/src/commonTest` | Tes Kotlin yang sama dijalankan melalui Android unit test atau simulator iOS. |

Konfigurasi awal memakai Kotlin 2.2.21, Compose Multiplatform 1.9.3, Android Gradle Plugin 8.9.2, Gradle 8.11.1 dan JDK 17. Target awalnya Android API 26+ dan iOS 16+. ID aplikasi pengembangan di kedua platform adalah `io.github.zeeynrs.senada`. Konfirmasikan ID dan tim sebelum menandatangani build komunitas. [Matriks kompatibilitas Kotlin](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html)

## Android

Siapkan JDK 17, Android SDK Platform 35, Android SDK Build-Tools 35.0.0 dan Platform-Tools. Arahkan `JAVA_HOME` ke JDK 17 dan `ANDROID_HOME` ke SDK, atau atur SDK melalui Android Studio. Jalankan dari root repo.

```sh
./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug
```

APK debug berada di `composeApp/build/outputs/apk/debug/composeApp-debug.apk`. Dengan satu emulator atau perangkat Android tersambung melalui ADB, jalankan:

```sh
./gradlew :composeApp:installDebug
adb shell am start -n io.github.zeeynrs.senada/senada.platform.MainActivity
```

## iOS

Gunakan Mac Apple Silicon dengan JDK 17, Xcode 26.0.1, runtime simulator iOS yang terpasang dan XcodeGen. Pilih Xcode tersebut lewat `xcode-select` atau `DEVELOPER_DIR`. Dari root repo:

```sh
xcodegen generate --spec iosApp/project.yml
./gradlew :composeApp:iosSimulatorArm64Test
xcodebuild -project iosApp/Senada.xcodeproj -scheme Senada \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

Untuk membuka aplikasinya, jalankan `open iosApp/Senada.xcodeproj`, pilih simulator iPhone lalu tekan **Run**. Xcode memanggil Gradle untuk membangun framework Kotlin dari source. Edit `iosApp/project.yml` dan jalankan XcodeGen kembali saat konfigurasi proyek berubah. Untuk iPhone fisik, pilih tim signing dan provisioning di Mac atau siapkan proses signing untuk build perangkat. [Integrasi Gradle dengan Xcode](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html)

### Uji di iPhone dari Windows

1. Dari tab **Actions**, jalankan workflow [iPhone test build](../.github/workflows/ios-device.yml) lewat **Run workflow**. Buka hasil run, unduh artefak `Senada-iPhone-unsigned-<nomor>` dari **Artifacts**, dan ekstrak `Senada-unsigned.ipa`. Artefak disimpan selama 14 hari.
2. Ikuti [panduan AltStore Classic untuk Windows](https://faq.altstore.io/altstore-classic/how-to-install-altstore-windows) untuk menyiapkan AltServer, AltStore, dan Developer Mode di iPhone. Di AltStore, buka **My Apps**, ketuk **+**, lalu pilih file `.ipa` yang sudah disalin ke iPhone. Cara lain dari PC: sambungkan iPhone, tahan **Shift** sambil mengklik ikon AltServer di tray, pilih **Sideload .ipa…**, lalu pilih file `.ipa`. AltStore menandatangani paket saat memasangnya. Dengan akun Apple gratis, refresh diperlukan setiap 7 hari. [Panduan refresh](https://faq.altstore.io/altstore-classic/your-altstore)
3. Buka Senada dan uji tambah serta hapus entri antrean. Buat run baru atau jalankan ulang run yang sama untuk mendapatkan nomor build berikutnya. Pasang IPA baru dengan akun dan bundle ID yang sama tanpa menghapus Senada terlebih dahulu, lalu cek bahwa Senada dapat dibuka kembali dan antreannya tetap ada.

## Navigasi

Navigasi bawah menampilkan tiga tab, **Beranda**, **Library**, dan **Profil**, dengan tombol **Cari** di sampingnya. Saat pengguna menggulir ke bawah, ketiga tab diringkas menjadi satu tombol dan mini player berpindah ke baris yang sama. Gulir balik atau ketuk tombol navigasi untuk menampilkan semua tab lagi. Ketuk mini player untuk membuka **Sedang diputar**, yang memuat kontrol, lirik, dan antrean. Tombol kembali Android menutup Sedang diputar lebih dulu, lalu daftar Paling sering diputar atau detail playlist yang terbuka, lalu kembali ke Beranda sebelum keluar dari aplikasi. Di iPhone, Sedang diputar ditutup lewat tombol panah turun.

## Uji Beranda

1. Sebelum ada pemutaran, Beranda menampilkan **Mulai dengarkan**. Tekan **Cari lagu** untuk membuka tab Cari.
2. Putar beberapa lagu dari antrean. Lagu dengan hitungan tertinggi dalam 30 hari terakhir tampil di atas. Tekan **Lihat** untuk membuka **Paling sering diputar** dan **Putar semua** untuk memutar daftar itu. Melanjutkan lagu dari jeda tidak menambah hitungan.
3. Buat playlist berisi lagu dan tekan **Putar semua** pada playlist itu tiga kali. Kembali ke Beranda. Playlist tampil di atas dengan sampul lagu pertamanya. **Lihat** membuka detail playlist di Library. Menghapus playlist itu atau semua entrinya mengembalikan hero ke lagu teratas atau sambutan.
4. Gulir ke **Baru diputar** dan **Playlist kamu**. Kartu **Favorit** membuka Library › Favorit, kartu lagu langsung memutar lagu, dan kartu playlist membuka detailnya. Ulangi dengan skala font 200% dan cek teks serta tombol dapat dibaca dan dijangkau.

Hitungan tersimpan di perangkat selama 30 hari dan tidak ikut backup. Migrasi ke skema versi 4 mempertahankan isi library sebelumnya.

## Uji audio contoh

1. Di tab **Pengaturan**, gulir ke bagian **Pengembang** dan tekan **Putar lokal**. Sampel *Selepas Hujan* selama 12 detik ikut di dalam aplikasi.
2. Saat audio terdengar, tekan **Jeda** di mini player, lalu **Putar lokal** lagi. Audio melanjutkan dari posisi terakhir.
3. Dengan koneksi internet aktif, tekan **Putar HTTPS**. Aplikasi memulai sampel yang sama dari awal. Setelah selesai, tekan **Putar HTTPS** lagi untuk mengulang dari awal.

Kedua lagu contoh berformat AAC-LC dalam `.m4a`. Versi HTTPS merujuk ke salinan *Selepas Hujan* yang dipatok ke commit di repo. Audio tetap berjalan saat aplikasi masuk latar belakang atau layar dikunci.

Untuk memeriksa pemutaran antrean, tambahkan *Selepas Hujan* dan *Sebelum Pagi*. Tekan **Putar** pada entri pertama, lalu gunakan **Berikutnya** dan **Sebelumnya** untuk berpindah lagu. Setelah lebih dari 3 detik diputar, **Sebelumnya** kembali ke awal lagu yang sama; tekan sekali lagi dalam 3 detik pertama untuk pindah ke entri sebelumnya. Geser bilah progres saat memutar dan saat dijeda. Saat dijeda, audio harus tetap diam sampai ditekan **Putar**. Biarkan entri pertama selesai untuk memeriksa bahwa putar otomatis berlanjut ke entri kedua. Tekan **Hapus** pada entri yang sedang diputar untuk mengakhiri pemutarannya.

Untuk memeriksa pemulihan, jeda lagu di tengah, tutup aplikasi sepenuhnya, lalu buka Senada kembali. Cek bahwa urutan antrean, entri terpilih, dan posisi jeda kembali tanpa audio berbunyi. Tekan **Putar** dan pastikan lagu berlanjut dari posisi jeda tadi.

## Uji library

1. Di tab **Cari**, buka menu **⋯** pada sebuah lagu, lalu pilih **Tambah ke favorit**. Lagu itu mendapat tanda ♥ di semua daftar dan muncul di **Library › Favorit**, yang juga bisa dibuka lewat kartu **Favorit** di Beranda.
2. Dari menu **⋯**, pilih **Playlist baru…**, beri nama, lalu tambahkan lagu lain ke playlist yang sama lewat **Tambah ke <nama>**. Lagu yang sama boleh ditambahkan dua kali.
3. Di **Library › Playlist**, buka playlist itu. Ubah urutan lewat **Pindah ke atas**/**Pindah ke bawah**, hapus satu entri, lalu **Ganti nama**. **Putar semua** menambahkan seluruh lagu ke akhir antrean dan memutar yang pertama.
4. Putar dua lagu dari antrean. Keduanya muncul di **Library › Riwayat**, terbaru di atas. Menjeda lalu melanjutkan lagu tidak menambah riwayat.
5. Tutup aplikasi sepenuhnya lalu buka lagi. Favorit, playlist dan riwayat tetap ada, termasuk tanpa internet.

## Uji riwayat pencarian

1. Di tab **Cari**, ketik `tulus` lalu tekan tombol cari di keyboard. Kosongkan kolom cari: `tulus` muncul di **Pencarian terakhir**.
2. Ketik `nadin`, tunggu hasilnya, lalu tekan **Tambah** pada satu lagu. Pencarian ini ikut tercatat di atas `tulus`. Ketikan yang hanya ditunggu hasilnya tanpa dipakai tidak dicatat.
3. Ketuk satu baris riwayat untuk mencarinya lagi, **×** untuk menghapus satu baris, dan **Hapus riwayat** untuk mengosongkan semuanya. Riwayat menyimpan 12 pencarian terakhir dan tetap ada setelah aplikasi dibuka ulang; memperbarui dari versi sebelumnya tidak menghapus favorit, playlist, atau riwayat lagu.

## Uji impor file audio

1. Di **Library › File impor**, tekan **Impor file audio** dan pilih satu lagu dari ponsel (misalnya `.m4a` atau `.mp3` di Files/Unduhan). Senada menyalinnya ke penyimpanan aplikasi, menampilkannya di **File impor**, dan menambahkannya ke antrean. Judul, artis, dan durasi diambil dari metadata file bila tersedia. Jika judul kosong atau metadata tidak terbaca, Senada memakai nama file sebagai judul. Ukuran file juga ditampilkan setelah impor.
2. Putar lagu itu, kunci layar, dan pastikan kontrol layar kunci bekerja seperti lagu lain. Lirik tidak dicari untuk file impor.
3. Tambahkan lagu impor ke favorit atau playlist lewat menu **⋯**, tutup aplikasi, buka lagi, lalu putar dari library. Lagu tetap bisa diputar karena yang dipakai adalah salinannya.
4. Hapus atau pindahkan file aslinya di ponsel; lagu di Senada tetap bisa diputar. Ekspor backup tidak membawa lagu impor karena backup tidak berisi file audio.

## Uji backup

1. Di tab **Pengaturan**, tekan **Ekspor backup** lalu simpan file ke Files/iCloud Drive (iPhone) atau penyimpanan/Drive (Android). Nama bawaannya `Senada backup <tanggal>.json`.
2. Tekan **Impor backup** dan pilih file yang sama. Karena isinya sudah ada, muncul **Tidak ada yang baru** dan tidak ada yang berubah.
3. Salin backup dari Senada desktop (menu backup di Pengaturan desktop) ke ponsel, lalu impor. Ringkasan menampilkan jumlah favorit, playlist, lagu, item tersimpan dan riwayat yang akan ditambahkan, serta entri yang dilewati (file lokal desktop atau sumber selain YouTube Music). Tekan **Terapkan**, lalu cek tab Favorit, Playlist dan Riwayat. Playlist yang sudah ada di ponsel tetap memakai nama dan urutannya.
4. Buka file ekspor ponsel di Senada desktop lewat restore **merge**. Favorit, playlist dan riwayat dari ponsel muncul di desktop; pengaturan desktop tidak berubah.

## Uji YouTube Music

Pencarian dan pemutaran YouTube Music berjalan langsung dari ponsel tanpa server Senada. Alamat audionya (AAC dalam MP4) terikat ke IP ponsel dan berlaku sekitar 6 jam. Cara ini tidak diizinkan Ketentuan Layanan YouTube, jadi Senada hanya dibagikan lewat sideload, bukan App Store atau Play Store. Latar belakang keputusannya ada di [evaluasi sumber audio](superpowers/research/2026-11-21-evaluasi-sumber-audio.md). Workflow GitHub tidak menguji YouTube Music karena IP pusat data bisa diblokir, jadi uji langkah berikut di perangkat.

1. Ketik nama lagu atau artis, misalnya `tulus`. Hasil muncul di bawah judul **YouTube Music** dengan sampul, artis dan durasi. Tekan **Muat lebih banyak** untuk halaman berikutnya.
2. Tambahkan dua atau tiga lagu, lalu putar entri pertama. Status **Memuat audio…** tampil sebentar sebelum audio terdengar. Kunci layar: audio lanjut otomatis ke entri berikutnya, dan layar kunci menampilkan judul, artis dan sampul lagu yang sedang diputar.
3. Cari `nadin amizah bertaut` dan putar hasilnya. Lagu ini memang tidak tersedia, jadi muncul **Lagu ini tidak tersedia dari YouTube Music.** dan antrean tidak melompat ke lagu lain.
4. Nyalakan mode pesawat, lalu cari atau putar lagu baru. Muncul pesan koneksi; setelah internet kembali, **Coba lagi** atau **Putar** berhasil.
5. Jeda lagu di tengah jalan, misalnya di menit kedua. Bila jeda lebih dari sekitar 6 jam, atau jaringan berganti (Wi-Fi ke seluler), tekan **Putar**: Senada meminta alamat baru dan melanjutkan dari posisi terakhir, bukan dari awal. Kegagalan stream saat diputar juga dicoba ulang sekali secara otomatis dari posisi yang sama.

## Uji pemutaran latar belakang

Lakukan di iPhone fisik dan Android (emulator boleh untuk iterasi, perangkat fisik sebelum beta).

1. Tambahkan kedua lagu contoh ke antrean dan putar entri pertama.
2. Kunci layar. Audio tetap terdengar dan berlanjut otomatis ke entri kedua. Layar kunci menampilkan judul, artis, durasi dan tombol putar/jeda, sebelumnya dan berikutnya. Di Android, kontrol yang sama muncul sebagai notifikasi media.
3. Dari layar kunci, tekan jeda, putar, berikutnya dan sebelumnya, lalu geser posisi bila tersedia. Buka kembali aplikasi; status di layar Senada sama dengan layar kunci.
4. Saat audio diputar, pindah ke aplikasi lain lalu kembali. Audio tidak berhenti.
5. Saat audio diputar dengan headset tersambung, lepaskan headset. Audio harus berhenti dan tidak mulai sendiri.
6. iPhone: saat audio diputar, terima atau mulai panggilan (atau putar video di aplikasi lain). Setelah selesai, audio hanya melanjutkan bila sebelumnya sedang diputar dan sistem mengizinkannya. Jika dijeda manual sebelum interupsi, audio tetap diam.
7. Catat hasil, versi build, model perangkat dan versi OS. Uji layar terkunci 30 menit dan sesi 60 menit menjadi syarat penutup tahap pemutaran sistem di roadmap.

## Pemeriksaan di GitHub

Workflow [Mobile checks](../.github/workflows/check.yml) menjalankan build dan tes Android di Linux serta tes dan build simulator iOS di macOS ketika pull request dibuka atau diperbarui. Build simulator dapat diperiksa dari Linux lewat log GitHub. Pemasangan pada iPhone dan uji audio memerlukan pengujian perangkat tersendiri.

## Rilis

Rilis dibuat manual di halaman [Releases](https://github.com/Zeeynrs/Senada-Mobile/releases). Workflow [Android release](../.github/workflows/android-release.yml) hanya membangun dan menandatangani APK lalu menyimpannya sebagai artefak, jadi semua file di bawah diunggah sendiri. Setiap rilis `vX.Y.Z` berisi:

| File | Isi |
|---|---|
| `Senada-Android-X.Y.Z.apk` | APK rilis bertanda tangan. Pembaruan dalam aplikasi mengunduh file ini. |
| `Senada-Android.apk` | Salinan identik dari `Senada-Android-X.Y.Z.apk` dengan nama tetap, untuk tautan unduh di README (`releases/latest/download/Senada-Android.apk`). |
| `Senada-Android-A.B.C-to-X.Y.Z.delta` | Patch delta dari versi sebelumnya. |
| `senada-android-delta.json` | Manifest delta. `targetAssetName` harus menunjuk ke `Senada-Android-X.Y.Z.apk`, bukan ke salinan bernama tetap. |
| `Senada-iPhone-X.Y.Z-unsigned.ipa` | IPA tanpa tanda tangan untuk AltStore atau SideStore. |

Pemilih aset di aplikasi (`UpdateReleaseSelector.selectPrimaryAsset`) mengutamakan APK yang namanya memuat versi, jadi salinan bernama tetap tidak mengganggu pembaruan delta. Setelah APK berversi diunggah, buat dan unggah salinannya dari folder yang berisi APK itu:

```sh
cp Senada-Android-X.Y.Z.apk Senada-Android.apk && gh release upload vX.Y.Z Senada-Android.apk
```

Ganti `X.Y.Z` dengan versi rilis. Untuk rilis yang sudah punya `Senada-Android.apk`, tambahkan `--clobber` agar file lama diganti.
