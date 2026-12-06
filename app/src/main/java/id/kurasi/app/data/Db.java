package id.kurasi.app.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Skema SQLite Kurasi. Semua relasi memakai ON DELETE CASCADE. */
public class Db extends SQLiteOpenHelper {
    private static final String NAME = "kurasi.db";
    private static final int VERSION = 12;

    public Db(Context context) {
        super(context, NAME, null, VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        if (!db.isReadOnly()) ensureIndexes(db);
    }

    /**
     * Indeks tabel anak yang dicari per barang: status pinjam di setiap baris daftar, riwayat nilai, dan hapus
     * berantai. Dibuat saat database dibuka, jadi database lama ikut mendapatkannya tanpa menaikkan versi skema,
     * dan aplikasi versi lama tetap bisa membaca database yang sama.
     */
    private static void ensureIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_loans_item ON loans(item_id, returned_at)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_value_history_item ON value_history(item_id, at)");
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE collections ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "color INTEGER NOT NULL,"
                + "template TEXT NOT NULL DEFAULT '',"
                + "prefix TEXT NOT NULL DEFAULT 'ITM',"
                + "position INTEGER NOT NULL DEFAULT 0,"
                + "frame TEXT NOT NULL DEFAULT '',"
                + "depreciation INTEGER NOT NULL DEFAULT 0,"
                + "max_items INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE field_defs ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "collection_id INTEGER NOT NULL REFERENCES collections(_id) ON DELETE CASCADE,"
                + "name TEXT NOT NULL,"
                + "type TEXT NOT NULL,"
                + "options TEXT NOT NULL DEFAULT '',"
                + "position INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE sets ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "target_count INTEGER NOT NULL DEFAULT 0,"
                + "members TEXT NOT NULL DEFAULT '')");

        db.execSQL("CREATE TABLE items ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "collection_id INTEGER NOT NULL REFERENCES collections(_id) ON DELETE CASCADE,"
                + "code TEXT NOT NULL,"
                + "name TEXT NOT NULL,"
                + "photo TEXT NOT NULL DEFAULT '',"
                + "price INTEGER NOT NULL DEFAULT 0,"
                + "value INTEGER NOT NULL DEFAULT 0,"
                + "condition TEXT NOT NULL DEFAULT 'BARU',"
                + "acquired_at INTEGER NOT NULL DEFAULT 0,"
                + "status TEXT NOT NULL DEFAULT 'OWNED',"
                + "target_price INTEGER NOT NULL DEFAULT 0,"
                + "note TEXT NOT NULL DEFAULT '',"
                + "score INTEGER NOT NULL DEFAULT 0,"
                + "set_id INTEGER NOT NULL DEFAULT 0,"
                + "store TEXT NOT NULL DEFAULT '',"
                + "receipt_photo TEXT NOT NULL DEFAULT '',"
                + "warranty_until INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL DEFAULT 0,"
                + "sold_price INTEGER NOT NULL DEFAULT 0,"
                + "tier_override INTEGER NOT NULL DEFAULT -1,"
                + "sold_at INTEGER NOT NULL DEFAULT 0,"
                + "favorite INTEGER NOT NULL DEFAULT 0,"
                + "signature TEXT NOT NULL DEFAULT '',"
                + "location TEXT NOT NULL DEFAULT '',"
                + "story_audio TEXT NOT NULL DEFAULT '',"
                + "trade_with TEXT NOT NULL DEFAULT '',"
                + "trade_from TEXT NOT NULL DEFAULT '',"
                + "barcode TEXT NOT NULL DEFAULT '',"
                + "tradeable INTEGER NOT NULL DEFAULT 0,"
                + "saved INTEGER NOT NULL DEFAULT 0,"
                + "progress_every INTEGER NOT NULL DEFAULT 0,"
                + "expires_at INTEGER NOT NULL DEFAULT 0,"
                + "gift_from TEXT NOT NULL DEFAULT '',"
                + "gift_note TEXT NOT NULL DEFAULT '',"
                + "gift_thanked INTEGER NOT NULL DEFAULT 0,"
                + "tags TEXT NOT NULL DEFAULT '',"
                + "on_order INTEGER NOT NULL DEFAULT 0,"
                + "deposit INTEGER NOT NULL DEFAULT 0,"
                + "pay_due INTEGER NOT NULL DEFAULT 0,"
                + "arrive_eta INTEGER NOT NULL DEFAULT 0,"
                + "extras TEXT NOT NULL DEFAULT '',"
                + "wait_until INTEGER NOT NULL DEFAULT 0,"
                + "heir TEXT NOT NULL DEFAULT '',"
                + "heir_note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_items_collection ON items(collection_id)");

        db.execSQL("CREATE TABLE item_values ("
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "field_id INTEGER NOT NULL REFERENCES field_defs(_id) ON DELETE CASCADE,"
                + "value TEXT NOT NULL,"
                + "PRIMARY KEY (item_id, field_id))");

        db.execSQL("CREATE TABLE value_history ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "value INTEGER NOT NULL,"
                + "at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE loans ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "borrower TEXT NOT NULL,"
                + "loaned_at INTEGER NOT NULL,"
                + "due_at INTEGER NOT NULL,"
                + "returned_at INTEGER NOT NULL DEFAULT 0)");

        CodeBook.createTable(db);
        createPhotosAndTrash(db);
        createSmartFilters(db);
        createCareAndProgress(db);
        createLogs(db);
        createLinksAndBorrowed(db);
        createPhotoHashes(db);
        createCosts(db);
        createDocsOffersPrices(db);
    }

    /** Tabel yang lahir di versi 12: lampiran dokumen, tawaran pembeli, dan riwayat harga incaran. */
    private static void createDocsOffersPrices(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE item_docs ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "name TEXT NOT NULL,"
                + "path TEXT NOT NULL,"
                + "kind TEXT NOT NULL DEFAULT 'PDF',"
                + "added_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_docs_item ON item_docs(item_id)");
        db.execSQL("CREATE TABLE item_offers ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "buyer TEXT NOT NULL,"
                + "amount INTEGER NOT NULL,"
                + "at INTEGER NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_offers_item ON item_offers(item_id)");
        db.execSQL("CREATE TABLE price_log ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "at INTEGER NOT NULL,"
                + "price INTEGER NOT NULL,"
                + "store TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_prices_item ON price_log(item_id, at)");
    }

    /** Tabel yang lahir di versi 11: biaya perawatan dan servis tiap barang. */
    private static void createCosts(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE item_costs ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "at INTEGER NOT NULL,"
                + "amount INTEGER NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_costs_item ON item_costs(item_id, at)");
    }

    /**
     * Tabel yang lahir di versi 10: sidik foto sampul untuk mencari foto yang mirip. Isinya hanya hitungan ulang
     * dari berkas foto, jadi tidak ikut dicadangkan; baris yang fotonya sudah tidak dipakai dibuang sendiri.
     */
    private static void createPhotoHashes(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE photo_hashes ("
                + "path TEXT PRIMARY KEY,"
                + "hash INTEGER NOT NULL)");
    }

    /** Tabel yang lahir di versi 9: barang yang saling terkait, dan barang teman yang sedang dipinjam. */
    private static void createLinksAndBorrowed(SQLiteDatabase db) {
        // satu pasangan disimpan dua arah, jadi barang terkait cukup dicari dari kolom item_id
        db.execSQL("CREATE TABLE item_links ("
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "other_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "PRIMARY KEY (item_id, other_id))");
        db.execSQL("CREATE INDEX idx_links_other ON item_links(other_id)");
        // barang milik orang lain tidak masuk tabel items, supaya tidak ikut dihitung sebagai koleksi
        db.execSQL("CREATE TABLE borrowed_items ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "owner TEXT NOT NULL DEFAULT '',"
                + "borrowed_at INTEGER NOT NULL,"
                + "due_at INTEGER NOT NULL DEFAULT 0,"
                + "returned_at INTEGER NOT NULL DEFAULT 0,"
                + "note TEXT NOT NULL DEFAULT '')");
    }

    /** Tabel yang lahir di versi 8: riwayat perawatan, catatan pemakaian, dan catatan kerusakan. */
    private static void createLogs(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE care_log ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "care_id INTEGER NOT NULL REFERENCES care_tasks(_id) ON DELETE CASCADE,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "done_at INTEGER NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_care_log_care ON care_log(care_id, done_at)");
        db.execSQL("CREATE TABLE usage_log ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "used_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_usage_item ON usage_log(item_id, used_at)");
        db.execSQL("CREATE TABLE damage_notes ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "at INTEGER NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '',"
                + "photo TEXT NOT NULL DEFAULT '',"
                + "condition TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_damage_item ON damage_notes(item_id, at)");
    }

    /** Tabel yang lahir di versi 7: jadwal perawatan dan foto perkembangan tiap barang. */
    private static void createCareAndProgress(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE care_tasks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "name TEXT NOT NULL,"
                + "every_days INTEGER NOT NULL,"
                + "last_done INTEGER NOT NULL DEFAULT 0,"
                + "times_done INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_care_item ON care_tasks(item_id)");
        db.execSQL("CREATE TABLE progress_photos ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "path TEXT NOT NULL,"
                + "taken_at INTEGER NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_progress_item ON progress_photos(item_id, taken_at)");
    }

    /** Tabel yang lahir di versi 6: koleksi pintar. */
    private static void createSmartFilters(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE smart_filters ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "spec TEXT NOT NULL,"
                + "position INTEGER NOT NULL DEFAULT 0)");
    }

    /** Tabel yang lahir di versi 4: foto tambahan tiap item, dan tempat sampah. */
    private static void createPhotosAndTrash(SQLiteDatabase db) {
        // foto sampul tetap di items.photo; tabel ini hanya foto tambahannya
        db.execSQL("CREATE TABLE item_photos ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_id INTEGER NOT NULL REFERENCES items(_id) ON DELETE CASCADE,"
                + "path TEXT NOT NULL,"
                + "position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_item_photos_item ON item_photos(item_id)");
        // item yang dihapus disimpan utuh sebagai JSON, jadi query daftar item tidak perlu menyaring apa pun
        db.execSQL("CREATE TABLE trash ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "collection_id INTEGER NOT NULL REFERENCES collections(_id) ON DELETE CASCADE,"
                + "code TEXT NOT NULL,"
                + "name TEXT NOT NULL,"
                + "photo TEXT NOT NULL DEFAULT '',"
                + "deleted_at INTEGER NOT NULL,"
                + "data TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Versi 2: harga jual untuk item terjual, dan tier kartu yang bisa diatur manual (-1 = otomatis).
        // Data lama tetap utuh, hanya menambah dua kolom dengan nilai bawaan.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE items ADD COLUMN sold_price INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN tier_override INTEGER NOT NULL DEFAULT -1");
        }
        // Versi 3: nomor kode dicatat supaya tidak dipakai ulang, dan kode yang terlanjur dobel dibereskan.
        if (oldVersion < 3) {
            CodeBook.createTable(db);
            CodeBook.repair(db);
        }
        // Versi 4: tanggal jual (0 = tidak tercatat), foto tambahan, dan tempat sampah.
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE items ADD COLUMN sold_at INTEGER NOT NULL DEFAULT 0");
            createPhotosAndTrash(db);
        }
        // Versi 5: tanda favorit.
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE items ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0");
        }
        // Versi 6: tanda tangan di kartu, dan koleksi pintar.
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE items ADD COLUMN signature TEXT NOT NULL DEFAULT ''");
            createSmartFilters(db);
        }
        // Versi 7: lokasi simpan, rekaman cerita, catatan tukar, gaya bingkai koleksi,
        // jadwal perawatan, dan foto perkembangan.
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE items ADD COLUMN location TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN story_audio TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN trade_with TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN trade_from TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE collections ADD COLUMN frame TEXT NOT NULL DEFAULT ''");
            createCareAndProgress(db);
        }
        // Versi 8: barcode, tanda siap tukar, tabungan wishlist, pengingat foto perkembangan,
        // riwayat perawatan, catatan pemakaian, dan catatan kerusakan.
        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE items ADD COLUMN barcode TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN tradeable INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN saved INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN progress_every INTEGER NOT NULL DEFAULT 0");
            createLogs(db);
        }
        // Versi 9: tanggal kedaluwarsa, asal hadiah, tag, barang terkait, dan barang yang dipinjam dari teman.
        if (oldVersion < 9) {
            db.execSQL("ALTER TABLE items ADD COLUMN expires_at INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN gift_from TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN gift_note TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN gift_thanked INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN tags TEXT NOT NULL DEFAULT ''");
            createLinksAndBorrowed(db);
        }
        // Versi 10: pre-order, kelengkapan, masa tunggu wishlist, rencana pewarisan, penyusutan dan batas isi
        // koleksi, dan sidik foto untuk cek dobel.
        if (oldVersion < 10) {
            db.execSQL("ALTER TABLE items ADD COLUMN on_order INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN deposit INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN pay_due INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN arrive_eta INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN extras TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN wait_until INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE items ADD COLUMN heir TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN heir_note TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE collections ADD COLUMN depreciation INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE collections ADD COLUMN max_items INTEGER NOT NULL DEFAULT 0");
            createPhotoHashes(db);
        }
        // Versi 11: biaya perawatan dan servis, dan daftar isi seri untuk kartu bayangan.
        if (oldVersion < 11) {
            createCosts(db);
            db.execSQL("ALTER TABLE sets ADD COLUMN members TEXT NOT NULL DEFAULT ''");
        }
        // Versi 12: lampiran dokumen, tawaran pembeli, dan riwayat harga incaran.
        if (oldVersion < 12) {
            createDocsOffersPrices(db);
        }
    }
}
