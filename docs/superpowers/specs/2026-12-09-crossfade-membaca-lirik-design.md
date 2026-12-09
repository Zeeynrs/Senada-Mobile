# Crossfade yang membaca lirik

Tanggal: 2026-12-09 · Status: desain, menunggu persetujuan

## Maksud

Crossfade di Senada sekarang selalu mulai pada jarak tetap sebelum lagu habis (0–12 detik, `crossfadeSeconds`). Lagu dengan outro instrumental yang panjang membuat pendengar menunggu lama sebelum lagu berikutnya mulai. Senada sudah punya lirik tersinkron dengan waktu per baris, dan sering juga per kata, jadi Senada tahu kapan vokal terakhir selesai. Fitur ini memakai informasi itu untuk memulai crossfade sesaat setelah vokal terakhir, sehingga outro yang panjang terpotong dan transisinya terasa seperti dimainkan DJ.

Sejauh yang kami tahu, player besar (Spotify, YouTube Music, Apple Music) belum memotong outro berdasarkan lirik. Ini memanfaatkan keunggulan Senada di lirik tersinkron.

## Sasaran

- Bila sakelar **Potong outro panjang** aktif dan crossfade aktif, crossfade ke lagu berikutnya dimulai **1,5 detik setelah vokal terakhir**, asalkan outro (waktu dari akhir vokal terakhir sampai lagu selesai) **minimal 20 detik**.
- Lagu berikutnya tetap dimulai dari detik 0. Intronya tidak dipotong.
- Lama fade tetap mengikuti setelan crossfade yang ada, termasuk aturan fade yang lebih pendek untuk lagu pendek.
- Saat outro dipotong, Sedang diputar menampilkan pesan singkat "Outro *judul* dipotong" dengan tombol **Biarkan utuh**. Tombol itu menandai lagu tersebut, sehingga berikutnya diputar sampai habis.
- Penanda per lagu itu juga bisa dinyalakan atau dimatikan dari menu ⋯ di Sedang diputar, untuk lagu yang sedang diputar.
- Sakelar utama **mati secara bawaan**. Pengguna menyalakannya sendiri.

## Bukan sasaran

- Memotong intro lagu berikutnya atau memulai lagu berikutnya dari vokal pertamanya.
- Menganalisis audio (deteksi senyap atau energi).
- Ambang 20 detik atau jeda 1,5 detik yang bisa diatur pengguna.
- Menyimpan titik akhir vokal per lagu secara permanen.
- Memotong outro tanpa crossfade (potongan keras).
- Penanda per lagu di menu lagu selain Sedang diputar (Library, Pencarian, Playlist).
- Pesan "outro dipotong" di notifikasi media atau layar kunci. Pesan hanya muncul di dalam aplikasi, dan penanda tetap bisa diatur lewat menu ⋯. *(Keputusan Claude: notifikasi butuh kerja platform terpisah untuk MediaSession dan iOS Now Playing.)*

## Anti-sasaran

Hal-hal ini berarti gagal meski fiturnya berjalan:

- Kata terakhir yang dinyanyikan terpotong atau terdengar ikut memudar.
- Outro yang pendek ikut terpotong, sehingga pengguna merasa setiap lagu "berhenti lebih cepat".
- Pengguna tidak tahu kenapa lagunya berhenti lebih awal, atau tidak tahu cara mencegahnya untuk lagu tertentu.
- Fitur ini mengubah perilaku crossfade bagi pengguna yang tidak menyalakannya.
- Mengambil lirik di latar belakang membuat pemutaran tersendat atau menunda lagu berikutnya.

## Keadaan sekarang yang disentuh

- **Penjadwalan crossfade.** `PlaybackController.scheduleCrossfade` (`composeApp/src/commonMain/kotlin/senada/playback/PlaybackController.kt`) membuat `CrossfadeKey(entryId, discontinuity, durationMs, speed)`. Fungsi ini menunggu sampai `durationMs - positionMs <= fadeMs`, lalu memanggil `crossfadeInto`. Jadwal dibuat ulang saat lagu, status, durasi, kecepatan, atau posisi (seek) berubah. `crossfadeInto` tidak berjalan untuk repeat satu lagu atau timer tidur "akhir lagu", dan menghapus `noticeText`.
- **Setelan.** `crossfadeSeconds` dan `skipUnavailable` ada di `AppearanceStore` (JSON, `optionalBoolean` dengan nilai bawaan). Kartu crossfade adalah `CrossfadeSection` di `app/AutoplaySettings.kt`. `PlaybackSetup.createPlayback` meneruskan setelan ke `PlaybackController` sebagai lambda `suspend`.
- **Lirik.** Lirik hanya diambil oleh layar lirik (`rememberLyrics` → `fetchLyrics` di `lyrics/LyricsPanel.kt`). Aturannya: lirik unduhan offline menang untuk pilihan otomatis, sedangkan sumber yang dipilih pengguna (`LyricsSourceController`) diambil online dengan unduhan sebagai cadangan. `LyricsRepository` menyimpan cache di memori per `(trackId, durationMs)`. `LyricsDocument` bisa berupa `Synced`, `Plain`, `Instrumental`, atau `Unavailable`. `LyricLine` membawa `startMs`, `endMs?`, `words` (masing-masing dengan `endMs`), dan `background?` (vokal latar).
- **Geser waktu lirik.** `LyricsOffsetController` menyimpan geseran per lagu (ms, ±10 detik) dan memakainya di layar lirik.
- **Pesan.** `PlaybackState.noticeText` ditampilkan di bawah judul di Sedang diputar (#114, misalnya untuk lagu yang dilewati). Saat ini pesan hanya berupa teks, tanpa tombol.
- **Menu.** `PlayerTrackMenu` di `app/nowplaying/NowPlayingScreen.kt` adalah menu ⋯ lagu yang sedang diputar.
- **Penyimpanan per lagu.** `LyricsOffsetStore` dan `LyricsSourceStore` menyimpan peta per `Track.id` dalam satu JSON berversi. Keduanya **tidak** ikut cadangan library (`backup/LibraryBackup.kt`), yang formatnya dipakai bersama Senada Desktop.

## Cara yang dipertimbangkan

1. **Dari lirik, diambil saat lagu disiapkan (dipilih).** Saat `prefetchNext` menyiapkan lagu berikutnya, dan saat lagu mulai diputar bila liriknya belum ada, Senada mengambil lirik lewat jalur yang sama dengan layar lirik. Akhir vokal dihitung di memori. Yang disimpan permanen hanya penanda "Biarkan utuh". Kelebihannya: memakai jalur lirik yang sudah teruji, berbagi cache dengan layar lirik, dan tidak ada data yang bisa basi. Kekurangannya: satu permintaan jaringan per lagu, hanya saat fitur aktif.
2. **Seperti nomor 1, tapi akhir vokal disimpan permanen.** Pemutaran berikutnya tidak perlu jaringan. Kekurangannya: tabel atau penyimpanan baru, dan titik itu bisa basi kalau sumber lirik diganti atau waktunya digeser. Untungnya kecil.
3. **Analisis audio.** Tidak bisa membedakan solo gitar dari bait, padahal yang dicari justru "akhir vokal". Kodenya juga harus ditulis terpisah untuk ExoPlayer dan AVPlayer. Ditolak.

Pengguna memilih nomor 1. Nomor 2 bisa ditambahkan nanti kalau ternyata boros jaringan.

## Desain

### Akhir vokal

Fungsi murni di `commonMain`, misalnya `vocalEndMs(document: LyricsDocument, offsetMs: Int): Long?`:

- Hanya `LyricsDocument.Synced` yang menghasilkan nilai. Dokumen `Plain`, `Instrumental`, `Unavailable`, atau daftar baris kosong menghasilkan `null`.
- Ambil baris terakhir yang berisi teks. Akhirnya adalah nilai terbesar dari: `endMs` kata terakhir, `line.endMs`, dan akhir vokal latar (`background`: kata terakhirnya atau `endMs`-nya).
- Bila baris terakhir tidak punya waktu akhir sama sekali (LRC per baris), pakai `startMs + 6 detik` sebagai perkiraan yang hati-hati. *(Keputusan Claude: jarang terlalu pendek untuk satu baris, dan ambang 20 detik tetap melindungi outro pendek.)*
- Terapkan geseran waktu lirik lagu itu dengan arah yang sama seperti layar lirik, supaya lagu yang liriknya digeser pengguna juga terhitung benar.

### Kapan memotong

Dengan `vocalEnd` yang sudah diketahui, `durationMs`, dan `fadeMs` dari aturan yang ada:

- **Cek panjang audio (keputusan pengguna).** Lirik dicocokkan dengan `Track.durationMs` dari katalog (`LyricsRepository`, toleransi sampai 5 detik). Audio yang benar-benar diputar bisa versi lain, misalnya video klip dengan intro lebih panjang, sehingga lirik "selesai" lebih cepat daripada vokal sebenarnya. Potong hanya bila `Track.durationMs` diketahui **dan** selisihnya dengan `durationMs` audio yang diputar paling banyak **3 detik**. Bila tidak diketahui atau selisihnya lebih besar, pakai jadwal biasa. *(Angka 3 detik: keputusan Claude.)* Lirik yang tidak lengkap, misalnya reff terakhir tidak ditulis, tidak dijaga. Pengguna memilih cek ini saja daripada hanya memercayai lirik per kata, dan tombol "Biarkan utuh" menjadi jaring pengamannya.
- `outro = durationMs - vocalEnd`. Potong hanya bila `outro >= 20_000`.
- Titik mulai fade: `cutAt = vocalEnd + 1_500`.
- Bila `cutAt` tidak lebih awal dari titik fade biasa (`durationMs - fadeMs`), pakai jadwal biasa.
- Bila posisi sudah melewati `cutAt` saat jadwal dibuat (pengguna seek ke dalam outro, atau lirik datang terlambat), **jangan** potong. Lanjutkan dengan jadwal biasa. *(Keputusan Claude: pengguna yang sengaja menggeser ke outro ingin mendengarnya.)*
- Tidak dipotong bila: sakelar utama mati, crossfade 0, lagu ditandai "Biarkan utuh", repeat satu lagu, timer tidur "akhir lagu", tidak ada lagu berikutnya, atau lirik belum siap saat titik potong tiba.
- Kecepatan putar tetap diperhitungkan seperti di loop yang ada.

`scheduleCrossfade` menunggu sampai titik mana pun yang lebih awal. `CrossfadeKey` perlu ikut memuat akhir vokal (atau versi lirik), supaya jadwal dibuat ulang saat lirik tiba di tengah lagu.

### Mengambil lirik

- Ekstrak aturan `fetchLyrics` (offline lebih dulu untuk pilihan otomatis, sumber pilihan pengguna online dengan cadangan offline) dari `LyricsPanel.kt` ke fungsi bersama. Layar lirik dan pemutar memakai fungsi yang sama.
- `PlaybackController` menerima lambda baru, misalnya `vocalEndFor: suspend (Track) -> Long?`. Lambda ini dirakit di `PlaybackSetup.createPlayback` dari `SenadaSources.lyrics`, unduhan offline, `LyricsSourceController`, dan `LyricsOffsetController`. Dengan begitu controller tetap bisa diuji dengan lambda palsu, seperti `crossfadeMs` dan `skipUnavailable`.
- Pengambilan dimulai di `prefetchNext` untuk lagu berikutnya, dan saat lagu mulai diputar bila hasilnya belum ada. Hanya terjadi bila sakelar utama dan crossfade aktif. Kegagalan diabaikan diam-diam: hasilnya `null`, dan crossfade biasa yang berlaku.
- Pengambilan lirik tidak boleh menunda pencarian alamat audio atau `crossfadeInto`. Keduanya berjalan terpisah.
- Penghematan data tidak memblokir pengambilan lirik, karena ukurannya kecil. *(Keputusan Claude.)*

### Pesan dan "Biarkan utuh"

- Saat crossfade dimulai karena outro dipotong, `crossfadeInto` mengisi pesan baru setelah menghapus pesan lama: "Outro *judul* dipotong". Pesan itu menyimpan `trackId` lagu yang dipotong. Lagu yang tampil saat itu sudah lagu berikutnya.
- `PlaybackState` mendapat informasi yang cukup untuk menampilkan tombol **Biarkan utuh** di samping pesan itu, misalnya `trimmedTrackId`. Menekannya menandai lagu itu dan menghilangkan pesan. Lagu berikutnya tidak berubah.
- Pesan hilang dengan aturan yang sama seperti pesan lain (pindah lagu, pemutaran baru), atau setelah tombol ditekan. Teks dan tombol memakai resource EN/ID.

### Penanda per lagu

- Penyimpanan baru seperti `LyricsSourceStore`: sekumpulan `Track.id` dalam satu JSON berversi, dengan controller yang membuka `StateFlow`.
- Menu ⋯ di Sedang diputar mendapat item centang "Putar outro utuh" untuk lagu saat ini. Item hanya tampil bila sakelar utama aktif.
- **Tidak ikut cadangan library**, sama seperti geseran waktu dan pilihan sumber lirik. Ini menghindari perubahan format yang dipakai bersama Senada Desktop. *(Keputusan Claude. Lihat catatan untuk pengguna.)*

### Sakelar utama

- Field baru `trimLongOutros: Boolean = false` di `AppearanceStore`, dibaca dengan `optionalBoolean(..., default = false)`.
- Baris sakelar di `CrossfadeSection`, di bawah slider: "Potong outro panjang", dengan keterangan singkat bahwa crossfade dimulai setelah vokal terakhir bila outro panjang, dan ini memakai lirik tersinkron. Sakelar dinonaktifkan (abu-abu) saat crossfade 0.

## Pengujian

- Unit test `vocalEndMs`: per kata, per baris dengan `endMs`, tanpa `endMs` (perkiraan 6 detik), vokal latar yang lebih lama dari vokal utama, geseran waktu positif dan negatif, dokumen `Plain`/`Instrumental`/`Unavailable`, serta baris kosong di akhir.
- `CrossfadeTest` dengan `FakeAudioOutput`:
  - memotong pada `vocalEnd + 1,5 dtk` bila outro ≥ 20 dtk;
  - tidak memotong bila panjang audio berbeda lebih dari 3 dtk dari `Track.durationMs`, atau `Track.durationMs` tidak ada;
  - tidak memotong bila outro < 20 dtk;
  - tidak memotong untuk sakelar mati, lagu yang ditandai, repeat satu lagu, timer tidur akhir lagu, atau seek melewati titik potong;
  - lirik yang tiba di tengah lagu menjadwalkan ulang;
  - lirik yang gagal diambil memakai jadwal biasa;
  - kecepatan putar ≠ 1;
  - pesan berisi `trackId` lagu yang dipotong, dan "Biarkan utuh" menandai lagu itu, bukan lagu berikutnya.
- Round trip penyimpanan penanda dan `trimLongOutros` (nilai bawaan `false` untuk JSON lama).
- Uji manual di perangkat (masuk putaran perangkat berikutnya): lagu dengan outro panjang (misalnya solo gitar), lagu dengan lirik per baris saja, lagu tanpa lirik, lagu unduhan offline, dan lagu dengan sumber lirik pilihan pengguna. Juga pastikan aplikasi berjalan di latar belakang dengan layar mati, serta lagu yang ditandai lewat pesan dan lewat menu.

## Diserahkan ke pembuat

- Nama dan bentuk tepat fungsi, lambda, dan field baru.
- Cara menyimpan cache akhir vokal per entri antrean di controller.
- Tata letak tombol "Biarkan utuh" di samping pesan, mengikuti gaya tombol Coba lagi.
- Teks EN/ID, asal mengikuti nada string yang ada.
