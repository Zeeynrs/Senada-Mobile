# Kartu lirik untuk dibagikan

Tanggal: 2026-12-07 · Status: desain, menunggu persetujuan

## Maksud

Senada hanya bisa dipasang lewat sideload, jadi orang baru tidak akan menemukannya di Play Store atau App Store. Kartu lirik membuat setiap pengguna menjadi pintu masuk: mereka memilih beberapa baris lirik, Senada membuat gambar atau video pendek bergaya layar karaoke Senada, lalu mereka membagikannya ke story atau chat. Orang yang melihat kartu itu diarahkan ke GitHub Senada Mobile, dan halaman itu harus cukup jelas bagi orang awam untuk memasang aplikasinya.

Ini proyek pertama dari tiga yang disepakati, dengan urutan: kartu lirik, mode karaoke (peredam vokal), lalu lanjutkan di Senada Desktop. Dua proyek berikutnya punya desain sendiri.

## Sasaran

- Pengguna bisa memilih 1–4 baris lirik berurutan dan membagikannya sebagai **gambar** atau **video**.
- Kartu terlihat seperti layar lirik Senada (gaya C): baris terpilih terang dengan sorotan karaoke, baris di sekitarnya redup, sampul kecil dengan judul dan artis di atas, latar dari warna sampul, dan di bawah tanda Senada serta `github.com/Zeeynrs/Senada-Mobile`.
- Video memperlihatkan sorotan karaoke yang bergerak mengikuti waktu lagu, **dengan atau tanpa suara lagu** sesuai saklar.
- Berbagi lewat menu bagikan bawaan Android/iOS, plus simpan ke galeri. Ke aplikasi yang menerima teks, teks berisi tautan GitHub ikut terkirim.
- README punya bagian "Pasang Senada" di paling atas untuk orang awam, dan repo punya deskripsi.

## Bukan sasaran

- Mengunggah langsung ke API Instagram/TikTok atau integrasi khusus per aplikasi.
- Memilih baris yang tidak berurutan, mengedit teks lirik, atau memilih gaya kartu lain selain gaya C.
- Rasio selain story 9:16.
- Halaman web atau domain sendiri untuk Senada.
- Peredam vokal (proyek mode karaoke).

## Anti-sasaran

Hal-hal ini berarti gagal meski fiturnya berjalan:

- Kartu tidak terlihat seperti Senada, atau Android dan iOS menghasilkan tampilan yang berbeda.
- Orang yang tiba di GitHub dari kartu tidak tahu cara memasang, karena halaman masih menunjuk APK debug CI atau menonjolkan file `.delta`/`.json`.
- Tanda Senada atau alamat GitHub tidak terbaca di kartu, misalnya tertutup antarmuka story Instagram di tepi bawah.
- Membuat video membekukan UI atau mengganggu lagu yang sedang diputar.

## Keadaan sekarang yang disentuh

- **Lirik.** `LyricsDocument` punya `Synced(lines: List<LyricLine>)` dan `Plain(lines: List<String>)`. `LyricLine` membawa `startMs`, `endMs?`, dan `words: List<LyricWord>` (waktu per kata, kosong bila sumber hanya per baris). `KaraokeText` menggambar sorotan karaoke dari `KaraokeTiming`. `LyricsPanel` memakai ketukan pada baris untuk seek, sedangkan tekan lama belum dipakai.
- **Warna.** `ArtworkAccent.kt` (`loadArtworkAccent`, `dominantAccent`, `accessibleAccent`, `textOnAccent`) sudah mengambil warna dari sampul.
- **Audio.** Stream YouTube Music di-resolve ke `audio/mp4` (AAC). Lagu bisa ada di unduhan offline (`OfflineDownloads`), cache audio Android (`AudioCacheKey`), atau sebagai file impor lokal (`ImportedAudioStorage`). `fetchOfflineFile` sudah bisa mengunduh dalam beberapa potongan rentang.
- **Berbagi.** Belum ada fungsi menu bagikan atau simpan ke galeri di kedua platform.
- **README.** Bagian "Memasang untuk pengujian" mengarah ke APK debug dari artefak CI. Repo belum punya deskripsi.

## Alur pengguna (disepakati)

1. **Memilih baris.** Di panel lirik, pengguna menekan lama satu baris untuk masuk mode pilih. Ketukan pada baris lain memperluas pilihan menjadi rentang berurutan, maksimal 4 baris. Selama mode pilih, ketukan tidak melakukan seek. Bilah bawah menampilkan "N baris dipilih · X dtk" dan tombol **Bagikan**. Mode pilih bisa ditutup dengan tombol kembali atau tombol tutup.
2. **Pratinjau.** Sebuah sheet menampilkan pilihan **Gambar | Video**, pratinjau kartu, saklar **Suara lagu** untuk video, dan tombol **Bagikan**. *(Keputusan Claude)* Untuk video, pratinjau berupa composable kartu yang dianimasikan langsung di sheet, dalam putaran berulang dan **tanpa suara**. Pratinjau bukan MP4 yang sudah jadi, jadi tidak perlu pemutar video dan lagu yang sedang diputar tidak terganggu. MP4 baru dibuat setelah **Bagikan** atau **Simpan** diketuk, dengan progres dan tombol batal.
3. **Membagikan.** Menu bagikan bawaan dibuka dengan file kartu ditambah teks "Dengar di Senada → https://github.com/Zeeynrs/Senada-Mobile". Ada juga opsi simpan ke galeri.

Contoh tampilan alur dan gaya C: `.superpowers/brainstorm/…/content/kartu-gaya.html` dan `alur-bagikan.html` (lokal, tidak di-commit).

### Kasus khusus (usulan Claude, sudah dikonfirmasi lewat alur)

- Lirik sinkron tanpa waktu per kata: sorotan di video berjalan per baris, dari `startMs` ke `endMs` baris (atau `startMs` baris berikutnya).
- Lirik tidak sinkron (`Plain`): hanya Gambar yang tersedia, tanpa sorotan.
- `Instrumental`/`Unavailable`: tidak ada mode pilih.
- Lagu impor lokal: bisa dibagikan, audionya diambil dari file lokal.

## Pendekatan

Dipertimbangkan:

- **A. Kartu digambar sekali dengan Compose, platform hanya menyusun video.** *(dipilih)* Kartu adalah satu composable di `commonMain` yang memakai `KaraokeText` dan warna dari `ArtworkAccent`. Untuk video, composable digambar di belakang layar per bingkai dengan waktu yang diatur, lalu gambar tiap bingkai diserahkan ke pembuat video bawaan platform (Android: MediaCodec + MediaMuxer; iOS: AVAssetWriter). Gambar diam adalah satu bingkai dari kartu yang sama. Kelebihannya: tampilan identik dengan aplikasi dan di kedua platform, sebagian besar logika dipakai bersama dan bisa diuji. Kekurangannya: menyimpan video butuh beberapa detik, dan cara menggambar Compose di belakang layar di iOS perlu dibuktikan dulu.
- **B. Tiap platform menggambar sendiri** (Media3 Transformer dengan lapisan teks; Core Animation di iOS). Lebih cepat karena memakai GPU, tapi kartu harus didesain dua kali di luar Compose sehingga tampilannya menyimpang dari aplikasi dan antara platform. Ini bertentangan dengan alasan memilih gaya C. Ditolak.
- Menggambar langsung dengan Skia/Canvas per platform tanpa Compose: tetap dua implementasi tanpa keuntungan atas A. Dibuang sejak awal.

Pengguna memilih A.

## Desain

### Bagian dan batasnya

1. **Pilihan lirik** (`commonMain`, murni). Dari `LyricsDocument` dan indeks baris yang dipilih, hasilkan `LyricCardSpec`: baris-baris (dengan kata dan waktunya), satu baris konteks sebelum dan sesudah untuk efek redup, `clipStartMs`/`clipEndMs`, dan apakah video tersedia. Aturan rentang (berurutan, maks 4) dan kasus khusus di atas hidup di sini, dan diuji unit.
2. **Composable kartu** (`commonMain`). `LyricCard(spec, artwork, accent, timeMs)` menggambar kartu 9:16 pada waktu `timeMs`. Pada `timeMs` di luar rentang, sorotan menunjukkan keadaan awal atau akhir. Komponen yang sama dipakai untuk pratinjau, gambar, dan bingkai video.
3. **Perekam bingkai** (`commonMain` + `expect/actual` seperlunya). Menggambar `LyricCard` di belakang layar pada resolusi tetap (usulan Claude: 1080×1920) untuk `timeMs` tertentu dan menghasilkan `ImageBitmap`. Kelancaran video mengandalkan waktu yang diatur, bukan jam nyata.
4. **Sumber audio klip** (`commonMain` + platform). Mencari file audio lagu dengan urutan: unduhan offline → file impor lokal → cache (Android) → unduh sementara lewat jalur `fetchOfflineFile` ke direktori cache. Lalu memotong `clipStartMs..clipEndMs` tanpa encode ulang bila bisa (Android: MediaExtractor → MediaMuxer; iOS: AVAssetExportSession passthrough atau AVAssetReader/Writer). Hanya dijalankan bila saklar Suara lagu menyala.
5. **Pembuat video** (`expect/actual`). Menerima urutan bingkai dan klip audio opsional, lalu menulis MP4 H.264 (+ AAC). Android memakai MediaCodec + MediaMuxer, iOS memakai AVAssetWriter.
6. **Bagikan dan simpan** (`expect/actual`). Android: `FileProvider` + `Intent.ACTION_SEND` dengan `EXTRA_TEXT`; simpan lewat MediaStore. iOS: `UIActivityViewController` dengan file dan teks; simpan lewat Photos (butuh `NSPhotoLibraryAddUsageDescription`).
7. **UI.** Mode pilih di `LyricsPanel` (tekan lama), bilah pilihan, dan sheet pratinjau dengan progres pembuatan serta tombol batal.

### Aturan video

- Durasi = `clipEndMs − clipStartMs`, ditambah jeda singkat di awal dan akhir (usulan Claude: 0,5 dtk). Batas atasnya 15 dtk. Bila 4 baris melebihi 15 dtk, bilah pilihan menyatakannya dan rentang dipotong di 15 dtk.
- Laju bingkai: 30 fps (usulan Claude).
- Pembuatan berjalan di latar belakang dengan progres dan bisa dibatalkan. Pemutaran lagu tidak terganggu.
- File hasil disimpan di direktori cache aplikasi dan dibersihkan otomatis saat aplikasi dibuka berikutnya. File tidak dihapus saat sheet ditutup, karena aplikasi penerima share mungkin masih membacanya; ekspor yang dibatalkan langsung dihapus.

### Tata letak kartu

*(Keputusan Claude)* Kartu memakai gaya tetap dan **tidak** mengikuti pengaturan tampilan lirik pengguna (`LyricsAppearance`): sorotan selalu Karaoke dengan efek kata Sapuan, font Sans, rata kiri, tanpa terjemahan, romanisasi, atau vokal latar. Alasannya, gaya C menjanjikan sorotan karaoke apa pun pengaturan pengguna. Selain itu, efek Mengembang/Terangkat bergantung pada `KaraokeMotion.follow` di `LaunchedEffect` yang memakai jam bingkai sungguhan, sehingga tidak bisa digambar pada waktu tertentu tanpa refaktor. Tanpa baris tambahan, 4 baris + 2 baris konteks juga muat di area aman. Sapuan harus bisa digambar murni dari `timeMs`. Kalau `KaraokeText` belum memungkinkan itu, pisahkan bagian perhitungannya, tanpa mengubah perilaku di panel lirik. Terjemahan dan romanisasi bisa jadi tambahan nanti.

Gaya C dari mockup: latar gelap dengan gradien radial dari warna sampul, sampul kecil dengan judul dan artis di kiri atas, lirik besar dan tebal di tengah, lalu di bawah logo Senada, kata "Senada", dan `github.com/Zeeynrs/Senada-Mobile`. Teks penting dijauhkan dari ±14% bagian atas dan bawah agar tidak tertutup antarmuka story. Bahasa label mengikuti bahasa aplikasi.

### README dan repo

- Bagian baru **"Pasang Senada"** tepat di bawah judul. Untuk Android: tautan langsung ke APK di rilis terbaru dan cara mengizinkan pemasangan dari sumber tak dikenal. *(Keputusan Claude)* Nama APK memuat versi, jadi tidak ada tautan `releases/latest/download/…` yang tetap. Karena itu, alur rilis (`android-release.yml`) juga mengunggah salinan dengan nama tetap `Senada-Android.apk`, dan README menautkan `https://github.com/Zeeynrs/Senada-Mobile/releases/latest/download/Senada-Android.apk`. Pembangun memastikan `UpdateReleaseSelector.selectPrimaryAsset` dan pembaruan delta tetap memilih dan memverifikasi file yang benar ketika ada dua APK berisi sama. Bila tidak aman, ubah pemilihnya agar memilih APK yang namanya memuat versi. Untuk iPhone: langkah AltStore/SideStore yang jujur menyebut caranya lebih repot. Disebut juga bahwa file `.delta` dan `.json` di halaman rilis tidak perlu diunduh.
- "Memasang untuk pengujian" tetap ada, di bawahnya, untuk penguji.
- Deskripsi repo diisi singkat lewat `gh repo edit` (butuh persetujuan pemilik saat dijalankan).

## Pengujian

- Unit (`commonTest`): aturan pilihan dan rentang, kasus khusus dokumen lirik, perhitungan `clipStart/End` dan batas 15 dtk, keadaan sorotan pada waktu tertentu.
- Uji tangkapan gambar composable kartu bila infrastrukturnya ada. Jika tidak, verifikasi manual.
- Perangkat: membuat dan membagikan gambar, video tanpa suara, dan video dengan suara di Android dan iPhone fisik, lalu mengunggahnya ke story Instagram dan WhatsApp untuk memeriksa tepi aman dan pemutaran.

## Risiko

- **Menggambar Compose di belakang layar di iOS** (Compose Multiplatform 1.9.3) adalah bagian paling tidak pasti. Langkah pertama implementasi adalah spike kecil yang membuktikan satu bingkai bisa digambar di belakang layar dan diserahkan ke AVAssetWriter. **Bila spike gagal (keputusan pemilik):** iPhone sementara hanya mendapat **Gambar**. Pilihan Video disembunyikan di iOS, dan gambar boleh diambil dari composable yang tampil di sheet (misalnya `GraphicsLayer.toImageBitmap`). Android tetap mendapat gambar dan video. Fitur tetap dirilis, dan video iOS menjadi pekerjaan lanjutan.
- Kecepatan: sekitar 450 bingkai untuk 15 dtk. Bila terlalu lambat, resolusi atau fps bisa diturunkan sebelum mengubah pendekatan.
- Klip lagu berhak cipta bisa dibisukan oleh Instagram atau TikTok. Ini diterima. Pengguna punya opsi tanpa suara.

## Diserahkan ke pembangun

Nama file dan paket, bentuk API `expect/actual`, cara pasti menggambar di belakang layar, parameter encoder (bitrate, profil), animasi transisi mode pilih, dan teks UI selain yang disebut di atas.
