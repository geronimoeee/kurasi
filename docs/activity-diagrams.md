# Activity Diagram Kurasi

Diagram ditulis dalam Mermaid (tampil otomatis di GitHub dan banyak editor Markdown). Untuk laporan, gambar ulang
dengan notasi UML activity diagram (lingkaran awal, kotak aksi, belah ketupat keputusan, lingkaran akhir),
atau ekspor langsung dari mermaid.live.

## 1. Membuat koleksi (template atau kustom)

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Kelola koleksi]
    B --> C[Tekan Koleksi baru]
    C --> D{Pilih awal}
    D -- Template --> E[Isi nama, warna, dan field dari template]
    D -- Kosong --> F[Isi nama dan warna sendiri]
    E --> G[Ubah, tambah, atau hapus field]
    F --> G
    G --> H{Nama terisi dan field valid?}
    H -- Tidak --> I[Tampilkan pesan kesalahan] --> G
    H -- Ya --> J[Simpan koleksi dan field ke SQLite]
    J --> K([Selesai])
```

## 2. Menambah item dan membuat kartu

```mermaid
flowchart TD
    A([Mulai]) --> P{Cara menambah}
    P -- Tombol plus atau pintasan ikon --> B[Buka form item kosong]
    P -- Duplikat item dari halaman kartu --> Q[Buka form berisi salinan data barang]
    Q --> C
    B --> C[Pilih koleksi dan status]
    C --> D[Isi foto, nama, harga, kondisi, tanggal]
    D --> E[Form field dibuat otomatis dari field koleksi]
    E --> F[Hitung skor dan tier secara langsung]
    F --> G[Pratinjau kartu diperbarui]
    G --> H{Nama terisi?}
    H -- Tidak --> I[Tampilkan pesan] --> D
    H -- Ya --> J[Buat kode item otomatis]
    J --> K[Simpan item dan nilai field ke SQLite]
    K --> L{Wishlist dan harga di bawah target?}
    L -- Ya --> M[Kirim notifikasi harga turun]
    L -- Tidak --> N([Selesai])
    M --> N
```

## 3. Menghitung skor dan tier

```mermaid
flowchart TD
    A([Mulai]) --> B[Ambil nilai, kondisi, tanggal dimiliki]
    B --> C[Skor nilai: skala logaritmik 50 rb sampai 2,5 jt]
    C --> D[Skor kondisi: Baru 100, Mulus 85, Bagus 65, Bekas 40]
    D --> E[Skor usia: 25 poin per tahun, maksimal 100]
    E --> F[Skor = 60% nilai + 30% kondisi + 10% usia]
    F --> G{Skor}
    G -- 85 ke atas --> H[Legendary]
    G -- 70 sampai 84 --> I[Epic]
    G -- 50 sampai 69 --> J[Rare]
    G -- di bawah 50 --> K[Common]
    H --> L([Selesai])
    I --> L
    J --> L
    K --> L
```

## 4. Membagikan kartu

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka halaman kartu]
    B --> C[Tekan Bagikan]
    C --> I{Tombol mata aktif?}
    I -- Ya --> J[Samarkan angka rupiah]
    I -- Tidak --> D
    J --> D[Gambar kartu di Canvas ukuran besar]
    D --> E[Simpan PNG ke folder cache]
    E --> F[Buat URI lewat FileProvider]
    F --> G[Tampilkan menu bagikan Android]
    G --> H([Selesai])
```

## 5. Membuat dan mencetak label QR

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka halaman kartu, tekan Label QR]
    B --> C[Buat gambar QR berisi kurasi:KODE]
    C --> D[Pilih ukuran, isi label, dan cakupan]
    D --> E{Aksi}
    E -- Cetak --> F[Bangun PDF A4 berisi label]
    F --> G[Kirim ke PrintManager]
    E -- Bagikan PDF --> H[Bangun PDF A4 berisi label]
    H --> I[Simpan ke cache dan bagikan]
    G --> J([Selesai])
    I --> J
```

## 6. Scan QR dan mencatat peminjaman

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Scan]
    B --> C{Izin kamera diberikan?}
    C -- Tidak --> D[Minta izin] --> C
    C -- Ya --> E[Pindai QR]
    E --> F{QR berawalan kurasi: ?}
    F -- Tidak --> G[Tampilkan pesan bukan QR Kurasi] --> E
    F -- Ya --> H{Item ada di database?}
    H -- Tidak --> I[Tampilkan pesan tidak ditemukan] --> E
    H -- Ya --> J[Tampilkan ringkasan item]
    J --> K{Sedang dipinjam?}
    K -- Ya --> L[Tandai sudah kembali]
    K -- Tidak --> M[Isi peminjam dan lama pinjam]
    M --> N[Simpan peminjaman]
    L --> O([Selesai])
    N --> O
```

## 7. Menghitung dan menampilkan statistik

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Statistik]
    B --> C[Query total harga beli dan nilai sekarang]
    C --> D[Query pengeluaran per koleksi]
    D --> E[Hitung pengeluaran 6 bulan terakhir]
    E --> F[Bandingkan pengeluaran bulan ini dengan batas]
    F --> G[Tampilkan angka, bar, dan grafik]
    G --> H{Bagikan kartu statistik?}
    H -- Ya --> I[Gambar kartu statistik dan bagikan]
    H -- Tidak --> J([Selesai])
    I --> J
```

## 8. Wishlist dan notifikasi target harga

```mermaid
flowchart TD
    A([Mulai]) --> B[Tambah item berstatus Wishlist]
    B --> C[Isi harga sekarang dan target harga]
    C --> D[Simpan]
    D --> E[Pengguna memperbarui harga di kemudian hari]
    E --> F{Harga lebih kecil atau sama dengan target?}
    F -- Ya --> G[Kirim notifikasi harga turun]
    F -- Tidak --> H[Tetap di wishlist]
    G --> I{Sudah dibeli?}
    H --> I
    I -- Ya --> J[Pindahkan ke binder sebagai Dimiliki]
    I -- Tidak --> K([Selesai])
    J --> K
```

## 9. Pengingat harian (WorkManager)

```mermaid
flowchart TD
    A([Worker berjalan tiap 24 jam]) --> M[Perbarui skor kartu dan widget]
    M --> N[Jalankan cadangan otomatis kalau sudah waktunya, lihat diagram 15]
    N --> B{Notifikasi aktif?}
    B -- Tidak --> Z([Selesai])
    B -- Ya --> C[Cek pinjaman jatuh tempo besok atau terlambat]
    C --> D[Cek garansi 30 hari dan 7 hari sebelum habis]
    D --> E[Cek pengeluaran bulan ini terhadap batas 80% dan 100%]
    E --> O[Cek data yang belum dicadangkan 14 hari dan versi baru aplikasi]
    O --> F{Pengingat ini sudah dikirim?}
    F -- Ya --> G[Lewati]
    F -- Tidak --> H[Kirim notifikasi dan tandai terkirim]
    G --> Z
    H --> Z
```

## 10. Membuka aplikasi dengan PIN

```mermaid
flowchart TD
    A([Buka aplikasi]) --> B{PIN terpasang?}
    B -- Tidak --> G[Tampilkan Binder]
    B -- Ya --> C{Sudah terbuka dan ditinggal kurang dari 30 detik?}
    C -- Ya --> G
    C -- Tidak --> D{Biometrik aktif?}
    D -- Ya --> E[Tampilkan prompt sidik jari atau wajah]
    D -- Tidak --> F[Minta PIN 4 angka]
    E -- Berhasil --> G
    E -- Gagal atau pilih PIN --> F
    F --> H{PIN benar?}
    H -- Ya --> G
    H -- Tidak --> I[Tampilkan PIN salah] --> F
    G --> J([Selesai])
```

## 11. Mengelola peminjaman

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Menu, Peminjaman]
    B --> C[Tampilkan jumlah dipinjam, terlambat, dan kembali]
    C --> D{Aksi}
    D -- Pinjamkan barang --> E[Cari dan pilih barang di rak]
    E --> F[Isi peminjam dan lama pinjam, lalu simpan]
    D -- Ketuk pinjaman berjalan --> G{Pilihan}
    G -- Sudah kembali --> H[Catat tanggal kembali]
    G -- Kirim pengingat --> I[Bagikan pesan ke peminjam]
    G -- Perpanjang --> J[Mundurkan jatuh tempo 7 hari]
    G -- Buka kartu --> K[Tampilkan halaman kartu]
    D -- Riwayat --> L[Tampilkan pinjaman yang sudah kembali]
    F --> Z([Selesai])
    H --> Z
    I --> Z
    J --> Z
    K --> Z
    L --> Z
```

## 12. Cek koleksi

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Menu, Cek koleksi]
    B --> C[Pilih semua koleksi atau satu koleksi]
    C --> D{Cara menandai}
    D -- Scan QR beruntun --> E{Label milik barang yang dicek?}
    E -- Tidak --> F[Tampilkan alasannya] --> D
    E -- Ya --> G{Tercatat dipinjam?}
    G -- Ya --> H{Sudah kembali?}
    H -- Ya --> I[Catat kembali dan tandai ditemukan]
    H -- Tidak --> D
    G -- Tidak --> J[Tandai ditemukan]
    D -- Centang manual --> J
    I --> K{Selesaikan cek?}
    J --> K
    K -- Belum --> D
    K -- Ya --> L[Tampilkan ringkasan]
    L --> M[Simpan hasil atau bagikan daftar yang belum ditemukan]
    M --> N([Selesai])
```

## 13. Pajang koleksi

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Menu, Pajang koleksi]
    B --> C[Tampilkan kartu barang yang dimiliki, urut skor]
    C --> D{Aksi}
    D -- Geser --> E[Tampilkan kartu berikutnya] --> D
    D -- Saring tier --> F[Tampilkan kartu tier itu saja] --> D
    D -- Ketuk kartu --> G[Balik kartu] --> D
    D -- Putar otomatis --> H[Ganti kartu tiap 3,5 detik, layar tetap menyala] --> D
    D -- Bagikan --> I[Bagikan kartu sebagai gambar] --> D
    D -- Tutup --> J([Selesai])
```

## 14. Membuat laporan PDF

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Pengaturan, Laporan koleksi]
    B --> C{Sertakan nilai rupiah?}
    C -- Ya --> D[Susun halaman A4 dengan nilai]
    C -- Tidak --> E[Susun halaman A4 tanpa nilai]
    D --> F[Simpan PDF ke cache]
    E --> F
    F --> G[Tampilkan menu bagikan Android]
    G --> H([Selesai])
```

## 15. Cadangan otomatis

```mermaid
flowchart TD
    A([Pemeriksaan harian atau Cadangkan sekarang]) --> B{Folder sudah dipilih?}
    B -- Tidak --> Z([Selesai])
    B -- Ya --> C{Sudah 7 hari atau diminta sekarang?}
    C -- Tidak --> Z
    C -- Ya --> D{Ada item?}
    D -- Tidak --> Z
    D -- Ya --> E[Tulis ZIP berisi data dan foto ke folder]
    E --> F{Berhasil?}
    F -- Tidak --> G[Hapus berkas setengah jadi dan catat kegagalan]
    G --> H[Pemeriksaan harian mengirim notifikasi gagal]
    F -- Ya --> I[Catat waktu cadangan]
    I --> J[Sisakan 3 cadangan otomatis terbaru]
    H --> Z
    J --> Z
```

## 16. Analitik koleksi

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Statistik, tekan Buka analitik koleksi]
    B --> C[Baca item dan riwayat nilai]
    C --> D{Ada barang yang dimiliki?}
    D -- Tidak --> E[Tampilkan petunjuk dan ringkasan per tahun] --> Z([Selesai])
    D -- Ya --> F[Hitung titik grafik nilai dan modal untuk rentang terpilih]
    F --> G[Pisahkan perubahan: barang baru dan perubahan nilai]
    G --> H[Urutkan barang yang naik dan turun]
    H --> I[Tampilkan grafik, ringkasan, komposisi, dan per tahun]
    I --> J{Aksi}
    J -- Geser grafik --> K[Tampilkan nilai pada titik itu] --> J
    J -- Ganti rentang atau koleksi --> F
    J -- Tombol mata --> L[Samarkan atau tampilkan angka rupiah] --> I
    J -- Ketuk barang --> M[Buka halaman kartu] --> J
    J -- Kembali --> Z
```

## 17. Memilih banyak kartu

```mermaid
flowchart TD
    A([Mulai]) --> B[Tekan lama satu kartu di Binder]
    B --> C[Tampilkan bilah aksi, sembunyikan dock]
    C --> D{Aksi}
    D -- Ketuk kartu --> E[Tambah atau lepas pilihan] --> D
    D -- Label --> F[Cetak satu label per barang yang dimiliki]
    D -- Pinjam --> P[Isi peminjam dan tempo untuk semua barang di rak] --> K
    D -- Pindah --> G[Pilih koleksi, beri tahu detail yang akan hilang]
    D -- Terjual --> H[Tandai terjual hari ini dan tutup pinjaman]
    D -- Hapus --> I[Pindahkan ke tempat sampah]
    D -- Tutup atau Kembali --> Z([Selesai])
    G --> J{Dikonfirmasi?}
    H --> J
    I --> J
    J -- Tidak --> D
    J -- Ya --> K[Simpan perubahan] --> U{Hapus atau terjual?}
    U -- Ya --> V[Tawarkan Urungkan sebentar]
    V -- Ditekan --> W[Kembalikan seperti semula] --> Z
    V -- Dibiarkan --> Z
    U -- Tidak --> Z
    F --> Z
```

## 18. Tempat sampah

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Pengaturan, Tempat sampah]
    B --> C[Buang isi yang lebih dari 30 hari]
    C --> D{Aksi}
    D -- Pulihkan --> E[Kembalikan item, detail, riwayat, pinjaman, dan foto]
    E --> F{Kode sudah dipakai?}
    F -- Ya --> G[Beri kode baru]
    F -- Tidak --> H[Buka halaman kartu]
    G --> H
    D -- Hapus selamanya --> I[Konfirmasi lalu hapus]
    D -- Kosongkan --> J[Konfirmasi lalu hapus semua]
    H --> Z([Selesai])
    I --> Z
    J --> Z
```

## 19. Rangkuman tahunan

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Analitik, tekan Rangkuman pada tahun tertentu]
    B --> C[Hitung pembelian, belanja, tier, koleksi teraktif, dan penjualan tahun itu]
    C --> D{Tombol mata aktif?}
    D -- Ya --> E[Gambar tanpa angka rupiah]
    D -- Tidak --> F[Gambar lengkap]
    E --> G[Tampilkan pratinjau]
    F --> G
    G --> H{Bagikan?}
    H -- Ya --> I[Simpan PNG dan buka menu bagikan] --> Z([Selesai])
    H -- Tidak --> Z
```

## 20. Scan beruntun

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Peminjaman, pilih Scan untuk pinjamkan atau mengembalikan]
    B --> C[Scan label QR atau bukti pinjam]
    C --> D{Barang bisa diproses?}
    D -- Ya --> E[Masukkan ke daftar dan getar sekali]
    D -- Tidak --> F[Tampilkan alasan: sudah di daftar, sedang dipinjam, atau tidak dipinjam]
    E --> G{Masih ada barang?}
    F --> G
    G -- Ya --> C
    G -- Tidak --> H{Mode}
    H -- Pinjamkan --> I[Isi peminjam dan tempo sekali untuk semua barang] --> J[Catat semua pinjaman]
    H -- Kembalikan --> K[Tandai semua barang di daftar kembali]
    J --> Z([Selesai])
    K --> Z
```

## 21. Bukti pinjam ber-QR

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka pinjaman yang berjalan, tekan Bukti pinjam]
    B --> C[Kumpulkan semua pinjaman berjalan atas nama peminjam yang sama]
    C --> D[Susun teks bukti: peminjam, pemilik, barang, tanggal pinjam dan kembali]
    D --> E[Tampilkan QR teks biasa]
    E --> F{Aksi}
    F -->|Peminjam memindai| G[Kamera HP peminjam menampilkan teks bukti tanpa aplikasi dan internet]
    F -- Bagikan gambar --> H[Gambar bukti PNG dan buka menu bagikan]
    G --> I[Barang kembali, pemilik men-scan bukti di halaman Scan]
    H --> I
    I --> J[Baca kode barang dari teks bukti]
    J --> K{Jumlah barang}
    K -- Satu --> L[Buka lembar barang itu]
    K -- Beberapa --> M[Tampilkan daftar dan tombol Tandai kembali]
    L --> N[Tandai sudah kembali]
    M --> N
    N --> Z([Selesai])
```

## 22. Memulihkan cadangan dengan pratinjau

```mermaid
flowchart TD
    A([Mulai]) --> B[Buka Pengaturan, Pulihkan data, pilih berkas]
    B --> C[Baca ringkasan berkas tanpa mengubah data]
    C --> D{Cadangan Kurasi?}
    D -- Tidak --> E[Tampilkan pesan berkas tidak valid] --> Z([Selesai])
    D -- Ya --> F[Tampilkan isi cadangan dan data di HP sekarang]
    F --> G{Ganti semua data?}
    G -- Tidak --> Z
    G -- Ya --> H[Pulihkan data dan foto, hapus foto yang tidak terpakai]
    H --> I[Perbarui layar dan widget] --> Z
```

## 23. Mengurungkan hapus atau jual

```mermaid
flowchart TD
    A([Mulai]) --> B[Hapus item atau tandai terjual]
    B --> C[Simpan cara membatalkannya selama 8 detik]
    C --> D[Layar berikutnya menampilkan pesan dengan tombol Urungkan]
    D --> E{Urungkan ditekan?}
    E -- Ya --> F{Aksinya}
    F -- Hapus --> G[Pulihkan dari tempat sampah]
    F -- Jual --> H[Kembalikan status dimiliki dan buka lagi pinjaman yang tertutup]
    G --> I[Muat ulang layar]
    H --> I
    E -- Tidak --> J[Tawaran hilang]
    I --> Z([Selesai])
    J --> Z
```
