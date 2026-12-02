# Kurasi

Aplikasi Android untuk mengoleksi apa saja. Setiap item otomatis menjadi **kartu koleksi** dengan tier kelangkaan
(Common, Rare, Epic, Legendary), punya **label QR** untuk ditempel di barang aslinya, dan bisa **dipinjamkan** lewat
scan QR. Dilengkapi daftar peminjaman, cek koleksi dengan scan, statistik pengeluaran, wishlist dengan target harga,
pencapaian, serta catatan nilai, nota, dan garansi.

Dibuat sebagai proyek akhir mata kuliah Mobile Programming. Native Android, Java + XML, database SQLite, tanpa
backend. Internet hanya dipakai untuk mengecek dan mengunduh pembaruan dari GitHub Releases (lihat `docs/PEMBARUAN.md`).

## Tampilan

Diambil dari emulator dengan data contoh.

| Binder | Kartu | Pajang koleksi | Menu |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/10-binder.png" width="200" alt="Binder"> | <img src="docs/screenshots/11-card.png" width="200" alt="Halaman kartu"> | <img src="docs/screenshots/12-showcase.png" width="200" alt="Pajang koleksi"> | <img src="docs/screenshots/40-menu.png" width="200" alt="Menu"> |

| Label QR | Pinjamkan | Peminjaman | Cek koleksi |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/20-label.png" width="200" alt="Label QR"> | <img src="docs/screenshots/21-loan-sheet.png" width="200" alt="Lembar peminjaman"> | <img src="docs/screenshots/30-loans.png" width="200" alt="Daftar peminjaman"> | <img src="docs/screenshots/31-audit.png" width="200" alt="Cek koleksi"> |

| Statistik | Wishlist | Kelola koleksi | Kunci PIN |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/23-stats.png" width="200" alt="Statistik"> | <img src="docs/screenshots/50-wishlist.png" width="200" alt="Wishlist"> | <img src="docs/screenshots/52-collections.png" width="200" alt="Kelola koleksi"> | <img src="docs/screenshots/61-lock.png" width="200" alt="Layar kunci PIN"> |

| Analitik | Naik, turun, dan komposisi | Penjualan | Bukti pinjam |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/32-analytics.png" width="200" alt="Grafik analitik koleksi"> | <img src="docs/screenshots/33-analytics-detail.png" width="200" alt="Perubahan nilai dan komposisi"> | <img src="docs/screenshots/26-sales.png" width="200" alt="Riwayat penjualan"> | <img src="docs/screenshots/34-receipt.png" width="200" alt="Bukti pinjam ber-QR"> |

| Garansi | Linimasa |
|:---:|:---:|
| <img src="docs/screenshots/24-warranty.png" width="200" alt="Daftar garansi"> | <img src="docs/screenshots/25-timeline.png" width="200" alt="Linimasa satu barang"> |

## Fitur

| Fitur | Penjelasan |
|---|---|
| Koleksi template dan kustom | Pakai template (Sneakers, Buku, Tanaman, Vinyl, Kamera, Action Figure, Jam Tangan, Kartu Koleksi, Parfum) atau rancang sendiri. Tiap koleksi punya field sendiri: teks, angka, tanggal, pilihan. |
| Kartu bertier | Skor 0-100 dihitung dari nilai (60%), kondisi (30%), dan lama dimiliki (10%). Tier: Common, Rare (50+), Epic (70+), Legendary (85+). |
| Bagikan kartu | Kartu digambar di Canvas lalu diekspor jadi PNG. |
| Pilih banyak | Tekan lama kartu di Binder, lalu cetak label, pinjamkan, pindah koleksi, tandai terjual, atau hapus sekaligus. |
| Urungkan | Hapus dan tandai terjual bisa dibatalkan langsung dari pesan di bawah layar. |
| Favorit | Kartu berbintang tampil paling atas di Binder dan bisa disaring. |
| Kilau foil | Kartu Epic dan Legendary berkilau saat HP dimiringkan (mati kalau animasi sistem dimatikan). |
| Garansi | Semua garansi dalam satu halaman, dikelompokkan: segera habis, masih berlaku, sudah habis. |
| Linimasa | Perjalanan satu barang: dibeli, dinilai, dipinjam, kembali, dan dijual. |
| Catatan kepemilikan | Lembar PDF satu barang berisi foto, data, nota, dan QR, dengan atau tanpa angka rupiah. |
| Scan beruntun | Scan beberapa label, lalu pinjamkan atau kembalikan sekaligus. |
| Bukti pinjam | QR berisi teks biasa (barang, peminjam, pemilik, tanggal kembali) yang terbaca kamera HP peminjam tanpa aplikasi dan tanpa internet. Bisa dibagikan sebagai gambar, dan discan di Kurasi saat barang kembali. |
| Penjualan | Riwayat barang terjual, hasil, dan untung rugi per bulan. Belanja per toko ada di Analitik. |
| Saringan lanjutan | Kondisi, rentang harga, punya foto, dan masih bergaransi. |
| Rangkuman tahunan | Gambar ringkasan pembelian setahun yang bisa dibagikan, dari halaman Analitik. |
| Beberapa foto | Sampai 8 foto per barang, bisa diganti sampulnya, dilihat selayar penuh, dan diperbesar. |
| Tempat sampah | Item yang dihapus bisa dipulihkan selama 30 hari beserta riwayat dan fotonya. |
| Duplikat item | Mencatat barang yang mirip dari kartu yang sudah ada. Riwayat nilai, nota, garansi, dan pinjaman tidak ikut disalin. |
| Pajang koleksi | Kartu layar penuh yang bisa digeser, diputar otomatis, disaring per tier, dan dibagikan. |
| Label QR | Stiker QR ukuran kecil/sedang/besar. Cetak langsung atau bagikan PDF A4 berisi banyak label. |
| Scan dan pinjam | Scan QR di barang untuk membuka kartunya atau mencatat peminjaman dan pengembalian. |
| Peminjaman | Daftar pinjaman yang berjalan, terlambat, dan sudah kembali, dengan kirim pengingat, perpanjang tempo, dan masukkan ke kalender. Tempo bisa dipilih bebas dan nama peminjam disarankan dari riwayat. |
| Cek koleksi | Scan label satu per satu untuk memastikan barang masih ada, lalu lihat yang belum ditemukan. |
| Statistik | Total pengeluaran, nilai sekarang, per koleksi, grafik 6 bulan, batas bulanan, 5 barang dengan nilai tertinggi dan paling naik, serta kartu statistik untuk dibagikan. |
| Analitik | Grafik nilai koleksi dibanding modal (3 bulan sampai semua waktu, bisa digeser), asal perubahan nilai, barang yang naik dan turun, komposisi per koleksi, dan ringkasan pembelian serta penjualan per tahun. Barang terjual ikut sampai tanggal jualnya. Digambar sendiri di Canvas, tanpa pustaka grafik. |
| Wishlist | Barang incaran dengan target harga. Notifikasi saat harga di bawah target. Daftarnya bisa dibagikan sebagai teks. |
| Pencapaian | Level kolektor (XP), lencana, dan progres set (misalnya satu seri buku). |
| Nilai, nota, garansi | Riwayat nilai item, foto nota, dan hitung mundur garansi dengan pengingat. |
| Pengingat | Pinjaman jatuh tempo, garansi hampir habis, batas pengeluaran bulanan, dan cadangan data (WorkManager, harian). |
| Keamanan | Kunci PIN 4 angka dan sidik jari atau wajah. Tombol mata menyamarkan angka rupiah di layar, widget, dan gambar yang dibagikan. |
| Cadangan | Cadangan dan pemulihan ZIP (data beserta foto; cadangan JSON lama tetap bisa dipulihkan). Cadangan otomatis mingguan ke folder pilihan, menyimpan 3 yang terbaru. |
| Ekspor | Laporan koleksi PDF (dengan atau tanpa nilai rupiah) dan CSV. |
| Layar utama | Widget total nilai koleksi, dan pintasan Scan QR serta Tambah item saat ikon aplikasi ditekan lama. |
| Data contoh | Isi contoh untuk demo semua fitur. |

## Teknologi

- Java 17, XML View (tanpa Compose), Material 3 sebagai dasar, gaya neobrutalism dibuat sendiri (drawable XML + Canvas)
- SQLite (`SQLiteOpenHelper`), 10 tabel dengan relasi `ON DELETE CASCADE`, skema versi 5
- ZXing (`core` untuk membuat QR, `zxing-android-embedded` untuk memindai)
- WorkManager untuk pengingat harian, BiometricPrompt untuk kunci
- Font Barlow Condensed dan Barlow (lisensi OFL), disertakan di `res/font`

## Struktur

```
app/src/main/java/id/kurasi/app/
  data/    Models, Db (skema), Repo (semua query), Templates, SampleData, TrashBin
  ui/      Activity per layar, Dock, NeoSheet, LoanSheet, ReceiptSheet, TimelineSheet, Undo, Lock
  ui/view/ CardRenderer (kartu di Canvas), CardView, ValueChartView, DonutView, ZoomImageView, GlassDock
  util/    Rarity (rumus skor), Analytics, Sales, Recap, Warranty, Timeline, ItemFilter, LoanReceipt,
           QrUtil, LabelPdf, ReportPdf, CertificatePdf, StatsCard, RecapCard, ReceiptCard, CsvExport,
           Backup, AutoBackup, ImageStore, Fmt, Neo, Prefs
  notify/  Notifier, ReminderWorker
  widget/  KurasiWidget
docs/      Activity diagram, naskah video, dan catatan rancangan
```

## Skema database

```
collections(_id, name, color, template, prefix, position)
field_defs(_id, collection_id, name, type, options, position)
items(_id, collection_id, code, name, photo, price, value, condition, acquired_at, status,
      target_price, note, score, set_id, store, receipt_photo, warranty_until, created_at,
      sold_price, tier_override, sold_at, favorite)
item_values(item_id, field_id, value)        -- nilai field dinamis tiap item
value_history(_id, item_id, value, at)
loans(_id, item_id, borrower, loaned_at, due_at, returned_at)
sets(_id, name, target_count)
code_counters(prefix, last)                  -- nomor kode terakhir tiap awalan
item_photos(_id, item_id, path, position)    -- foto tambahan; sampul tetap di items.photo
trash(_id, collection_id, code, name, photo, deleted_at, data)  -- item terhapus, utuh sebagai JSON
```

## Cara build

Butuh Android Studio (atau JDK 17+ dan Android SDK 36).

```
./gradlew assembleDebug
```

APK ada di `app/build/outputs/apk/debug/app-debug.apk`. Rilis untuk dibagikan dibuat dengan `tools/release.ps1`
(build release, lihat `docs/PEMBARUAN.md`). Pertama kali dibuka, aplikasi membuat empat koleksi bawaan.
Untuk mencoba semua fitur, buka Menu, Pengaturan, lalu Muat data contoh.

## Catatan rancangan

- Kode item (`SNK-014`) dibuat otomatis dari awalan koleksi. Nomornya hanya naik: kode item yang dihapus tidak dipakai
  lagi, dan koleksi berawalan sama berbagi urutan nomor. Isi QR berformat `kurasi:SNK-014`.
- Skor tier dihitung ulang setiap item disimpan atau nilainya diperbarui.


## Catatan versi data

Cadangan dari versi ini (skema 5) tidak bisa dipulihkan di aplikasi dengan skema lama, tetapi cadangan lama bisa
dipulihkan di versi ini. Memasang APK lama di atas data skema 5 membuat aplikasi tidak bisa dibuka.

## Hak cipta

© 2026 Kaka Anditya Pambayung. Semua hak dilindungi. Kode dipublikasikan agar bisa dilihat dan dipelajari; menyalin, mengubah, atau membagikan ulang memerlukan izin tertulis pemilik. Rincian ada di berkas [LICENSE](LICENSE).
