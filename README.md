# Kurasi

Aplikasi Android untuk mengoleksi apa saja. Setiap item otomatis menjadi **kartu koleksi** dengan tier kelangkaan
(Common, Rare, Epic, Legendary), punya **label QR** untuk ditempel di barang aslinya, dan bisa **dipinjamkan** lewat
scan QR. Dilengkapi daftar peminjaman, cek koleksi dengan scan, statistik pengeluaran, wishlist dengan target harga,
pencapaian, serta catatan nilai, nota, dan garansi.

Dibuat sebagai proyek akhir mata kuliah Mobile Programming. Native Android, Java + XML, database SQLite, tanpa
backend. Internet dipakai untuk mengecek dan mengunduh pembaruan dari GitHub Releases (lihat `docs/PEMBARUAN.md`), dan
sekali saja oleh Google Play services untuk mengunduh model hapus latar dan baca nota. Fotonya tetap diproses di HP.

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
| Pilih banyak | Tekan lama kartu di Binder, lalu cetak label, pinjamkan, pindah koleksi, tandai terjual, hapus, atau jadikan kolase sekaligus. |
| Urungkan | Hapus dan tandai terjual bisa dibatalkan langsung dari pesan di bawah layar. |
| Favorit | Kartu berbintang tampil paling atas di Binder dan bisa disaring. |
| Kilau foil | Kartu Epic dan Legendary berkilau saat HP dimiringkan (mati kalau animasi sistem dimatikan). |
| Garansi | Semua garansi dalam satu halaman, dikelompokkan: segera habis, masih berlaku, sudah habis. |
| Linimasa | Perjalanan satu barang: dibeli, dinilai, dipinjam, kembali, dan dijual atau ditukar. |
| Catatan kepemilikan | Lembar PDF satu barang berisi foto, data, nota, dan QR, dengan atau tanpa angka rupiah. |
| Scan beruntun | Scan beberapa label, lalu pinjamkan atau kembalikan sekaligus. |
| Bukti pinjam | QR berisi teks biasa (barang, peminjam, pemilik, tanggal kembali) yang terbaca kamera HP peminjam tanpa aplikasi dan tanpa internet. Bisa dibagikan sebagai gambar, dan discan di Kurasi saat barang kembali. |
| Penjualan | Riwayat barang terjual, hasil, dan untung rugi per bulan. Belanja per toko ada di Analitik. |
| Catatan tukar | Barang yang dilepas bisa ditandai ditukar, bukan dijual: dapat barang apa dan dari siapa. Tampil di status, linimasa, dan penjualan (tanpa dihitung untung rugi), dan barang hasil tukarnya bisa langsung dicatat. |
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
| Statistik | Total pengeluaran (termasuk biaya perawatan), nilai sekarang, per koleksi, grafik 6 bulan, batas bulanan, 5 barang dengan nilai tertinggi dan paling naik, serta kartu statistik untuk dibagikan. |
| Analitik | Grafik nilai koleksi dibanding modal (3 bulan sampai semua waktu, bisa digeser), asal perubahan nilai, barang yang naik dan turun, komposisi per koleksi, dan ringkasan pembelian serta penjualan per tahun. Barang terjual ikut sampai tanggal jualnya. Digambar sendiri di Canvas, tanpa pustaka grafik. |
| Wishlist | Barang incaran dengan target harga. Notifikasi saat harga di bawah target. Daftarnya bisa dibagikan sebagai teks. |
| Pencapaian | Level kolektor (XP), lencana, dan progres set (misalnya satu seri buku). |
| Kartu bayangan seri | Tulis isi tiap set, satu nama per baris. Anggota yang belum dimiliki tampil sebagai kartu bayangan bergaris putus-putus; ketuk untuk memasukkannya ke wishlist (bisa diurungkan). Nama barang yang diawali nama anggota, misalnya "Dune, cetakan pertama", ikut terhitung. |
| Nilai, nota, garansi | Riwayat nilai item, foto nota, dan hitung mundur garansi dengan pengingat. |
| Pengingat | Pinjaman jatuh tempo, barang teman, garansi hampir habis, kedaluwarsa, sinyal jual, hari jadi barang, jadwal perawatan, pelunasan dan kedatangan pre-order, masa tunggu wishlist, tantangan tidak belanja, batas pengeluaran bulanan, dan cadangan data (WorkManager, harian). |
| Keamanan | Kunci PIN 4 angka dan sidik jari atau wajah. Tombol mata menyamarkan angka rupiah di layar, widget, dan gambar yang dibagikan. |
| Cadangan | Cadangan dan pemulihan ZIP (data beserta foto; cadangan JSON lama tetap bisa dipulihkan). Cadangan bisa dikunci kata sandi (berkas .kurasi, AES-GCM dengan kunci PBKDF2-HMAC-SHA256). Cadangan otomatis mingguan ke folder pilihan, menyimpan 3 yang terbaru, tidak dikunci. |
| Gabung data | Saat memulihkan cadangan atau menerima data lewat Pindah HP, isinya bisa digabung dengan data yang ada, bukan mengganti. Koleksi, isian, dan set yang namanya sama dipakai bersama; barang yang sudah ada (koleksi, nama, dan tanggal beli sama) dilewati, jadi menggabungkan dua kali tidak membuat dobel. Kode yang bentrok diberi nomor baru. |
| Ekspor dan impor | Laporan koleksi PDF (dengan atau tanpa nilai rupiah), ekspor CSV, dan impor CSV. |
| Layar utama | Widget total nilai koleksi, dan pintasan Scan QR serta Tambah item saat ikon aplikasi ditekan lama. |
| Data contoh | Isi contoh untuk demo semua fitur, lengkap dengan foto tiap barang. |
| Hapus latar foto | Benda di foto sampul dipisahkan dari latarnya (ML Kit Subject Segmentation), lalu tampil di kartu dengan latar studio sewarna fotonya. Foto asli bisa dikembalikan selama form masih terbuka. |
| Isi dari foto nota | Total belanja, tanggal beli, dan nama toko dibaca dari foto nota (ML Kit Text Recognition), lalu dipilih mana yang dipakai. Tersedia di form item dan halaman nilai. |
| Potong foto | Bingkai potong dengan rasio kotak, 3:4, 4:3, atau bebas, untuk sampul dan foto tambahan. |
| Warna kartu ikut foto | Pilihan di Pengaturan: badan kartu memakai warna pastel dari warna utama fotonya. |
| Buka kartu baru | Item yang baru disimpan muncul sebagai kartu tertutup. Diketuk, kartu terbuka dengan serpihan warna; Epic ke atas ditambah sinar, getar, dan kilau. |
| Adu kartu | Bandingkan dua kartu atribut demi atribut, atau main berdua di satu HP: lima ronde, pemain bergantian memilih atribut, kartu lawan baru dibuka setelah memilih. |
| Tanda tangan | Tanda tangan jari dengan tinta hitam, putih, emas, atau biru, tampil di pojok foto kartu. |
| Hari jadi barang | Notifikasi saat barang genap setahun (dua tahun, dan seterusnya) dimiliki, dan kartu hari jadi untuk dibagikan. |
| Iklan jual | Teks iklan siap tempel (kondisi, lama dimiliki, rincian, harga, nego) dan gambar berisi foto-foto barangnya. |
| Kolase kartu | Gambar 1080 x 1350 berisi sampai 9 kartu: pilihan dari Binder, skor tertinggi, favorit, terbaru, atau paling lama, per koleksi. |
| Katalog jual | Daftar harga sampai 12 barang dalam satu gambar beserta teks siap tempel (nomor, kondisi, harga, total, nego). Harga ikut tombol mata: saat disamarkan ditulis "tanya harga". |
| Koleksi pintar | Saringan Binder (koleksi, tier, status, urutan, kondisi, harga, kata kunci) disimpan dengan nama dan dipakai lagi dari daftar koleksi. |
| Jadwal perawatan | Perawatan berulang per barang (misalnya siram tiap 3 hari, ganti silica gel tiap bulan) dengan saran nama sesuai koleksi. Tandai sudah dirawat, lihat semua jadwal di Menu, dan dapat pengingat saat waktunya. |
| Foto perkembangan | Foto bertanggal dari waktu ke waktu, dengan gambar sebelum dan sesudah yang bisa dibagikan. Cocok untuk tanaman atau barang yang dirawat. |
| Cerita barang | Rekaman suara sampai 2 menit tentang asal-usul barang, diputar dari kartunya dan ikut dicadangkan. |
| Kirim kartu lewat QR | Kartu dijadikan QR berisi teks biasa. Teman memindainya di Kurasi lalu menyimpannya ke wishlist, tanpa internet; kamera HP biasa juga bisa membaca isinya. |
| Tebak harga | Permainan lima kartu: kartu tampil tanpa angka, tebak nilainya, poin sesuai kedekatan tebakan, rekor tersimpan. |
| Bingkai kartu | Gaya bingkai per koleksi: Standar, Holo, Retro, Polaroid, atau Minimal. |
| Pilih acak | Kocok kartu dari semua koleksi, satu koleksi, atau koleksi pintar, dengan animasi; bisa hanya barang yang ada di rak. |
| Lokasi simpan | Catat barang disimpan di mana, cari dari kata lokasinya di Binder, dan lihat isi tiap lokasi di Menu. Tiap lokasi punya label QR untuk ditempel di rak atau kotak; memindainya menampilkan isinya. |
| Riwayat perawatan | Tiap perawatan tercatat beserta keterangannya, dengan hitungan berapa kali berturut-turut dilakukan tepat waktu. |
| Biaya perawatan | Catat biaya servis, suku cadang, atau perawatan per barang. Biaya ikut dihitung sebagai pengeluaran dan modal, dan mengurangi untung saat barangnya dijual (kartu, Penjualan, Statistik, dan ringkasan per tahun). |
| Lampiran dokumen | Lampirkan PDF atau foto sertifikat keaslian, buku manual, atau kartu garansi ke barang. Dokumen ikut tersimpan di cadangan, ikut terbawa saat menggabungkan data, dan kembali dari tempat sampah. |
| Tawaran pembeli | Catat siapa menawar berapa untuk barang yang dimiliki, bandingkan, lalu jual ke penawar pilihan dengan satu ketukan (bisa diurungkan). Untung dihitung setelah harga beli dan biaya perawatan. |
| Riwayat harga incaran | Catat harga barang incaran dari berbagai toko. Ada grafik harga dengan garis target, harga terendah beserta tokonya, dan pengingat target ikut memakai harga terbaru. Dibuka dari menu barang di Wishlist. |
| Catat pemakaian | Tombol Dipakai hari ini di kartu. Layar Pemakaian menunjukkan barang yang lama tidak disentuh, yang paling sering dipakai, dan biaya per pakainya. |
| Cek dobel lewat barcode | Simpan barcode atau ISBN kemasan. Memindai barcode di toko langsung menunjukkan apakah barangnya sudah ada di koleksi atau wishlist, tanpa internet. |
| Tabungan wishlist | Catat tabungan untuk tiap barang incaran, dengan kemajuan menuju harga target. |
| Daftar siap tukar | Tandai barang yang boleh ditukar, lalu kirim daftarnya ke teman bersama wishlist. |
| Kalender koleksi | Pembelian, penjualan, tukar, tempo pinjam, barang teman, garansi habis, kedaluwarsa, jadwal rawat, pelunasan, dan perkiraan tiba pesanan dalam satu kalender bulanan. |
| Pengingat foto perkembangan | Pilih diingatkan memotret lagi tiap minggu sampai tiap 3 bulan sejak foto terakhir. |
| Widget perawatan | Widget layar utama berisi jadwal perawatan yang sudah waktunya. |
| Catatan kerusakan | Keterangan dan foto bukti kerusakan; kondisi barang bisa ikut diturunkan sehingga skornya menyesuaikan. |
| Peringatan batas belanja | Saat mengisi harga, form menunjukkan sisa batas bulan ini. Kalau barang baru membuat belanja melewati batas, Kurasi bertanya dulu sebelum menyimpan. |
| Barang terkait | Hubungkan barang yang saling melengkapi, misalnya kamera dengan lensanya. Hubungannya dua arah dan tampil di kedua kartu. |
| Kedaluwarsa | Tanggal kedaluwarsa untuk barang habis pakai (film, parfum, tinta), dengan pengingat 30 hari, 7 hari, dan pada harinya, serta tampil di kalender. |
| Sinyal jual | Notifikasi saat nilai barang naik 25%, 50%, 100%, atau 200% dari harga belinya. Ambangnya dipilih di Pengaturan. |
| Pinjam dari teman | Catatan barang teman yang sedang kamu pinjam, dengan tenggat, pengingat, riwayat yang sudah dikembalikan, dan tampil di kalender. |
| Asal hadiah | Catat barang hadiah dari siapa dan untuk acara apa, lalu kirim pesan terima kasih yang sudah disiapkan. Hadiah yang belum dibalas muncul di daftar perhatian. |
| Tag bebas | Tag sendiri di tiap barang (misalnya langka, mau dijual), disarankan dari tag yang sudah ada, bisa dicari dan disaring di Binder serta disimpan di koleksi pintar. |
| Impor CSV | Tambah banyak barang dari Excel atau Google Sheets. Cukup ada kolom nama; koma, titik koma, berbagai format tanggal, dan hasil Ekspor CSV Kurasi sendiri dikenali. Nama yang sudah ada bisa dilewati. |
| Tambah banyak | Pilih sampai 30 foto dari galeri, isi nama dan harga singkat, lalu semuanya jadi kartu sekaligus. |
| Belanja per tahun | Grafik belanja dan hasil jual tiap bulan dalam setahun, bulan paling boros, dan belanja per koleksi. |
| Pre-order dan cicilan | Barang yang masih dipesan dicatat dengan uang muka, tenggat pelunasan, dan perkiraan tiba. Pembayaran bisa dicicil, pelunasan dan kedatangan diingatkan, tampil di kalender, dan semua pesanan terkumpul di layar Pesanan. |
| Kelengkapan | Daftar isi bawaan barang (dus, nota, kartu garansi, aksesori) dengan centang ada atau tidak. Tampil di kartu dan ikut ke teks iklan jual. |
| Penyusutan | Koleksi bisa diberi penyusutan tahunan (misalnya elektronik turun 20% per tahun). Nilai barangnya diturunkan sendiri dan tercatat di riwayat nilai. |
| Masa tunggu wishlist | Barang incaran diberi masa tunggu 7, 14, atau 30 hari sebelum dibeli. Saat selesai, Kurasi bertanya apakah masih mau. Membeli sebelum waktunya diminta konfirmasi dulu. |
| Tantangan tidak belanja | Target sekian hari tanpa membeli barang baru, dengan kemajuan, rekor, dan notifikasi saat tercapai. Form item memberi tahu kalau menyimpan barang akan mengulang hitungannya. |
| Cek dobel lewat foto | Foto sampul baru dibandingkan dengan sampul kartu yang sudah ada (sidik foto, tanpa internet). Kalau mirip sekali, kartu lamanya ditunjukkan. |
| Saran dari foto | Isi foto dikenali (ML Kit Image Labeling), lalu Kurasi menyarankan koleksi dan tag yang cocok untuk dipilih. |
| Batas isi koleksi | Koleksi bisa diberi batas jumlah barang. Saat penuh, Kurasi menunjukkan barang yang paling jarang dipakai sebelum menambah yang baru. |
| Pindah HP | Seluruh data dan foto dikirim langsung ke HP baru lewat Wi-Fi yang sama atau hotspot, cukup memindai QR. Sambungan dienkripsi dengan kunci sekali pakai dari QR, dan isinya diperiksa dulu sebelum mengganti data. |
| Rencana pewarisan | Tentukan barang mana nanti untuk siapa, beserta pesan untuk penerimanya. Daftarnya bisa dibagikan sebagai PDF, dengan atau tanpa nilai rupiah. |

## Teknologi

- Java 17, XML View (tanpa Compose), Material 3 sebagai dasar, gaya neobrutalism dibuat sendiri (drawable XML + Canvas)
- SQLite (`SQLiteOpenHelper`), 23 tabel dengan relasi `ON DELETE CASCADE`, skema versi 12
- ZXing (`core` untuk membuat QR, `zxing-android-embedded` untuk memindai)
- WorkManager untuk pengingat harian, BiometricPrompt untuk kunci, MediaRecorder dan MediaPlayer untuk cerita barang
- ML Kit lewat Google Play services (Subject Segmentation, Text Recognition, dan Image Labeling), model diunduh sekali dan berjalan di HP
- Font Barlow Condensed dan Barlow (lisensi OFL), disertakan di `res/font`

## Struktur

```
app/src/main/java/id/kurasi/app/
  data/    Models, Db (skema), Repo (semua query), Templates, SampleData, TrashBin, SharedCard, Merger
  ui/      Activity per layar, Dock, NeoSheet, LoanSheet, ReceiptSheet, TimelineSheet, Undo, Lock,
           SignatureSheet, SaleAdSheet, ReceiptFill, CareSheet, StorySheet, CardQrSheet, DamageSheet, LinkSheet,
           CsvImportSheet, OrdersActivity, HeirsActivity, MoveActivity, RestoreFlow, CostSheet,
           DocSheet, OfferSheet, PriceSheet
  ui/view/ CardRenderer (kartu di Canvas), CardView, ValueChartView, DonutView, ZoomImageView, GlassDock,
           CropView, SignatureView, RevealBurst, PhotoFit, PhotoTone, SpendChartView
  util/    Rarity (rumus skor), Analytics, Sales, Recap, Warranty, Timeline, ItemFilter, LoanReceipt,
           QrUtil, LabelPdf, ReportPdf, CertificatePdf, StatsCard, RecapCard, ReceiptCard, CsvExport,
           Backup, AutoBackup, ImageStore, Fmt, Neo, Prefs, Vision (ML Kit), ReceiptReader, PhotoColor,
           Duel, SaleAd, AdCollage, CollageCard, Anniversary, AnniversaryCard, SmartFilter, CareDue,
           CardCode, PriceGuess, Frames, SaleList, SaleCatalog, ProgressCompare, Span, Barcodes,
           Usage, Savings, TradeText, Damages, CalendarEvents, LocationLabel,
           Tags, Expiry, SellSignal, Budget, GiftText, CsvImport, PreOrder, Extras, Depreciation, WishWait,
           NoBuy, PhotoHash, SimilarPhotos, PhotoLabels, Capacity, Transfer, Heirs, HeirPdf, Costs,
           SealedFile, SetMembers, Docs, Offers, PriceLog
  notify/  Notifier, ReminderWorker
  widget/  KurasiWidget, CareWidget
docs/      Activity diagram, naskah video, dan catatan rancangan
```

## Skema database

```
collections(_id, name, color, template, prefix, position, frame, depreciation, max_items)
field_defs(_id, collection_id, name, type, options, position)
items(_id, collection_id, code, name, photo, price, value, condition, acquired_at, status,
      target_price, note, score, set_id, store, receipt_photo, warranty_until, created_at,
      sold_price, tier_override, sold_at, favorite, signature, location, story_audio,
      trade_with, trade_from, barcode, tradeable, saved, progress_every, expires_at, gift_from, gift_note,
      gift_thanked, tags, on_order, deposit, pay_due, arrive_eta, extras, wait_until, heir, heir_note)
item_values(item_id, field_id, value)        -- nilai field dinamis tiap item
value_history(_id, item_id, value, at)
loans(_id, item_id, borrower, loaned_at, due_at, returned_at)
sets(_id, name, target_count, members)     -- members: isi set, satu nama per baris
code_counters(prefix, last)                  -- nomor kode terakhir tiap awalan
item_photos(_id, item_id, path, position)    -- foto tambahan; sampul tetap di items.photo
trash(_id, collection_id, code, name, photo, deleted_at, data)  -- item terhapus, utuh sebagai JSON
smart_filters(_id, name, spec, position)     -- koleksi pintar: saringan Binder yang disimpan
care_tasks(_id, item_id, name, every_days, last_done, times_done, created_at)  -- jadwal perawatan
progress_photos(_id, item_id, path, taken_at, note)                           -- foto perkembangan
care_log(_id, care_id, item_id, done_at, note)                                -- riwayat perawatan
usage_log(_id, item_id, used_at)                                              -- catatan pemakaian
damage_notes(_id, item_id, at, note, photo, condition)                        -- catatan kerusakan
item_links(item_id, other_id)                                                 -- barang terkait, disimpan dua arah
borrowed_items(_id, name, owner, borrowed_at, due_at, returned_at, note)      -- barang teman yang dipinjam
item_costs(_id, item_id, at, amount, note)                                    -- biaya perawatan dan servis
item_docs(_id, item_id, name, path, kind, added_at)                           -- dokumen terlampir (PDF atau foto)
item_offers(_id, item_id, buyer, amount, at, note)                            -- tawaran pembeli
price_log(_id, item_id, at, price, store)                                     -- riwayat harga barang incaran
photo_hashes(path, hash)                     -- sidik foto sampul untuk cek dobel; dihitung ulang, tidak dicadangkan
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

Cadangan dari versi ini (skema 12) tidak bisa dipulihkan di aplikasi dengan skema lama, tetapi cadangan lama bisa
dipulihkan di versi ini. Memasang APK lama di atas data skema 12 membuat aplikasi tidak bisa dibuka. Cadangan
terkunci (.kurasi) hanya bisa dibuka versi ini ke atas.

## Foto data contoh

Foto untuk data contoh ada di `app/src/main/assets/sample`, diambil dari Wikimedia Commons dengan lisensi CC0, domain
publik, atau CC BY. Pembuat, sumber, dan lisensi tiap foto tercatat di `app/src/main/assets/sample/CREDITS.txt`. Foto
tersebut tetap di bawah lisensi aslinya dan tidak termasuk hak cipta di bawah ini.

## Hak cipta

© 2026 Kaka Anditya Pambayung. Semua hak dilindungi. Kode dipublikasikan agar bisa dilihat dan dipelajari; menyalin, mengubah, atau membagikan ulang memerlukan izin tertulis pemilik. Rincian ada di berkas [LICENSE](LICENSE).
