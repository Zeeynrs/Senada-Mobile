# Profil: Lagu teratas "Sang Juara"

Tanggal: 2026-12-22
Mengganti butir 3 ("Lagu teratas") dan piringan samar di kartu identitas pada `2026-12-13-profil-kartu-pendengar-design.md`.
Mockup: `.superpowers/brainstorm/1309-1797878466/content/top-tracks.html`, pilihan A.

## Tujuan

Pengguna menilai rak Lagu teratas "basic sekali": semua piringan tampak mirip, sampul lagu tidak terlihat, dan dengan dua lagu baris itu terasa kosong. Bagian ini harus menonjolkan lagu yang paling sering diputar dan serasi dengan poster Home (#147).

## Pendekatan yang dipertimbangkan

| Pilihan | Kelebihan | Kekurangan |
|---|---|---|
| **A · Sang Juara (dipilih pengguna)** | Serasi dengan poster Home, tetap penuh walau hanya 1–2 lagu | Paling tinggi; Pengaturan terdorong ke bawah |
| B · Angka Raksasa | Tinggi selalu sama | Nomor 3–5 tersembunyi sampai digeser |
| C · Balapan | Selisih putaran langsung terlihat | Kurang serasi dengan Home |
| D · Kolase | Paling bergambar | Judul di kotak kecil terpotong |

## Tampilan

**Judul bagian** "Lagu teratas" dan tautan "Lihat semua" tetap seperti sekarang.

**Poster nomor 1**
- Selebar konten, tinggi 2/3 dari lebarnya, sudut 24 dp, sampul dipotong dari tengah (`ContentScale.Crop`).
- Gradasi gelap di bagian bawah, ditambah lapisan gelap yang menempel pada blok teks seperti di poster Home, agar teks terbaca di sampul terang dan pada ukuran huruf besar.
- Kiri bawah: angka **1** besar (84 dp, tidak ikut membesar dengan ukuran huruf sistem), lalu judul 20 sp satu baris dan "Artis · 24 putaran" satu baris. Bila tidak muat, hanya nama artis yang dipotong; jumlah putaran selalu utuh.
- Kanan bawah: lingkaran kaca 46 dp berisi ikon putar.

**Nomor 2 sampai 5**
- Baris setinggi minimal 52 dp: nomor redup, sampul 40 dp bersudut 9 dp, judul dan artis masing-masing satu baris, lalu jumlah putaran di kanan.
- Tanpa kartu, garis pemisah, atau geser ke samping.

**Jumlah lagu**
- 1 lagu: poster saja. 2–4 lagu: poster dan baris yang ada. Tidak ada tempat kosong yang ditampilkan.
- Tidak ada lagu: bagian ini tidak tampil, seperti sekarang.

**Sampul tidak ada atau belum termuat:** latar gelap dengan ikon not, seperti `HomeCover`.

**Layar lebar (konten ≥600 dp):** poster di kiri selebar separuh konten dan paling banyak 420 dp, daftar 2–5 di kanannya. Bila hanya ada 1 lagu, poster tetap paling lebar 420 dp.

**Kartu identitas ("Halo!")**
- Piringan samar di sudut kanan atas dihapus atas permintaan pengguna. Gradasi, garis tepi, dan isi kartu tetap; tidak ada hiasan pengganti.
- Kode warna aksen sampul yang hanya dipakai piringan Profil ikut dihapus.

## Perilaku

- Mengetuk poster di mana saja, atau sebuah baris, memutar lagu itu dengan aksi putar yang dipakai sekarang. Seluruh poster adalah satu tombol; lingkaran kaca hanya penanda. *(Keputusan Claude: menghindari dua target dengan hasil yang sama.)*
- Pemilih rentang tetap mengubah isinya. *(Keputusan Claude: isinya berganti langsung, tanpa animasi peringkat.)*
- Pembaca layar: tiap lagu dibaca sebagai "Putar peringkat N, Judul", artis, dan jumlah putaran.

## Batasan

- Kaca di poster memakai liquid state sendiri dengan sampul sebagai latarnya, seperti poster Home. Halaman Profil sendiri sudah menjadi sumber kaca dock, jadi tidak boleh dipakai ulang di dalamnya. Tanpa liquid, tombol memakai tampilan kaca biasa.
- Gradasi dan lapisan teks memakai ulang kode poster Home, bukan salinan baru.
- Tidak ada pustaka, tabel data, atau permintaan jaringan baru selain gambar sampul.
- Jumlah putaran memakai teks `profile_play_count` yang sudah ada, dalam dua bahasa.

## Bukan bagian dari pekerjaan ini

- Artis teratas, isi kartu identitas selain piringannya, dan halaman Statistik.
- Piringan di Koleksi dan di tema Vinyl.
- Animasi terbang dari poster ini ke Now Playing.

## Anti-sasaran

- Judul atau angka terpotong di sisi kiri seperti sekarang ("1" dan "2" tergunting sudut membulat).
- Teks tidak terbaca di sampul terang.
- Scroll Profil menjadi lebih berat dari sekarang.

## Pemeriksaan

- Uji unit: pembagian juara dan sisanya (0, 1, 2, dan 5 lagu), ukuran poster sempit dan lebar, dan teks artis serta putaran saat nama artis kosong.
- Emulator: sampul gelap dan terang, ukuran huruf 1,3, judul panjang, 1, 2, dan 5 lagu, layar lebar, serta kaca dimatikan.
- `gfxinfo` saat menggulir Profil dibandingkan dengan `main`.
- Kompilasi iOS dan seluruh uji unit lulus.

## Diserahkan ke pembuat

Jarak antarbagian, bobot huruf, dan kekuatan gradasi, selama mirip mockup A.
