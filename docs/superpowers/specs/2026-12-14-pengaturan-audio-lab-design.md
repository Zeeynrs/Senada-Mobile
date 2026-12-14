# Pengaturan dan Audio Lab: pratinjau dan grup kaca

Tanggal: 2026-12-14 · Status: desain, menunggu persetujuan
Bergantung pada: `2026-12-09-fondasi-liquid-glass-design.md` (gelap saja, penanda putih, `GlassPanel`/`GlassSwitch`/`GlassSlider`; di main lewat #130, #137), `2026-12-13-profil-kartu-pendengar-design.md` (#136), dan `2026-12-13-halaman-detail-sampul-penuh-design.md` (pil kaca dan tombol kaca; #140).

## Maksud

Halaman pengaturan dan Audio Lab adalah bagian terakhir yang belum ikut desain ulang. Warnanya sudah gelap sejak #130, tetapi susunannya masih model lama:
- tumpukan `SenadaCard`/`SettingsCard` dengan judul `titleMedium`;
- Audio Lab dengan judul dua baris 46 sp, kartu besar, dan menu timer tidur;
- Equalizer dengan sepuluh slider tegak.

Tujuannya: tidak ada lagi bagian aplikasi yang terasa "versi lama", dan pengaturan audio terasa hidup seperti bagian lain Senada.

## Pilihan pengguna

Mockup: `.superpowers/brainstorm/1128-1797248850/content/`.
- `pengaturan.html`: tiga arah, yaitu A "Grup kaca", B "Dek hi-fi", dan C "Pratinjau hidup".
- `pengaturan-v2.html`: **gabungan yang disetujui pengguna**.

Pengguna memilih gabungan:
- **Dari C:**
  - tampilan Audio Lab: kurva equalizer besar yang bisa ditarik langsung, chip preset, dan kotak-kotak kaca untuk efek, kecepatan, timer, dan kualitas;
  - pratinjau crossfade di Pemutaran.
- **Dari A:**
  - latar gelap netral dengan kabut abu-abu tipis di atas (bukan warna sampul);
  - susunan grup kartu kaca dengan label kecil per bagian.

Pola gabungan ini dipakai di semua halaman pengaturan:
1. halaman dibuka dengan pratinjau atau kontrol utama, **hanya bila ada yang bisa dipratinjau** (Pemutaran, Tampilan, Lirik);
2. setelan lain disusun dalam grup kartu berlabel.

*(Aturan "pratinjau hanya bila ada yang bisa dipratinjau" adalah keputusan Claude, disampaikan ke pengguna bersama mockup v2 dan diterima.)*

## Pendekatan

Ada tiga cara membangun yang dipertimbangkan:

1. **Dua PR berurutan.** PR 1 berisi komponen bersama dan semua halaman pengaturan. PR 2 berisi Audio Lab, Equalizer, dan Efek suara.
   - Interaksi baru yang paling berisiko (kurva yang ditarik di halaman utama Audio Lab) terpisah, dan tiap PR tetap mudah ditinjau.
   - Kekurangannya: Audio Lab baru jadi setelah PR 1 masuk.
2. **Satu PR untuk semuanya**, seperti halaman detail (#140). Koordinasinya paling sederhana, tetapi PR-nya besar (12 halaman), dan masalah di Audio Lab menahan pengaturan lain.
3. **Komponen dulu, lalu halaman dikerjakan paralel oleh beberapa worker.** Paling cepat, tetapi mudah bentrok di `AppShell` dan file teks, gayanya bisa berbeda antar-worker, dan bertentangan dengan kebiasaan satu proyek per layar dalam satu waktu.

**Pengguna memilih pendekatan 1.** PR 2 dimulai dari main setelah PR 1 digabung, dan memakai komponen dari PR 1.

## Sasaran

- Semua halaman di bawah Profil memakai pola baru: Audio Lab, Equalizer, Efek suara, Tampilan, Lirik, Pemutaran, Bahasa, Cadangan, Penyimpanan, Tentang, dan Developer.
- Daftar pengaturan di Profil memakai grup kartu yang sama, supaya daftar dan halamannya terlihat satu keluarga. *(Keputusan Claude.)*
- Isi, setelan, penyimpanan, dan perilaku tetap sama. Yang berubah hanya susunan dan rupa, kecuali hal-hal yang disebut eksplisit di spec ini.

## Bukan sasaran

- Mengubah halaman Statistik dan Paling sering diputar. Keduanya hanya ikut tombol kembali baru, karena header-nya dipakai bersama (lihat Header halaman).
- Mengubah sheet pengaturan lirik di Sedang diputar, selain ikut memakai susunan grup yang sama (lihat Lirik).
- Mengubah mesin audio, nilai bawaan efek, atau format penyimpanan (`AppearanceStore`, `AudioEffectsStore`).
- Menambah setelan baru.
- Mode terang atau warna aksen. Keduanya tetap tidak ada.

## Anti-sasaran

Hal-hal ini membuat proyek gagal walaupun secara teknis berjalan:
- Setelan pengguna hilang atau kembali ke bawaan setelah pembaruan.
- Menarik kurva equalizer ikut menggulir halaman, atau menggulir halaman tidak sengaja mengubah band.
- Gestur geser-kembali dari tepi kiri tidak bisa dipakai lagi di Audio Lab karena kurvanya memenuhi lebar layar.
- Pembaca layar tidak bisa mengubah band equalizer, atau hanya melihat satu gambar tanpa nilai.
- Pratinjau terasa berat: patah-patah saat slider digeser, atau memuat gambar besar.
- Halaman terlihat kosong atau datar di atas latar gelap, karena panel memakai isian yang tidak terlihat.

## Pola bersama (PR 1)

### Latar

Halaman Profil dengan route terbuka (semua halaman di spec ini) diberi kabut di belakang daftar:
- radial putih alpha 0,09;
- pusat di tengah atas, sedikit di atas layar;
- radius horizontal 120% lebar, radius vertikal 50% tinggi;
- memudar ke 0 pada 70% radius.

Kabut ikut tergulir bersama isi, bukan menempel di layar. Di bawahnya latar tetap `SenadaPalette.DarkBackground`. Kabut hanya dipasang di halaman pengaturan dan Audio Lab yang dibahas spec ini. Statistik dan Paling sering diputar tidak memakainya. *(Keputusan Claude: kabut yang ikut tergulir lebih murah dan sama dengan mockup.)*

**Padding samping** semua halaman ini 16 dp. Audio Lab sekarang memakai 12 dp (`AppShell.kt`); nilai itu disamakan menjadi 16 dp. *(Keputusan Claude.)*

**Kaca tanpa pembiasan.** Di halaman-halaman ini, semua elemen kaca di dalam daftar tidak membiaskan: pil kembali, pil aksi, pil "sedang diputar", grup, dan kotak. Daftar ini sendiri adalah sumber kaca shell, dan di belakangnya hanya ada latar gelap, sehingga pembiasan membuat elemen hilang (masalah #137). Isi halaman dibungkus `LocalLiquidState provides null`, sehingga `GlassPanel` memakai isian solid dan garis tepinya, atau isian dan rim grup bila memakai `SettingsGroup`. `GlassSwitch` dan `GlassSlider` tetap memakai lensa cair milik mereka sendiri saat ditekan. Dock tidak berubah. *(Keputusan Claude.)*

### Header halaman

`profileHeader` diubah:
- **Tombol kembali** (lingkaran 44 dp dan label mono di kanan) diganti satu **pil kaca** di kiri: chevron kiri dan teks halaman sebelumnya ("Profil"), tinggi 44 dp dengan sasaran sentuh 48 dp. Pil memakai `GlassPanel` bentuk `RoundedCornerShape(50)`, dibangun seperti pil kaca di `app/detail/HeroGlassButtons.kt`. Deskripsi aksesibilitas tetap `profile_back_to`.
- **Judul** tetap 40 sp seperti sekarang, dengan semantik heading.

Header ini dipakai semua route Profil, termasuk Statistik dan Paling sering diputar.

Halaman Audio Lab, Equalizer, dan Efek suara sekarang punya header sendiri (`AudioLabHeader` dan topbar masing-masing). Di PR 2, ketiganya pindah ke pola yang sama: pil kembali di kiri, judul satu baris 40 sp.

### Grup kartu: `SettingsGroup`

Komponen baru, misalnya di `app/settings/SettingsGroup.kt`. Isinya:
- **Label grup** (opsional) di atas panel: `MonoLabel`, inset 4 dp. Jarak 18 dp dari elemen sebelumnya dan 8 dp ke panel.
- **Panel:**
  - sudut 22 dp, lebar penuh dalam padding samping halaman (16 dp);
  - isian putih alpha 0,06;
  - garis tepi 1 dp bergradasi 135°: putih 0,55 di kiri atas, 0,10 di tengah, 0,35 di kanan bawah. Ini rim kaca dari mockup.
- **Catatan bawah** (opsional) di bawah panel: 12 sp, alpha 0,55, inset 4 dp. Dipakai untuk penjelasan panjang yang sekarang ada di bawah judul kartu.

Rupa panel menyesuaikan setelan:
- **Kurangi transparansi menyala** (`look.glass == false`): panel memakai isian solid `GlassStyle.solidFill` dan garis `GlassStyle.solidBorder` seperti fallback `GlassPanel`.
- **Tanpa pembiasan cair.** Di belakang grup hanya ada latar gelap, jadi tidak ada yang bisa dibiaskan, dan pembiasan akan membuat panel hilang (pelajaran #137).

*(Keputusan Claude.)*

### Baris di dalam grup

Semua baris punya tinggi minimal 56 dp, padding 16 dp horizontal dan 12 dp vertikal. Baris dipisahkan garis putih alpha 0,07 dari tepi ke tepi panel. Jenis baris:

- **Baris sakelar.** Judul 15 sp SemiBold dan keterangan 12 sp alpha 0,55 di kiri, `GlassSwitch` di kanan. Seluruh baris bisa diketuk (`toggleable`, `Role.Switch`, state "Nyala"/"Mati"), seperti `SettingsSwitchRow` sekarang.
- **Baris slider.** Judul dan keterangan di kiri, nilai di kanan (13 sp ExtraBold, putih). `GlassSlider` selebar baris ada di bawahnya. Deskripsi dan state aksesibilitas sama seperti sekarang.
- **Baris pilihan.** Judul di atas, deretan chip di bawahnya.
  - Chip terpilih berisi putih dengan teks hitam. Chip lain berisi putih alpha 0,08.
  - Tinggi 32 dp dengan sasaran sentuh 48 dp.
  - Chip dibungkus ke baris baru bila tidak muat.
  - Semantik setiap chip: terpilih atau tidak, seperti sekarang.
- **Baris navigasi.** Ikon opsional dalam kotak 30 dp (sudut 10 dp, putih 0,10), lalu judul dan nilai sekarang, lalu chevron kanan alpha 0,45. Seluruh baris bisa diketuk, `Role.Button`.
- **Baris radio.** Judul dan keterangan, dengan tanda centang putih di kanan untuk yang terpilih (`selectable`, `Role.RadioButton`). Dipakai untuk Bahasa dan saluran rilis.
- **Baris aksi.** Tombol pil di dalam baris atau di bawah grup, untuk Ekspor/Impor, Bersihkan cache, Periksa pembaruan, dan sejenisnya.
  - Aksi utama memakai pil putih penuh dengan teks hitam. Aksi lain memakai pil kaca (`GlassPanel`).
  - Tinggi 44 dp.
  - Aksi yang menghapus tetap meminta konfirmasi lewat dialog yang sama seperti sekarang.

Baris-baris ini menggantikan semua baris buatan sendiri yang ada sekarang:
- `SettingsSwitchRow` (private di `AutoplaySettings.kt`);
- `AppearanceSwitchRow`;
- baris sebaris di `DataSection`;
- `SwitchCard` di Efek suara;
- baris Periksa otomatis di `AboutSection`;
- baris pilihan di `LyricsOptions`;
- baris radio di Bahasa dan Tentang.

`SettingsCard` ikut diganti `SettingsGroup`. `SenadaCard` tetap ada selama masih dipakai di luar pengaturan.

### Panel pratinjau: `SettingsPreview`

Panel ini sama dengan panel grup (sudut 22 dp, padding 12 dp) dan ditaruh langsung di bawah judul:
- **Baris atas:** label mono "PRATINJAU" di kiri, keterangan pendek mono di kanan.
- **Isi:** khusus untuk tiap halaman.
- **Aksesibilitas:** pratinjau adalah satu node dengan ringkasan teks (lihat tiap halaman). Bagian dalamnya tidak dibacakan satu per satu.
- **Animasi:** mengikuti `look` (`tweenOrSnap`, atau pegas yang dikalikan `animationScale`). Kecepatan animasi Mati berarti langsung loncat ke nilai baru.

### Daftar pengaturan di Profil

`SettingRow` dan `SenadaCard` di `ProfileTab` diganti `SettingsGroup` dengan baris navigasi:
- ikon dalam kotak 30 dp;
- judul route;
- subjudul sekarang sebagai keterangan.

Ikon Audio Lab tidak lagi diberi perlakuan khusus (sekarang `colors.primary`). Semua kotak ikon sama: 30 dp, putih 0,10, ikon putih. Pencarian pengaturan dan kartu versi tetap seperti sekarang; kartu versi hanya ikut memakai panel grup. *(Keputusan Claude.)*

## Halaman (PR 1)

Urutan isi setiap halaman: header, pratinjau (bila ada), lalu grup-grup. Nama grup di bawah memakai teks baru bila belum ada (lihat Teks baru).

### Pemutaran

**Pratinjau crossfade.**
- **Keterangan kanan:** "Bara → Langit Kota", yaitu judul lagu yang sedang diputar dan lagu berikutnya di antrean, masing-masing dipotong maksimal 14 karakter dengan "…". Bila salah satu tidak ada, keterangannya "Lagu ini → berikutnya".
- **Isi:** dua lajur setinggi 30 dp, berjarak 10 dp, mewakili jendela waktu 30 detik. Semua posisi di bawah adalah pecahan lebar isi.
  - **Lajur atas (lagu A):** sampul 22 dp (sudut 6 dp) dan gelombang hias. Mulai dari 0 dan berakhir di **0,72**, yaitu akhir alami lagu A.
  - **Titik akhir crossfade `e`:**
    - 0,72 bila pangkas outro mati;
    - 0,62 bila pangkas outro menyala, karena crossfade selesai lebih awal dan ekor A dilewati.
  - **Panjang tumpang tindih `w`:** `crossfadeSeconds / 30`. Pada 12 detik, `w` = 0,40.
  - **Lajur bawah (lagu B):** mulai di `e − w` dan berjalan sampai 1,0.
  - **Kotak tumpang tindih:** dari `e − w` sampai `e`, meliputi kedua lajur. Warnanya putih alpha 0,14 dengan garis putih 0,5 dan sudut 6 dp.
  - **Arsiran outro:** hanya bila pangkas outro menyala dan crossfade > 0. Arsiran ada di lajur A dari 0,62 sampai 0,72, berupa garis miring putih 0,14, dan menunjukkan bagian outro yang dilewati.
  - **Crossfade 0:** `w` = 0 dan `e` = 0,72, karena pangkas tidak berlaku saat crossfade mati. B mulai tepat di 0,72, tanpa kotak dan tanpa arsiran.
  - **Contoh:** 6 detik dengan pangkas menyala memberi kotak 0,42–0,62, B mulai di 0,42, dan arsiran 0,62–0,72.
- **Baris bawah**, 11 sp alpha 0,75:
  - kiri "⟷ crossfade" diikuti nilai `crossfade_seconds` ("6 detik" / "6 s"), atau "Crossfade mati" bila 0;
  - kanan "outro dipangkas", hanya bila arsiran tampil.
- **Sampul:** dari lagu sedang diputar dan lagu berikutnya. Gambar diminta kecil (sampul daftar yang sudah di-cache). Tanpa lagu, kotak sampul memakai gradasi abu-abu.
- **Gelombang:**
  - batang tegak 1,5 dp dengan jarak 1,5 dp;
  - tingginya dari deret acak tetap (seed tetap per lajur), dikalikan selubung sinus agar awal dan akhir lebih rendah;
  - warna putih alpha 0,55.
  
  Ini hiasan, bukan gelombang audio asli.
- **Gerak:** saat slider crossfade digeser atau sakelar pangkas diubah, posisi lagu B, kotak tumpang tindih, dan arsiran bergeser dengan animasi (pegas atau tween, sesuai `look`).
- **Ringkasan aksesibilitas:** "Pratinjau: lagu berikutnya masuk dengan crossfade 6 detik" (atau "tanpa crossfade"), ditambah ", outro panjang dipangkas" bila berlaku.

*(Lebar jendela 30 detik, aturan sampul, dan gelombang hias adalah keputusan Claude.)*

**Grup "Mengalir":**
1. Crossfade: baris slider 0–12 detik, langkah 1. Nilainya "Mati" atau `crossfade_seconds` ("6 detik").
2. Pangkas outro panjang: baris sakelar, nonaktif saat crossfade 0 (seperti sekarang).
3. Putar otomatis: baris sakelar.

**Grup "Ketersediaan & data":**
1. Lewati lagu yang tak tersedia: baris sakelar.
2. Hemat data seluler: baris sakelar. Catatan "hemat data aktif" (`datasaver_active_note`) tampil sebagai catatan bawah grup, tetap sebagai live region yang sopan.

Sekarang ada tiga kartu (`AutoplaySection`, `CrossfadeSection`, `DataSection`). Ketiganya digantikan satu komposabel halaman, misalnya `PlaybackSettingsPage`.

### Tampilan

**Pratinjau sampul.**
- **Keterangan kanan:** "Sudut 12 dp".
- **Isi:**
  - **Kiri:** sampul besar 92 dp dengan sudut sesuai setelan (`coverRadius`) dan bayangan.
  - **Kanan:** dua baris lagu dengan sampul 30 dp memakai `listCoverRadiusDp(coverRadius)`, judul 13 sp Bold, dan artis 11 sp alpha 0,55.
- **Sampul:** dari tiga lagu terakhir di riwayat dengar. Bila riwayat kosong, dipakai gradasi abu-abu dengan judul contoh. *(Keputusan Claude.)*
- **Gerak:** sudut berubah dengan animasi `CoverPreviewTransitionMs` yang sudah ada.
- **Ringkasan aksesibilitas:** "Pratinjau: sudut sampul 12 dp".

Kartu `CoverRadiusCard` sekarang (seret di kartu dan tombol tambah/kurang) diganti pratinjau ini dan sebuah slider.

**Grup "Sampul":**
1. Sudut sampul: baris slider 0–28 dp, langkah 2. Nilainya `appearance_cover_radius_value`.

**Grup "Pemutar & efek":**
1. Latar pemutar dari sampul: baris sakelar.
2. Kurangi transparansi: baris sakelar.
3. Kecepatan animasi: baris pilihan dengan urutan Mati, Lambat, Normal, Cepat.
   - Bila sistem meminta gerak dikurangi, chip terkunci seperti sekarang (`state_locked_by_system`), dan catatan `appearance_animation_system_controlled` tampil sebagai keterangan baris.
4. Tema Full View: baris navigasi dengan nilai nama tema sekarang. Ketukannya membuka `FullViewThemeSheet` yang sudah ada, menggantikan pilihan sebaris di `FullViewThemeCard`. *(Keputusan Claude: mockup tidak menampilkan baris ini; sheet-nya sudah ada.)*

### Lirik

**Pratinjau lirik.** Pratinjau tiga baris yang sudah ada di `LyricsSettingsSection` (baris lalu, baris dinyanyikan dengan efek kata, baris berikutnya) dipindah ke `SettingsPreview`.
- **Keterangan kanan:** nama mode Baris dinyanyikan (`highlight`) sekarang.
- **Aksesibilitas:** sekarang ketiga baris dibacakan satu per satu. Penggantinya satu ringkasan baru: "Pratinjau: ukuran <ukuran>, <gaya huruf>, rata <perataan>".

**Grup "Teks":** Ukuran, Gaya huruf, Perataan. Masing-masing baris pilihan.

**Grup "Sorotan":** Baris dinyanyikan dan Efek kata. Baris pilihan.

**Grup "Bahasa lirik":** Romanisasi dan Terjemahan. Sekarang keduanya pilihan nyala/mati, dan menjadi baris sakelar. *(Keputusan Claude.)*

**Sheet lirik.** Sheet yang memanggil `LyricsSettingsSection` di `LyricsSettings.kt:151` memakai isi yang sama: pratinjau dan grup, di dalam `GlassSheet`. Sheet-nya sudah solid, dan grup di dalamnya tetap memakai panel grup.

### Bahasa

**Grup tanpa label:**
- dua baris radio, English dan Bahasa Indonesia;
- keterangan tiap baris: petunjuk bahasa sekarang (`language_english_hint`, `language_indonesian_hint`);
- centang dan state "Aktif" untuk yang terpilih.

Penjelasan `language_section_description` menjadi catatan bawah grup. Label `language_active_label` dihapus, karena centang sudah menunjukkannya. `RadioButton` M3 di tiap baris diganti centang. Bahasa tetap berganti seketika saat baris diketuk.

### Cadangan

**Grup "Cadangan pustaka":**
- `backup_desc` menjadi catatan bawah grup;
- isi panel: dua baris aksi, Ekspor (pil putih) dan Impor (pil kaca);
- status proses dan hasil (`backup_processing`, `backup_applied`, pesan galat) tampil sebagai baris teks di bawah aksi, sebagai live region.

Dialog "Tidak ada yang baru" dan "Terapkan cadangan?" tetap sama.

### Penyimpanan

Isi dan perilaku `StorageSection` tetap. Susunannya:
- **Grup "Cache":**
  - ukuran cache sampul;
  - ukuran cache audio (hanya di platform yang punya cache audio, seperti sekarang);
  - aksi Bersihkan cache.
- **Grup "Audio impor":**
  - ukuran file impor;
  - aksi Hapus file tak terpakai, yang tetap memakai dialog konfirmasi yang sama.

Ukuran tampil sebagai nilai di kanan baris. Status "menghitung…" dan "tidak tersedia" tetap memakai teks yang sama.

### Tentang

Isi dan perilaku `AboutSection` tetap. Susunannya:
- **Kartu identitas** di atas tetap ada (logo, "Senada x.y", dan id paket), dengan rupa panel grup tanpa label.
- **Grup "Pembaruan aplikasi":**
  - status pembaruan;
  - progres unduh dan verifikasi;
  - aksi yang sekarang (periksa, unduh, pasang, tutup, izin, GitHub) sebagai baris aksi.
- **Grup "Saluran rilis":** baris radio.
- **Grup "Otomatis":** baris sakelar Periksa otomatis, dan baris teks saluran pasang (`updater_install_channel`). Baris saluran pasang hanya untuk dibaca, tidak bisa diubah, seperti sekarang.
- **Catatan bawah grup terakhir:** info build (`updater_build_info`).

### Developer

Grup "Developer" berisi label sampel audio dan tombol-tombol uji sekarang sebagai baris aksi. Isinya tidak berubah.

## Audio Lab (PR 2)

### Halaman utama Audio Lab

Dari atas ke bawah:

1. **Baris atas.**
   - **Kiri:** pil kembali kaca.
   - **Kanan:** pil kaca "sedang diputar", berisi sampul bulat 26 dp dan judul lagu (maksimal 12 karakter dengan "…").
     - Pil hanya tampil bila ada lagu.
     - Ketukannya membuka Sedang diputar.
     - Deskripsinya "Sedang diputar: <judul>".
     
     Pil ini menunjukkan bahwa perubahan langsung terdengar di lagu itu. *(Arti ketukan adalah keputusan Claude.)*
2. **Judul "Audio Lab"**, satu baris 40 sp. Di kanannya, sejajar bawah judul, ada sakelar Equalizer: label mono "EQUALIZER" dan `GlassSwitch` yang menyalakan dan mematikan `equalizer.enabled`.
   - Mockup v2 hanya menampilkan label "Equalizer · on". Sakelarnya ditambahkan karena equalizer harus bisa dinyalakan dari sini. *(Keputusan Claude.)*
   - `audiolab_platform_subtitle` ("Android · iPhone") dihapus dari halaman ini.
3. **Pemberitahuan tidak tersedia** (`AudioLabUnavailableNotice`), bila efek tidak tersedia, seperti sekarang.
4. **Kurva equalizer** (`EqualizerCurve`, lihat di bawah). Lebarnya penuh dari tepi ke tepi, keluar dari padding samping, dengan tinggi 150 dp.
5. **Chip preset.**
   - **Isi:** baris gulir mendatar berisi preset bawaan, lalu preset buatan pengguna, lalu chip "⋯" yang membuka halaman Equalizer.
   - **Pilihan:** chip terpilih ditentukan oleh `equalizer.presetId`, seperti sekarang (`activePreset()`). Setelah band diubah, `presetId` menjadi `custom`, dan chip "Kustom" (`eq_preset_custom`) muncul terpilih setelah preset-preset lain, sama dengan halaman Equalizer sekarang. Gain tidak dicocokkan ulang dengan preset.
   - **Mengetuk preset:** menerapkan gain preset (`selectPreset`) dan **menyalakan equalizer bila mati**. Bagian menyalakan ini perilaku baru (lihat "Equalizer menyala sendiri").
   - **Tekan lama** untuk menghapus preset hanya ada di halaman Equalizer. *(Keputusan Claude: menghindari hapus tak sengaja di halaman utama.)*
6. **Kotak kaca.** Dua kolom dengan jarak 10 dp, sudut 18 dp, rupa sama dengan panel grup.
   - **Efek suara** (kiri, setinggi dua kotak):
     - label mono "EFEK SUARA" dan chevron;
     - empat baris mini, masing-masing sakelar kecil dan nama: Bass boost, Reverb, Samakan volume, dan Lewati senyap (hanya bila `supportsSkipSilence`). Mengetuk satu baris menyalakan atau mematikan efek itu langsung. Tiap baris tingginya minimal 48 dp.
     - mengetuk label dan chevron membuka halaman Efek suara.
   - **Kecepatan** (kanan atas):
     - label mono, nilai besar "1,00×" (24 sp ExtraBold, format `formatSpeed` yang sudah ada), dan keterangan "Nada terkunci" atau "Nada ikut";
     - ketukan membuka Efek suara dan langsung menggulir ke Kecepatan & nada, seperti `onOpenSoundFx(true)` sekarang.
   - **Timer tidur** (kanan bawah):
     - label mono dan status: "Mati", "Sisa 23:10", atau "Akhir lagu ini";
     - ketukan membuka `SleepTimerMenu` yang sudah ada, dengan perilaku yang sama.
   - **Kualitas audio** (lebar penuh di bawah):
     - ikon Wi-Fi, judul, dan status (`audiolab_quality_high` atau `audiolab_quality_saver`), plus chevron;
     - ketukan membuka Pemutaran, seperti sekarang.
7. **Efek tidak tersedia:**
   - Kurva, chip, dan kotak Kecepatan tampil dengan alpha 0,38 dan tidak bisa dipakai.
   - Di kotak Efek suara, hanya baris Samakan volume yang tetap aktif, karena `loudnessSettings` bekerja tanpa efek penuh, seperti di halaman Efek suara sekarang. Baris lain redup.
   - Timer tidur dan Kualitas audio tetap bisa dipakai.

### `EqualizerCurve`

Satu komponen dipakai di Audio Lab dan halaman Equalizer.

- **Sumbu:**
  - **Mendatar:** sepuluh band `EqPreset.FrequenciesHz`, berjarak rata. Titik pertama dan terakhir berjarak 20 dp dari tepi kurva.
  - **Tegak:** −12 sampai +12 dB, dengan 0 dB di tengah.
- **Gambar:**
  - garis bantu putih alpha 0,08 pada +6, 0, dan −6 dB;
  - kurva halus melalui sepuluh titik (spline monoton atau Catmull-Rom yang tidak melewati batas), garis putih 2,5 dp;
  - isian di bawah kurva bergradasi dari putih 0,30 ke 0;
  - titik band berupa lingkaran putih 10 dp. Titik yang sedang ditarik membesar ke 14 dp dengan halo putih 0,35;
  - label frekuensi mono 9 sp alpha 0,5 di bawah, untuk band ganjil saja: 31, 125, 500, 2k, 8k. *(Keputusan Claude: sepuluh label terlalu rapat; mockup menyederhanakannya menjadi lima titik.)*
- **Menarik:**
  - **Memilih band:** sentuhan memilih band yang posisi mendatarnya paling dekat dengan jari, lalu gerakan tegak mengubah gainnya. Nilainya dibulatkan ke 0,5 dB (`snapHalfDb`, sama dengan slider band sekarang).
  - **Arah gerak:** kurva baru mengambil gestur setelah gerakan tegak melewati batas sentuh. Gerakan mendatar tidak diambil, supaya geser-kembali (`BackSwipe`) dan gulir halaman tetap bekerja. Daerah 24 dp dari tepi kiri tidak menerima tarikan band.
  - **Efek perubahan:** memakai `updateBandGain` seperti sekarang, jadi `presetId` menjadi `custom`. Equalizer juga dinyalakan bila mati (perilaku baru, lihat di bawah).
- **Aksesibilitas:** setiap band adalah node sendiri.
  - Deskripsinya `fx_band_a11y` ("31 Hz, +2 dB"), dengan `progressBarRangeInfo` −12..12, langkah 0,5 dB (47 langkah, seperti sekarang), dan `setProgress`.
  - Urutannya dari frekuensi rendah ke tinggi.
- **Equalizer mati:** kurva tampil dengan alpha 0,45. Menarik tetap boleh dan menyalakan equalizer.

### Equalizer menyala sendiri

Ini satu-satunya perubahan perilaku di proyek ini. Sekarang, memilih preset atau mengubah band saat equalizer mati tidak terdengar apa-apa, karena `selectPreset` dan `updateBandGain` tidak menyentuh `enabled`. Karena kurva dan chip sekarang menjadi kontrol utama di halaman depan Audio Lab, keduanya akan **menyalakan equalizer** (`enabled = true`) bila sedang mati:
- di Audio Lab;
- di halaman Equalizer.

Mematikan equalizer tetap lewat sakelarnya. Perubahannya ada di logika bersama (`AudioLabFormat.kt`), dan tes untuk logika itu ikut ditambah. *(Keputusan Claude.)*

### Halaman Equalizer

Halaman lengkap untuk yang ingin lebih. Dari atas ke bawah:
1. Header: pil kembali "Audio Lab", lalu judul "Equalizer" dengan sakelar Equalizer di kanannya, seperti sekarang (diganti `GlassSwitch`).
2. Pemberitahuan tidak tersedia, bila berlaku.
3. `EqualizerCurve`, dengan tinggi 200 dp.
4. Chip preset, dengan tekan lama untuk menghapus preset buatan pengguna seperti sekarang.
5. Grup "Preamp": baris slider −12..+6 dB, dengan catatan bawah `eq_preamp_hint`.
6. Baris aksi: Atur ulang (pil kaca) dan Simpan preset (pil putih).

Semua dialog (simpan dan hapus preset) tetap sama.

Sepuluh slider tegak (`EqualizerBandCard`, `VerticalBandSlider`) dihapus dan digantikan kurva. Aksesibilitas per band pindah ke kurva. *(Keputusan Claude: mockup menjadikan kurva sebagai kontrol utama; dua kontrol untuk hal yang sama akan membingungkan.)*

### Halaman Efek suara

Header berisi pil kembali "Audio Lab" dan judul satu baris "Efek suara" (`audiolab_fx_label`), menggantikan judul dua baris. Grupnya:

1. **Reverb:**
   - sakelar Reverb;
   - chip ruang (Kamar, Studio, Aula, Katedral);
   - slider Campuran dan Ukuran ruang.
   
   Kontrol di dalam grup ini tampil redup bila reverb mati, seperti `rememberEffectControlAlpha` sekarang.
2. **Bass boost:** sakelar dan slider Kekuatan.
3. **Kecepatan & nada:** baris pilihan kecepatan dengan chip yang sama seperti sekarang (`SpeedChoices`: 0,75×, 1,0×, 1,25×, 1,5×), dan sakelar Kunci nada beserta keterangannya.
4. **Lainnya:** Samakan volume, dan Lewati senyap (bila didukung). Samakan volume tetap aktif walaupun efek lain tidak tersedia.

Lompatan ke Kecepatan & nada saat datang dari kotak Kecepatan tetap bekerja. Indeks item di `soundFxSpeedItemIndex` disesuaikan dengan susunan baru. Fungsi ini belum punya tes, jadi tesnya ditambah.

## Teks baru

Semua teks punya versi Inggris dan Indonesia. Teks yang sudah ada dipakai ulang bila maknanya sama. Teks baru yang diperkirakan:
- **Label grup:** "Mengalir"/"Flow", "Ketersediaan & data"/"Availability & data", "Sampul"/"Covers", "Teks"/"Text", "Sorotan"/"Highlight", "Bahasa lirik"/"Lyric language", "Cache", "Audio impor"/"Imported audio", "Saluran rilis"/"Release channel", "Otomatis"/"Automatic", "Lainnya"/"More".
- **Pratinjau:** label "Pratinjau" memakai `lyrics_preview_heading` yang sudah ada, dan nilai detik memakai `crossfade_seconds`. Teks barunya:
  - "Lagu ini → berikutnya"/"This song → next";
  - "Crossfade mati"/"Crossfade off";
  - "outro dipangkas"/"outro trimmed";
  - ringkasan aksesibilitas pratinjau Pemutaran, Tampilan, dan Lirik.
- **Audio Lab:**
  - "Sedang diputar: %s"/"Now playing: %s";
  - status timer pendek bila `sleep_timer_remaining` dan `sleep_timer_end_of_this_track` belum cukup.

Teks yang tidak dipakai lagi dihapus bila tidak dipakai di tempat lain: `audiolab_title_multiline`, `audiolab_fx_multiline`, `audiolab_platform_subtitle`, dan `language_active_label`.

## Font besar, layar lebar, lanskap

- **Font besar** (`fontScale ≥ 1,5`):
  - **Baris sakelar dan baris navigasi:** teksnya boleh dibungkus.
  - **Nilai di baris slider:** pindah ke bawah judul.
  - **Kotak Audio Lab:** menjadi satu kolom.
  - **Judul Audio Lab dan sakelar Equalizer:** ditumpuk tegak.
- **Layar lebar** (≥ 600 dp): isi halaman dibatasi lebar 640 dp di tengah, termasuk pratinjau. Kurva equalizer tetap dari tepi ke tepi isi, bukan tepi layar.
- **Lanskap ponsel:** sama dengan layar lebar bila lebarnya ≥ 600 dp. Bila tidak, susunannya biasa dan bisa digulir.

*(Keputusan Claude.)*

## Tes

Untuk logika (`commonTest`):
- **Pratinjau crossfade:** posisi lagu B, kotak tumpang tindih, dan arsiran untuk 0, 6, dan 12 detik, dengan pangkas outro menyala dan mati, sesuai aturan `e` dan `w`. Contohnya: 6 detik dengan pangkas menghasilkan kotak 0,42–0,62 dan arsiran 0,62–0,72.
- **Ringkasan aksesibilitas pratinjau:** teks untuk 0 detik, 6 detik, dan dengan pangkas.
- **`EqualizerCurve`:**
  - pemetaan posisi jari ke band (tepi, tengah, dan daerah tepi kiri 24 dp yang diabaikan);
  - pemetaan tinggi ke gain (batas −12/+12, langkah);
  - `updateBandGain` dan `selectPreset` menyalakan equalizer yang mati, dan tidak mengubah apa pun selain `enabled`, `presetId`, dan `gains`. Tes yang ada di `AudioLabFormatTest` disesuaikan hanya untuk `enabled`.
- **Chip preset:** chip terpilih dan munculnya chip "Kustom" setelah band diubah.
- **Status kotak Audio Lab:** teks kecepatan, nada, timer, dan kualitas.
- **`soundFxSpeedItemIndex`:** tes baru, sesuai susunan baru, dengan efek tersedia dan tidak.
- **Nilai tersimpan:** tes yang sudah ada untuk `AppearanceStore` dan `AudioEffectsStore` tetap lulus tanpa diubah. Ini bukti setelan tidak hilang.

Layar yang diubah juga diperiksa di emulator: semua halaman, dengan kaca menyala dan Kurangi transparansi menyala, font 100% dan 200%, serta lanskap. Bukti tangkapan layar hanya WebP/JPEG kecil (sekitar 540 px, maksimal 150 KB), tidak PNG.

## Risiko

- **Bentrok gestur di kurva.** Kurva berada di dalam `LazyColumn` dan dekat geser-kembali. Aturan arah gerak dan daerah tepi kiri harus dicek di perangkat, bukan hanya di tes.
- **Pratinjau crossfade memuat sampul dua lagu.** Sampul harus memakai gambar kecil dari cache, dan halaman tetap ringan tanpa lagu yang diputar.
- **`LyricsSettingsSection` dipakai di dua tempat** (halaman dan sheet). Perubahannya harus dicek di keduanya.
- **Header dipakai Statistik dan Paling sering diputar.** Pil kembali baru juga muncul di sana.
- **Equalizer menyala sendiri** adalah perubahan perilaku. Pengguna yang sengaja mematikan equalizer lalu mengetuk preset akan mendengarnya menyala lagi. Hal ini disebut di deskripsi PR.
- **Lompatan ke Kecepatan & nada** bergantung pada indeks item (`soundFxSpeedItemIndex`). Indeksnya bergeser kalau urutan grup berubah.

## Diserahkan ke pembangun

- Nama dan letak file komponen baru, asalkan komponen bersama ada di satu paket (misalnya `app/settings/`) dan dipakai semua halaman.
- Bentuk persis spline kurva, asalkan tidak melewati batas ±12 dB dan melalui tiap titik band.
- Pembagian commit di dalam tiap PR.
- Penyesuaian kecil jarak dan ukuran agar cocok dengan mockup v2 di perangkat nyata, asalkan pola di atas tetap.
