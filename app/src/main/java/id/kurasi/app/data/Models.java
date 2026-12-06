package id.kurasi.app.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Kumpulan model data sederhana (tanpa logika) yang dipakai di seluruh aplikasi. */
public final class Models {
    private Models() {}

    // Tipe field dinamis
    public static final String T_TEXT = "TEXT";
    public static final String T_NUMBER = "NUMBER";
    public static final String T_DATE = "DATE";
    public static final String T_CHOICE = "CHOICE";

    // Status item
    public static final String S_OWNED = "OWNED";
    public static final String S_WISHLIST = "WISHLIST";
    public static final String S_SOLD = "SOLD";

    // Kondisi item (urut dari terbaik)
    public static final String[] CONDITIONS = {"BARU", "MULUS", "BAGUS", "BEKAS"};

    public static class Collection {
        public long id;
        public String name = "";
        public int color;
        public String template = "";
        public String prefix = "";
        public int position;
        /** Gaya bingkai kartu (lihat util.Frames). Kosong = standar. */
        public String frame = "";
        /** Penyusutan nilai otomatis, persen per tahun. 0 = mati (lihat util.Depreciation). */
        public int depreciation;
        /** Batas jumlah barang dimiliki di koleksi ini. 0 = tanpa batas (lihat util.Capacity). */
        public int maxItems;
        public List<FieldDef> fields = new ArrayList<>();
    }

    public static class FieldDef {
        public long id;
        public long collectionId;
        public String name = "";
        public String type = T_TEXT;
        /** Pilihan dipisah koma, hanya dipakai untuk tipe CHOICE. */
        public String options = "";
        public int position;

        public List<String> optionList() {
            List<String> out = new ArrayList<>();
            for (String s : options.split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) out.add(t);
            }
            return out;
        }
    }

    /** Serializable supaya isian form bisa disimpan saat Android menutup aplikasi di latar belakang. */
    public static class Item implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        public long id;
        public long collectionId;
        public String code = "";
        public String name = "";
        public String photo = "";
        public long price;
        public long value;
        public String condition = "BARU";
        public long acquiredAt;
        public String status = S_OWNED;
        public long targetPrice;
        public String note = "";
        public int score;
        public long setId;
        public String store = "";
        public String receiptPhoto = "";
        public long warrantyUntil;
        public long createdAt;
        /** Harga jual, hanya berarti kalau status Terjual. 0 = belum dicatat. */
        public long soldPrice;
        /** Tier yang diatur sendiri (urutan Rarity). -1 = otomatis dari skor. */
        public int tierOverride = -1;
        /** Tanggal jual, hanya berarti kalau status Terjual. 0 = tidak tercatat. */
        public long soldAt;
        public boolean favorite;
        /** Path gambar tanda tangan (PNG transparan) yang tampil di kartu. Kosong = tidak ada. */
        public String signature = "";
        /** Tempat barang disimpan, misalnya "Rak buku atas". Kosong = belum dicatat. */
        public String location = "";
        /** Path rekaman suara cerita barang (.m4a). Kosong = tidak ada. */
        public String storyAudio = "";
        /** Barang yang didapat dari tukar, hanya berarti kalau status Terjual. Kosong = dijual biasa. */
        public String tradeWith = "";
        /** Teman tukar, boleh kosong. */
        public String tradeFrom = "";
        /** Barcode atau ISBN kemasan, hanya angka. Kosong = tidak dicatat. */
        public String barcode = "";
        /** Barang dimiliki yang boleh ditukar dengan teman. */
        public boolean tradeable;
        /** Tabungan yang sudah terkumpul untuk barang wishlist. */
        public long saved;
        /** Ingatkan foto perkembangan tiap sekian hari. 0 = mati. */
        public int progressEvery;
        /** Tanggal kedaluwarsa barang habis pakai. 0 = tidak dicatat. */
        public long expiresAt;
        /** Pemberi hadiah. Kosong = barang dibeli sendiri. */
        public String giftFrom = "";
        /** Acara pemberian hadiah, misalnya Ulang tahun. */
        public String giftNote = "";
        /** Sudah berterima kasih ke pemberi hadiah. */
        public boolean giftThanked;
        /** Tag bebas dipisah koma, huruf kecil semua (lihat util.Tags). */
        public String tags = "";
        /** Barang dimiliki yang masih dipesan (pre-order) dan belum datang. */
        public boolean onOrder;
        /** Uang yang sudah dibayar untuk pesanan (DP atau cicilan). Harga beli tetap harga totalnya. */
        public long deposit;
        /** Batas pelunasan pesanan. 0 = tidak dicatat. */
        public long payDue;
        /** Perkiraan pesanan tiba. 0 = tidak dicatat. */
        public long arriveEta;
        /** Kelengkapan barang, misalnya dus dan nota (lihat util.Extras). Kosong = tidak dicatat. */
        public String extras = "";
        /** Barang wishlist ditahan dulu sampai tanggal ini sebelum dibeli. 0 = tanpa masa tunggu. */
        public long waitUntil;
        /** Nanti barang ini untuk siapa (rencana pewarisan). Kosong = belum ditentukan. */
        public String heir = "";
        /** Pesan untuk penerimanya, boleh kosong. */
        public String heirNote = "";
        /** Path foto selain sampul. null = belum dibaca, jadi menyimpan item tidak mengubahnya. */
        public java.util.ArrayList<String> morePhotos;
        /** Nilai field dinamis: id field -> isi. */
        public Map<Long, String> values = new HashMap<>();
        // Diisi dari JOIN saat daftar dimuat
        public String collectionName = "";
        public int collectionColor;
        public String collectionFrame = "";
        public boolean loaned;

        /** Barang yang dilepas dengan cara ditukar, bukan dijual. */
        public boolean traded() {
            return Models.S_SOLD.equals(status) && tradeWith != null && !tradeWith.trim().isEmpty();
        }
    }

    /** Satu jadwal perawatan barang, misalnya "Siram" tiap 3 hari. */
    public static class Care {
        public long id;
        public long itemId;
        public String name = "";
        public int everyDays = 7;
        /** Terakhir dirawat, 0 = belum pernah sejak jadwal dibuat. */
        public long lastDone;
        public int timesDone;
        public long createdAt;
        // diisi dari JOIN untuk daftar semua jadwal
        public String itemName = "";
        public String itemCode = "";
        public String itemPhoto = "";
    }

    /** Satu catatan perawatan yang sudah dilakukan. */
    public static class CareLog {
        public long id;
        public long careId;
        public long itemId;
        public long doneAt;
        public String note = "";
    }

    /** Satu catatan kerusakan barang. */
    public static class Damage {
        public long id;
        public long itemId;
        public long at;
        public String note = "";
        public String photo = "";
        /** Kondisi barang setelah rusak. Kosong = kondisi tidak diubah. */
        public String condition = "";
    }

    /** Satu foto perkembangan barang. */
    public static class Progress {
        public long id;
        public long itemId;
        public String path = "";
        public long takenAt;
        public String note = "";
    }

    public static class Loan {
        public long id;
        public long itemId;
        public String borrower = "";
        public long loanedAt;
        public long dueAt;
        public long returnedAt;
        public String itemName = "";
        public String itemCode = "";
        public String itemPhoto = "";
    }

    /** Satu item di tempat sampah. */
    public static class Trash {
        public long id;
        public String code = "";
        public String name = "";
        public String photo = "";
        public String collectionName = "";
        public long deletedAt;
    }

    public static class ValueRecord {
        public long id;
        public long itemId;
        public long value;
        public long at;
    }

    public static class SetDef {
        public long id;
        public String name = "";
        public int targetCount;
        public int count;
        /** Nama barang anggota seri, satu per baris (lihat util.SetMembers). Kosong = belum didaftar. */
        public String members = "";
    }

    /** Dokumen terlampir pada satu barang: PDF atau gambar (sertifikat keaslian, buku manual, kartu garansi). */
    public static class Doc {
        public long id;
        public long itemId;
        public String name = "";
        public String path = "";
        /** "PDF" atau "IMG". */
        public String kind = "PDF";
        public long addedAt;
    }

    /** Tawaran seorang pembeli untuk barang yang dimiliki. */
    public static class Offer {
        public long id;
        public long itemId;
        public String buyer = "";
        public long amount;
        public long at;
        public String note = "";
    }

    /** Harga barang incaran yang pernah dicatat, beserta tokonya. */
    public static class PricePoint {
        public long id;
        public long itemId;
        public long at;
        public long price;
        public String store = "";
    }

    /** Biaya perawatan atau servis satu barang. */
    public static class Cost {
        public long id;
        public long itemId;
        public long at;
        public long amount;
        public String note = "";
    }

    /** Koleksi pintar: saringan Binder yang disimpan dengan nama (lihat util.SmartFilter). */
    public static class Smart {
        public long id;
        public String name = "";
        public String spec = "";
    }

    public static class Stat {
        public String label = "";
        public int color;
        public long amount;
        public int count;
    }

    /** Barang milik teman yang sedang kita pinjam. */
    public static class Borrowed {
        public long id;
        public String name = "";
        public String owner = "";
        public long borrowedAt;
        /** Tanggal harus dikembalikan. 0 = tanpa tenggat. */
        public long dueAt;
        /** 0 = masih di tangan kita. */
        public long returnedAt;
        public String note = "";
    }
}
