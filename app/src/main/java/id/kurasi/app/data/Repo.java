package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import id.kurasi.app.util.Fmt;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Models.SetDef;
import id.kurasi.app.data.Models.Stat;
import id.kurasi.app.data.Models.ValueRecord;
import id.kurasi.app.util.Rarity;

/** Semua akses database lewat sini. Satu instance untuk seluruh aplikasi. */
public final class Repo {
    private static Repo instance;
    private final Db helper;

    private Repo(Context c) {
        helper = new Db(c.getApplicationContext());
    }

    public static synchronized Repo get(Context c) {
        if (instance == null) instance = new Repo(c);
        return instance;
    }

    private SQLiteDatabase r() {
        return helper.getReadableDatabase();
    }

    private SQLiteDatabase w() {
        return helper.getWritableDatabase();
    }

    // =========================================================== KOLEKSI

    public List<Collection> collections() {
        List<Collection> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM collections ORDER BY position, _id", null)) {
            while (c.moveToNext()) {
                Collection col = readCollection(c);
                col.fields = fieldsOf(col.id);
                out.add(col);
            }
        }
        return out;
    }

    public Collection collection(long id) {
        try (Cursor c = r().rawQuery("SELECT * FROM collections WHERE _id=?", new String[]{"" + id})) {
            if (!c.moveToFirst()) return null;
            Collection col = readCollection(c);
            col.fields = fieldsOf(id);
            return col;
        }
    }

    private Collection readCollection(Cursor c) {
        Collection col = new Collection();
        col.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        col.name = c.getString(c.getColumnIndexOrThrow("name"));
        col.color = id.kurasi.app.util.Neo.soften(c.getInt(c.getColumnIndexOrThrow("color")));
        col.template = c.getString(c.getColumnIndexOrThrow("template"));
        col.prefix = c.getString(c.getColumnIndexOrThrow("prefix"));
        col.position = c.getInt(c.getColumnIndexOrThrow("position"));
        col.frame = c.getString(c.getColumnIndexOrThrow("frame"));
        col.depreciation = c.getInt(c.getColumnIndexOrThrow("depreciation"));
        col.maxItems = c.getInt(c.getColumnIndexOrThrow("max_items"));
        return col;
    }

    public List<FieldDef> fieldsOf(long collectionId) {
        List<FieldDef> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM field_defs WHERE collection_id=? ORDER BY position, _id",
                new String[]{"" + collectionId})) {
            while (c.moveToNext()) {
                FieldDef f = new FieldDef();
                f.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                f.collectionId = collectionId;
                f.name = c.getString(c.getColumnIndexOrThrow("name"));
                f.type = c.getString(c.getColumnIndexOrThrow("type"));
                f.options = c.getString(c.getColumnIndexOrThrow("options"));
                f.position = c.getInt(c.getColumnIndexOrThrow("position"));
                out.add(f);
            }
        }
        return out;
    }

    /** Simpan koleksi beserta field-nya. Field yang tidak ada lagi di daftar akan dihapus. */
    public long saveCollection(Collection col) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("name", col.name);
            v.put("color", col.color);
            v.put("template", col.template);
            v.put("prefix", col.prefix == null || col.prefix.isEmpty() ? "ITM" : col.prefix);
            v.put("frame", col.frame == null ? "" : col.frame);
            v.put("depreciation", Math.max(0, Math.min(99, col.depreciation)));
            v.put("max_items", Math.max(0, col.maxItems));
            if (col.id == 0) {
                v.put("position", countRows("collections"));
                col.id = d.insertOrThrow("collections", null, v);
            } else {
                d.update("collections", v, "_id=?", new String[]{"" + col.id});
            }
            Set<Long> keep = new HashSet<>();
            for (FieldDef f : col.fields) if (f.id != 0) keep.add(f.id);
            Set<Long> dates = new HashSet<>();
            for (FieldDef old : fieldsOf(col.id)) {
                if (!keep.contains(old.id)) d.delete("field_defs", "_id=?", new String[]{"" + old.id});
                else if (Models.T_DATE.equals(old.type)) dates.add(old.id);
            }
            int pos = 0;
            for (FieldDef f : col.fields) {
                ContentValues fv = new ContentValues();
                fv.put("collection_id", col.id);
                fv.put("name", f.name);
                fv.put("type", f.type);
                fv.put("options", f.options);
                fv.put("position", pos++);
                if (f.id == 0) f.id = d.insertOrThrow("field_defs", null, fv);
                else d.update("field_defs", fv, "_id=?", new String[]{"" + f.id});
                if (dates.contains(f.id) && !Models.T_DATE.equals(f.type)) convertDateValues(d, f);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return col.id;
    }

    /** Detail yang tadinya tanggal disimpan sebagai angka milidetik; ubah supaya tetap terbaca. */
    private void convertDateValues(SQLiteDatabase d, FieldDef f) {
        String[] id = {"" + f.id};
        Map<String, String> changed = new HashMap<>();
        try (Cursor c = d.rawQuery("SELECT DISTINCT value FROM item_values WHERE field_id=?", id)) {
            while (c.moveToNext()) {
                String old = c.getString(0);
                if (old != null) changed.put(old, Fmt.fromStoredDate(old, Models.T_NUMBER.equals(f.type)));
            }
        }
        for (Map.Entry<String, String> e : changed.entrySet()) {
            ContentValues v = new ContentValues();
            v.put("value", e.getValue());
            d.update("item_values", v, "field_id=? AND value=?", new String[]{id[0], e.getKey()});
        }
    }

    /** Jumlah item yang sudah mengisi detail ini. */
    public int filledCount(long fieldId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM item_values WHERE field_id=?", new String[]{"" + fieldId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public void deleteCollection(long id) {
        w().delete("collections", "_id=?", new String[]{"" + id});
    }

    public int itemCount(long collectionId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM items WHERE collection_id=? AND status<>'WISHLIST'",
                new String[]{"" + collectionId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private int countRows(String table) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    // =========================================================== ITEM

    private static final String ITEM_SELECT = "SELECT i.*, c.name AS cname, c.color AS ccolor, c.frame AS cframe, "
            + "(SELECT COUNT(*) FROM loans l WHERE l.item_id=i._id AND l.returned_at=0) AS loaned "
            + "FROM items i JOIN collections c ON c._id=i.collection_id";

    /**
     * @param collectionId 0 = semua koleksi
     * @param status       null = semua, "NOT_WISHLIST" = pemilik + terjual, atau status tertentu
     * @param query        pencarian nama, kode, catatan, atau detail item; boleh kosong
     */
    public List<Item> items(long collectionId, String status, String query) {
        return items(collectionId, status, query, SORT_NEWEST);
    }

    // Pilihan urutan daftar item
    public static final int SORT_NEWEST = 0, SORT_SCORE = 1, SORT_PRICE = 2, SORT_NAME = 3, SORT_OLDEST = 4;

    private static String orderBy(int sort) {
        switch (sort) {
            case SORT_SCORE: return "i.score DESC, i.name COLLATE NOCASE ASC";
            case SORT_PRICE: return "i.value DESC, i.name COLLATE NOCASE ASC";
            case SORT_NAME: return "i.name COLLATE NOCASE ASC";
            // paling lama dimiliki dulu; yang tanggal belinya kosong ditaruh paling akhir
            case SORT_OLDEST: return "i.acquired_at<=0, i.acquired_at ASC, i.name COLLATE NOCASE ASC";
            default: return "i.created_at DESC, i._id DESC";
        }
    }

    /** Sama seperti items(...) tetapi urutan bisa dipilih (SORT_*). */
    public List<Item> items(long collectionId, String status, String query, int sort) {
        StringBuilder sql = new StringBuilder(ITEM_SELECT).append(" WHERE 1=1");
        List<String> args = new ArrayList<>();
        if (collectionId > 0) {
            sql.append(" AND i.collection_id=?");
            args.add("" + collectionId);
        }
        if ("NOT_WISHLIST".equals(status)) sql.append(" AND i.status<>'WISHLIST'");
        else if (status != null) {
            sql.append(" AND i.status=?");
            args.add(status);
        }
        if (query != null && !query.trim().isEmpty()) {
            // cari di nama, kode, catatan, dan detail buatan pengguna (kecuali tanggal, yang tersimpan sebagai angka)
            sql.append(" AND (i.name LIKE ? OR i.code LIKE ? OR i.note LIKE ? OR i.location LIKE ? OR i.tags LIKE ? OR EXISTS ("
                    + "SELECT 1 FROM item_values v JOIN field_defs f ON f._id=v.field_id "
                    + "WHERE v.item_id=i._id AND f.type<>'DATE' AND v.value LIKE ?))");
            String q = "%" + query.trim() + "%";
            for (int i = 0; i < 6; i++) args.add(q);
        }
        sql.append(" ORDER BY ").append(orderBy(sort));
        return readItems(sql.toString(), args.toArray(new String[0]));
    }

    /** Barang dimiliki yang garansinya berakhir setelah [from] dan paling lambat [to]. */
    public List<Item> warrantyEndingBetween(long from, long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.warranty_until>? AND i.warranty_until<=?"
                + " ORDER BY " + orderBy(SORT_NEWEST), new String[]{"" + from, "" + to});
    }

    /** Barang wishlist yang harganya sudah sama dengan atau di bawah target. */
    public List<Item> wishlistAtTarget() {
        return readItems(ITEM_SELECT + " WHERE i.status='WISHLIST' AND i.target_price>0 AND i.price>0"
                + " AND i.price<=i.target_price ORDER BY " + orderBy(SORT_NEWEST), null);
    }

    private List<Item> readItems(String sql, String[] args) {
        List<Item> out = new ArrayList<>();
        try (Cursor c = r().rawQuery(sql, args)) {
            ItemColumns k = new ItemColumns(c);
            while (c.moveToNext()) out.add(readItem(c, k));
        }
        return out;
    }

    public Item item(long id) {
        try (Cursor c = r().rawQuery(ITEM_SELECT + " WHERE i._id=?", new String[]{"" + id})) {
            if (!c.moveToFirst()) return null;
            Item it = readItem(c, new ItemColumns(c));
            try (Cursor v = r().rawQuery("SELECT field_id, value FROM item_values WHERE item_id=?",
                    new String[]{"" + id})) {
                while (v.moveToNext()) it.values.put(v.getLong(0), v.getString(1));
            }
            it.morePhotos = new ArrayList<>();
            try (Cursor p = r().rawQuery("SELECT path FROM item_photos WHERE item_id=? ORDER BY position, _id",
                    new String[]{"" + id})) {
                while (p.moveToNext()) it.morePhotos.add(p.getString(0));
            }
            return it;
        }
    }

    public Item itemByCode(String code) {
        try (Cursor c = r().rawQuery("SELECT _id FROM items WHERE code=? ORDER BY _id", new String[]{code})) {
            return c.moveToFirst() ? item(c.getLong(0)) : null;
        }
    }

    /** Posisi kolom item, dicari sekali per kueri, bukan sekali per baris. */
    private static final class ItemColumns {
        final int id, collectionId, code, name, photo, price, value, condition, acquiredAt, status, targetPrice,
                note, score, setId, store, receiptPhoto, warrantyUntil, createdAt, soldPrice, tierOverride, soldAt,
                favorite, signature, location, storyAudio, tradeWith, tradeFrom, barcode, tradeable, saved, progressEvery,
                expiresAt, giftFrom, giftNote, giftThanked, tags, onOrder, deposit, payDue, arriveEta, extras,
                waitUntil, heir, heirNote, collectionName, collectionColor,
                collectionFrame, loaned;

        ItemColumns(Cursor c) {
            id = c.getColumnIndexOrThrow("_id");
            collectionId = c.getColumnIndexOrThrow("collection_id");
            code = c.getColumnIndexOrThrow("code");
            name = c.getColumnIndexOrThrow("name");
            photo = c.getColumnIndexOrThrow("photo");
            price = c.getColumnIndexOrThrow("price");
            value = c.getColumnIndexOrThrow("value");
            condition = c.getColumnIndexOrThrow("condition");
            acquiredAt = c.getColumnIndexOrThrow("acquired_at");
            status = c.getColumnIndexOrThrow("status");
            targetPrice = c.getColumnIndexOrThrow("target_price");
            note = c.getColumnIndexOrThrow("note");
            score = c.getColumnIndexOrThrow("score");
            setId = c.getColumnIndexOrThrow("set_id");
            store = c.getColumnIndexOrThrow("store");
            receiptPhoto = c.getColumnIndexOrThrow("receipt_photo");
            warrantyUntil = c.getColumnIndexOrThrow("warranty_until");
            createdAt = c.getColumnIndexOrThrow("created_at");
            soldPrice = c.getColumnIndexOrThrow("sold_price");
            tierOverride = c.getColumnIndexOrThrow("tier_override");
            soldAt = c.getColumnIndexOrThrow("sold_at");
            favorite = c.getColumnIndexOrThrow("favorite");
            signature = c.getColumnIndexOrThrow("signature");
            location = c.getColumnIndexOrThrow("location");
            storyAudio = c.getColumnIndexOrThrow("story_audio");
            tradeWith = c.getColumnIndexOrThrow("trade_with");
            tradeFrom = c.getColumnIndexOrThrow("trade_from");
            barcode = c.getColumnIndexOrThrow("barcode");
            tradeable = c.getColumnIndexOrThrow("tradeable");
            saved = c.getColumnIndexOrThrow("saved");
            progressEvery = c.getColumnIndexOrThrow("progress_every");
            expiresAt = c.getColumnIndexOrThrow("expires_at");
            giftFrom = c.getColumnIndexOrThrow("gift_from");
            giftNote = c.getColumnIndexOrThrow("gift_note");
            giftThanked = c.getColumnIndexOrThrow("gift_thanked");
            tags = c.getColumnIndexOrThrow("tags");
            onOrder = c.getColumnIndexOrThrow("on_order");
            deposit = c.getColumnIndexOrThrow("deposit");
            payDue = c.getColumnIndexOrThrow("pay_due");
            arriveEta = c.getColumnIndexOrThrow("arrive_eta");
            extras = c.getColumnIndexOrThrow("extras");
            waitUntil = c.getColumnIndexOrThrow("wait_until");
            heir = c.getColumnIndexOrThrow("heir");
            heirNote = c.getColumnIndexOrThrow("heir_note");
            collectionFrame = c.getColumnIndexOrThrow("cframe");
            collectionName = c.getColumnIndexOrThrow("cname");
            collectionColor = c.getColumnIndexOrThrow("ccolor");
            loaned = c.getColumnIndexOrThrow("loaned");
        }
    }

    private Item readItem(Cursor c, ItemColumns k) {
        Item it = new Item();
        it.id = c.getLong(k.id);
        it.collectionId = c.getLong(k.collectionId);
        it.code = c.getString(k.code);
        it.name = c.getString(k.name);
        it.photo = c.getString(k.photo);
        it.price = c.getLong(k.price);
        it.value = c.getLong(k.value);
        it.condition = c.getString(k.condition);
        it.acquiredAt = c.getLong(k.acquiredAt);
        it.status = c.getString(k.status);
        it.targetPrice = c.getLong(k.targetPrice);
        it.note = c.getString(k.note);
        it.score = c.getInt(k.score);
        it.setId = c.getLong(k.setId);
        it.store = c.getString(k.store);
        it.receiptPhoto = c.getString(k.receiptPhoto);
        it.warrantyUntil = c.getLong(k.warrantyUntil);
        it.createdAt = c.getLong(k.createdAt);
        it.soldPrice = c.getLong(k.soldPrice);
        it.tierOverride = c.getInt(k.tierOverride);
        it.soldAt = c.getLong(k.soldAt);
        it.favorite = c.getInt(k.favorite) != 0;
        it.signature = c.getString(k.signature);
        it.location = c.getString(k.location);
        it.storyAudio = c.getString(k.storyAudio);
        it.tradeWith = c.getString(k.tradeWith);
        it.tradeFrom = c.getString(k.tradeFrom);
        it.barcode = c.getString(k.barcode);
        it.tradeable = c.getInt(k.tradeable) != 0;
        it.saved = c.getLong(k.saved);
        it.progressEvery = c.getInt(k.progressEvery);
        it.expiresAt = c.getLong(k.expiresAt);
        it.giftFrom = c.getString(k.giftFrom);
        it.giftNote = c.getString(k.giftNote);
        it.giftThanked = c.getInt(k.giftThanked) != 0;
        it.tags = c.getString(k.tags);
        it.onOrder = c.getInt(k.onOrder) != 0;
        it.deposit = c.getLong(k.deposit);
        it.payDue = c.getLong(k.payDue);
        it.arriveEta = c.getLong(k.arriveEta);
        it.extras = c.getString(k.extras);
        it.waitUntil = c.getLong(k.waitUntil);
        it.heir = c.getString(k.heir);
        it.heirNote = c.getString(k.heirNote);
        it.collectionFrame = c.getString(k.collectionFrame);
        it.collectionName = c.getString(k.collectionName);
        it.collectionColor = id.kurasi.app.util.Neo.soften(c.getInt(k.collectionColor));
        it.loaned = c.getInt(k.loaned) > 0;
        return it;
    }

    /** Simpan item baru atau perbarui. Skor dan kode dihitung otomatis. */
    public long saveItem(Item it) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            // dibaca sebelum baris lama ditimpa
            boolean follows = it.id != 0 && valueFollowsPrice(it.id);
            if (Models.S_WISHLIST.equals(it.status) || follows || it.value <= 0) it.value = it.price;
            it.extras = id.kurasi.app.util.Extras.normalize(it.extras);
            it.score = Rarity.withOverride(Rarity.score(it.value, it.condition, it.acquiredAt,
                    id.kurasi.app.util.Extras.bonus(it.extras)), it.tierOverride);
            // harga jual hanya disimpan untuk item yang berstatus Terjual
            if (!Models.S_SOLD.equals(it.status)) it.soldPrice = 0;
            // catatan tukar juga hanya untuk barang yang sudah dilepas; barang hasil tukar tidak punya harga jual
            if (!Models.S_SOLD.equals(it.status) || it.tradeWith == null) it.tradeWith = "";
            it.tradeWith = it.tradeWith.trim();
            it.tradeFrom = it.tradeWith.isEmpty() || it.tradeFrom == null ? "" : it.tradeFrom.trim();
            if (!it.tradeWith.isEmpty()) it.soldPrice = 0;
            // siap tukar hanya untuk barang di tangan, tabungan hanya untuk barang incaran
            if (!Models.S_OWNED.equals(it.status)) it.tradeable = false;
            if (!Models.S_WISHLIST.equals(it.status)) it.saved = 0;
            it.saved = Math.max(0, it.saved);
            it.barcode = id.kurasi.app.util.Barcodes.normalize(it.barcode);
            it.tags = id.kurasi.app.util.Tags.normalize(it.tags);
            // barang incaran belum ada di tangan, jadi belum punya hadiah atau tanggal kedaluwarsa
            if (Models.S_WISHLIST.equals(it.status)) {
                it.giftFrom = "";
                it.expiresAt = 0;
            }
            it.giftFrom = it.giftFrom == null ? "" : it.giftFrom.trim();
            it.giftNote = it.giftFrom.isEmpty() || it.giftNote == null ? "" : it.giftNote.trim();
            if (it.giftFrom.isEmpty()) it.giftThanked = false;
            it.expiresAt = Math.max(0, it.expiresAt);
            // pesanan hanya untuk barang yang sudah dibeli; masa tunggu hanya untuk barang incaran
            if (!Models.S_OWNED.equals(it.status)) {
                it.onOrder = false;
            }
            if (!it.onOrder) {
                it.deposit = 0;
                it.payDue = 0;
                it.arriveEta = 0;
            }
            it.deposit = id.kurasi.app.util.PreOrder.clampDeposit(it.price, it.deposit);
            it.payDue = Math.max(0, it.payDue);
            it.arriveEta = Math.max(0, it.arriveEta);
            if (!Models.S_WISHLIST.equals(it.status)) it.waitUntil = 0;
            it.waitUntil = Math.max(0, it.waitUntil);
            // barang yang sudah dilepas tidak diwariskan lagi
            if (Models.S_OWNED.equals(it.status)) {
                it.heir = it.heir == null ? "" : it.heir.trim();
            } else {
                it.heir = "";
            }
            it.heirNote = it.heir.isEmpty() || it.heirNote == null ? "" : it.heirNote.trim();
            it.soldAt = SoldDate.resolve(it.status, it.id == 0 ? null : statusOf(d, it.id), it.soldAt,
                    System.currentTimeMillis());

            ContentValues v = new ContentValues();
            v.put("collection_id", it.collectionId);
            v.put("name", it.name);
            v.put("photo", it.photo);
            v.put("price", it.price);
            v.put("value", it.value);
            v.put("condition", it.condition);
            v.put("acquired_at", it.acquiredAt);
            v.put("status", it.status);
            v.put("target_price", it.targetPrice);
            v.put("note", it.note);
            v.put("score", it.score);
            v.put("set_id", it.setId);
            v.put("store", it.store);
            v.put("receipt_photo", it.receiptPhoto);
            v.put("warranty_until", it.warrantyUntil);
            v.put("sold_price", it.soldPrice);
            v.put("tier_override", it.tierOverride);
            v.put("sold_at", it.soldAt);
            v.put("favorite", it.favorite ? 1 : 0);
            v.put("signature", it.signature == null ? "" : it.signature);
            v.put("location", it.location == null ? "" : it.location.trim());
            v.put("story_audio", it.storyAudio == null ? "" : it.storyAudio);
            v.put("trade_with", it.tradeWith);
            v.put("trade_from", it.tradeFrom);
            v.put("barcode", it.barcode);
            v.put("tradeable", it.tradeable ? 1 : 0);
            v.put("saved", it.saved);
            v.put("progress_every", Math.max(0, it.progressEvery));
            v.put("expires_at", it.expiresAt);
            v.put("gift_from", it.giftFrom);
            v.put("gift_note", it.giftNote);
            v.put("gift_thanked", it.giftThanked ? 1 : 0);
            v.put("tags", it.tags);
            v.put("on_order", it.onOrder ? 1 : 0);
            v.put("deposit", it.deposit);
            v.put("pay_due", it.payDue);
            v.put("arrive_eta", it.arriveEta);
            v.put("extras", it.extras);
            v.put("wait_until", it.waitUntil);
            v.put("heir", it.heir);
            v.put("heir_note", it.heirNote);

            if (it.id == 0) {
                it.code = CodeBook.next(d, prefixOfCollection(it.collectionId));
                it.createdAt = System.currentTimeMillis();
                v.put("code", it.code);
                v.put("created_at", it.createdAt);
                it.id = d.insertOrThrow("items", null, v);
                if (!Models.S_WISHLIST.equals(it.status) && it.value > 0) {
                    insertValue(d, it.id, it.value, it.acquiredAt > 0 ? it.acquiredAt : it.createdAt);
                }
            } else {
                d.update("items", v, "_id=?", new String[]{"" + it.id});
                if (follows) syncFirstValue(d, it);
                // item yang baru pindah dari wishlist belum punya catatan nilai pertama
                if (!Models.S_WISHLIST.equals(it.status) && it.value > 0 && countValues(d, it.id) == 0) {
                    insertValue(d, it.id, it.value, it.acquiredAt > 0 ? it.acquiredAt : System.currentTimeMillis());
                }
            }

            if (!Models.S_OWNED.equals(it.status)) closeStrayLoans(d);

            d.delete("item_values", "item_id=?", new String[]{"" + it.id});
            for (Map.Entry<Long, String> e : it.values.entrySet()) {
                if (e.getValue() == null || e.getValue().trim().isEmpty()) continue;
                ContentValues cv = new ContentValues();
                cv.put("item_id", it.id);
                cv.put("field_id", e.getKey());
                cv.put("value", e.getValue().trim());
                d.insert("item_values", null, cv);
            }
            if (it.morePhotos != null) {
                d.delete("item_photos", "item_id=?", new String[]{"" + it.id});
                for (int i = 0; i < it.morePhotos.size(); i++) {
                    ContentValues pv = new ContentValues();
                    pv.put("item_id", it.id);
                    pv.put("path", it.morePhotos.get(i));
                    pv.put("position", i);
                    d.insert("item_photos", null, pv);
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return it.id;
    }

    /** True selama nilai item belum pernah dicatat terpisah dari harga belinya (lihat ValueRule). */
    public boolean valueFollowsPrice(long itemId) {
        try (Cursor c = r().rawQuery("SELECT price, value FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() && ValueRule.followsPrice(c.getLong(0), c.getLong(1), countValues(r(), itemId));
        }
    }

    /** Betulkan catatan nilai pertama supaya sama dengan harga dan tanggal beli yang baru. */
    private void syncFirstValue(SQLiteDatabase d, Item it) {
        String[] who = {"" + it.id};
        if (it.value <= 0) {
            d.delete("value_history", "item_id=?", who);
            return;
        }
        ContentValues v = new ContentValues();
        v.put("value", it.value);
        if (it.acquiredAt > 0) v.put("at", it.acquiredAt);
        d.update("value_history", v, "item_id=?", who);
    }

    private int countValues(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM value_history WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private boolean isOnOrder(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT on_order FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() && c.getInt(0) != 0;
        }
    }

    private String statusOf(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT status FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    // =========================================================== BANYAK ITEM

    /**
     * Pindahkan item ke koleksi lain. Kodenya tetap, supaya label QR yang sudah ditempel tetap berlaku.
     * Detail ikut kalau koleksi tujuan punya detail bernama dan berjenis sama (lihat FieldMap).
     */
    public int moveItems(java.util.Collection<Long> ids, long collectionId) {
        Collection to = collection(collectionId);
        if (to == null) return 0;
        SQLiteDatabase d = w();
        int moved = 0;
        d.beginTransaction();
        try {
            for (long id : ids) {
                Item it = item(id);
                if (it == null || it.collectionId == collectionId) continue;
                Collection from = collection(it.collectionId);
                it.values = FieldMap.move(it.values, from == null ? new ArrayList<>() : from.fields, to.fields);
                it.collectionId = collectionId;
                saveItem(it);
                moved++;
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return moved;
    }

    /** Tandai barang yang dimiliki sebagai terjual pada [soldAt]. Pinjamannya ditutup. */
    public int markSold(java.util.Collection<Long> ids, long soldAt) {
        SQLiteDatabase d = w();
        int sold = 0;
        d.beginTransaction();
        try {
            for (long id : ids) {
                Item it = item(id);
                if (it == null || !Models.S_OWNED.equals(it.status)) continue;
                it.status = Models.S_SOLD;
                it.soldAt = soldAt;
                saveItem(it);
                sold++;
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return sold;
    }

    /** Item lain bernama sama di koleksi ini (huruf besar kecil diabaikan), null kalau tidak ada. */
    public Item sameName(long collectionId, String name) {
        String wanted = name == null ? "" : name.trim();
        // hanya id dan nama yang dibaca, supaya impor CSV ribuan baris tidak memuat seluruh barang tiap kali
        try (Cursor c = r().rawQuery("SELECT _id, name FROM items WHERE collection_id=? ORDER BY _id",
                new String[]{"" + collectionId})) {
            while (c.moveToNext()) {
                if (c.getString(1).trim().equalsIgnoreCase(wanted)) return item(c.getLong(0));
            }
        }
        return null;
    }

    /** Ganti gambar tanda tangan item; kosong berarti dihapus. */
    public void setSignature(long itemId, String path) {
        ContentValues v = new ContentValues();
        v.put("signature", path == null ? "" : path);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    public void setStory(long itemId, String path) {
        ContentValues v = new ContentValues();
        v.put("story_audio", path == null ? "" : path);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    // =========================================================== LOKASI SIMPAN

    /** Lokasi simpan yang pernah dipakai barang yang masih dimiliki: {lokasi, jumlah}, terbanyak dulu. */
    public List<String[]> locations() {
        List<String[]> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT location, COUNT(*) FROM items WHERE status='OWNED' AND location<>'' "
                + "GROUP BY location COLLATE NOCASE ORDER BY COUNT(*) DESC, location COLLATE NOCASE", null)) {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), String.valueOf(c.getInt(1))});
        }
        return out;
    }

    /** Barang dimiliki di lokasi [location] (huruf besar kecil diabaikan), urut nama. */
    public List<Item> itemsAt(String location) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.location=? COLLATE NOCASE"
                + " ORDER BY i.name COLLATE NOCASE", new String[]{location});
    }

    /** Ganti nama lokasi untuk semua barang di sana, misalnya saat rak dipindah. Mengembalikan jumlah barang. */
    public int renameLocation(String from, String to) {
        ContentValues v = new ContentValues();
        v.put("location", to == null ? "" : to.trim());
        return w().update("items", v, "location=? COLLATE NOCASE", new String[]{from});
    }

    // =========================================================== PERAWATAN

    private static final String CARE_SELECT = "SELECT t.*, i.name AS iname, i.code AS icode, i.photo AS iphoto "
            + "FROM care_tasks t JOIN items i ON i._id=t.item_id";

    public List<Models.Care> careOf(long itemId) {
        return readCare(CARE_SELECT + " WHERE t.item_id=? ORDER BY t._id", new String[]{"" + itemId});
    }

    /** Jadwal perawatan semua barang yang masih dimiliki. */
    public List<Models.Care> allCare() {
        return readCare(CARE_SELECT + " WHERE i.status='OWNED' ORDER BY t._id", null);
    }

    private List<Models.Care> readCare(String sql, String[] args) {
        List<Models.Care> out = new ArrayList<>();
        try (Cursor c = r().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                Models.Care t = new Models.Care();
                t.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                t.itemId = c.getLong(c.getColumnIndexOrThrow("item_id"));
                t.name = c.getString(c.getColumnIndexOrThrow("name"));
                t.everyDays = c.getInt(c.getColumnIndexOrThrow("every_days"));
                t.lastDone = c.getLong(c.getColumnIndexOrThrow("last_done"));
                t.timesDone = c.getInt(c.getColumnIndexOrThrow("times_done"));
                t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                t.itemName = c.getString(c.getColumnIndexOrThrow("iname"));
                t.itemCode = c.getString(c.getColumnIndexOrThrow("icode"));
                t.itemPhoto = c.getString(c.getColumnIndexOrThrow("iphoto"));
                out.add(t);
            }
        }
        return out;
    }

    public long addCare(long itemId, String name, int everyDays, long now) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("name", name.trim());
        v.put("every_days", Math.max(1, everyDays));
        v.put("created_at", now);
        return w().insertOrThrow("care_tasks", null, v);
    }

    public void updateCare(long id, String name, int everyDays) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("every_days", Math.max(1, everyDays));
        w().update("care_tasks", v, "_id=?", new String[]{"" + id});
    }

    /** Catat perawatan pada [at] beserta catatannya. Mengembalikan id riwayatnya. */
    public long markCared(long id, long at, String note) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            d.execSQL("UPDATE care_tasks SET last_done=?, times_done=times_done+1 WHERE _id=?",
                    new Object[]{at, id});
            long logId = 0;
            try (Cursor c = d.rawQuery("SELECT item_id FROM care_tasks WHERE _id=?", new String[]{"" + id})) {
                if (c.moveToFirst()) {
                    ContentValues v = new ContentValues();
                    v.put("care_id", id);
                    v.put("item_id", c.getLong(0));
                    v.put("done_at", at);
                    v.put("note", note == null ? "" : note.trim());
                    logId = d.insertOrThrow("care_log", null, v);
                }
            }
            d.setTransactionSuccessful();
            return logId;
        } finally {
            d.endTransaction();
        }
    }

    /** Batalkan satu catatan perawatan: kembalikan tanggal terakhirnya ke [previous] dan buang riwayatnya. */
    public void unmarkCared(long id, long previous, long logId) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            d.execSQL("UPDATE care_tasks SET last_done=?, times_done=MAX(0, times_done-1) WHERE _id=?",
                    new Object[]{previous, id});
            d.delete("care_log", "_id=?", new String[]{"" + logId});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Riwayat satu jadwal perawatan, terbaru dulu. */
    public List<Models.CareLog> careLog(long careId) {
        List<Models.CareLog> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, care_id, item_id, done_at, note FROM care_log WHERE care_id=? "
                + "ORDER BY done_at DESC, _id DESC", new String[]{"" + careId})) {
            while (c.moveToNext()) {
                Models.CareLog l = new Models.CareLog();
                l.id = c.getLong(0);
                l.careId = c.getLong(1);
                l.itemId = c.getLong(2);
                l.doneAt = c.getLong(3);
                l.note = c.getString(4);
                out.add(l);
            }
        }
        return out;
    }

    /** Hapus satu riwayat perawatan; tanggal terakhir jadwalnya ikut menyesuaikan riwayat yang tersisa. */
    public void deleteCareLog(long logId) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            long careId = 0;
            try (Cursor c = d.rawQuery("SELECT care_id FROM care_log WHERE _id=?", new String[]{"" + logId})) {
                if (c.moveToFirst()) careId = c.getLong(0);
            }
            d.delete("care_log", "_id=?", new String[]{"" + logId});
            if (careId > 0) {
                d.execSQL("UPDATE care_tasks SET times_done=MAX(0, times_done-1), "
                        + "last_done=COALESCE((SELECT MAX(done_at) FROM care_log WHERE care_id=?), 0) WHERE _id=?",
                        new Object[]{careId, careId});
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Ganti tanggal perawatan terakhir, misalnya karena lupa mencatatnya. Jumlah perawatan tidak berubah. */
    public void setCareLast(long id, long at) {
        ContentValues v = new ContentValues();
        v.put("last_done", at);
        w().update("care_tasks", v, "_id=?", new String[]{"" + id});
    }

    public void deleteCare(long id) {
        w().delete("care_tasks", "_id=?", new String[]{"" + id});
    }

    // =========================================================== FOTO PERKEMBANGAN

    /** Urut dari yang terlama. */
    public List<Models.Progress> progressOf(long itemId) {
        List<Models.Progress> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM progress_photos WHERE item_id=? ORDER BY taken_at, _id",
                new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Progress p = new Models.Progress();
                p.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                p.itemId = itemId;
                p.path = c.getString(c.getColumnIndexOrThrow("path"));
                p.takenAt = c.getLong(c.getColumnIndexOrThrow("taken_at"));
                p.note = c.getString(c.getColumnIndexOrThrow("note"));
                out.add(p);
            }
        }
        return out;
    }

    public long addProgress(long itemId, String path, long takenAt, String note) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("path", path);
        v.put("taken_at", takenAt);
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("progress_photos", null, v);
    }

    public void updateProgress(long id, long takenAt, String note) {
        ContentValues v = new ContentValues();
        v.put("taken_at", takenAt);
        v.put("note", note == null ? "" : note.trim());
        w().update("progress_photos", v, "_id=?", new String[]{"" + id});
    }

    public void deleteProgress(long id) {
        w().delete("progress_photos", "_id=?", new String[]{"" + id});
    }

    public int progressCount(long itemId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM progress_photos WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /** Foto perkembangan terakhir tiap barang dimiliki yang pengingat fotonya aktif: {id barang, waktu foto}. */
    public List<long[]> progressReminders() {
        List<long[]> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT i._id, MAX(p.taken_at) FROM items i JOIN progress_photos p "
                + "ON p.item_id=i._id WHERE i.status='OWNED' AND i.progress_every>0 GROUP BY i._id", null)) {
            while (c.moveToNext()) out.add(new long[]{c.getLong(0), c.getLong(1)});
        }
        return out;
    }

    public void setProgressEvery(long itemId, int days) {
        ContentValues v = new ContentValues();
        v.put("progress_every", Math.max(0, days));
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    // =========================================================== PEMAKAIAN

    /** Catat barang dipakai pada [at]. Mengembalikan id catatannya. */
    public long markUsed(long itemId, long at) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("used_at", at);
        return w().insertOrThrow("usage_log", null, v);
    }

    public void deleteUsage(long usageId) {
        w().delete("usage_log", "_id=?", new String[]{"" + usageId});
    }

    /** Waktu pemakaian satu barang, terbaru dulu. */
    public List<long[]> usageOf(long itemId) {
        List<long[]> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, used_at FROM usage_log WHERE item_id=? ORDER BY used_at DESC, _id DESC",
                new String[]{"" + itemId})) {
            while (c.moveToNext()) out.add(new long[]{c.getLong(0), c.getLong(1)});
        }
        return out;
    }

    /** Ringkasan pemakaian barang yang masih dimiliki: id barang -> {jumlah, terakhir dipakai}. */
    public Map<Long, long[]> usageSummary() {
        Map<Long, long[]> out = new java.util.HashMap<>();
        try (Cursor c = r().rawQuery("SELECT u.item_id, COUNT(*), MAX(u.used_at) FROM usage_log u "
                + "JOIN items i ON i._id=u.item_id WHERE i.status='OWNED' GROUP BY u.item_id", null)) {
            while (c.moveToNext()) out.put(c.getLong(0), new long[]{c.getLong(1), c.getLong(2)});
        }
        return out;
    }

    // =========================================================== DOKUMEN

    public List<Models.Doc> docsOf(long itemId) {
        List<Models.Doc> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, name, path, kind, added_at FROM item_docs WHERE item_id=? "
                + "ORDER BY added_at DESC, _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Doc m = new Models.Doc();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.name = c.getString(1);
                m.path = c.getString(2);
                m.kind = c.getString(3);
                m.addedAt = c.getLong(4);
                out.add(m);
            }
        }
        return out;
    }

    public long addDoc(long itemId, String name, String path, String kind, long at) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("name", name == null || name.trim().isEmpty() ? "Dokumen" : name.trim());
        v.put("path", path);
        v.put("kind", id.kurasi.app.util.Docs.KIND_IMAGE.equals(kind) ? id.kurasi.app.util.Docs.KIND_IMAGE
                : id.kurasi.app.util.Docs.KIND_PDF);
        v.put("added_at", at);
        return w().insertOrThrow("item_docs", null, v);
    }

    /** Hapus catatan dokumen. Berkasnya dibersihkan bersama foto yatim lainnya. */
    public void deleteDoc(long id) {
        w().delete("item_docs", "_id=?", new String[]{"" + id});
    }

    public int docCount(long itemId) {
        return (int) sum("SELECT COUNT(*) FROM item_docs WHERE item_id=" + itemId);
    }

    // =========================================================== TAWARAN PEMBELI

    /** Tawaran satu barang, yang tertinggi dulu. */
    public List<Models.Offer> offersOf(long itemId) {
        List<Models.Offer> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, buyer, amount, at, note FROM item_offers WHERE item_id=? "
                + "ORDER BY amount DESC, at DESC, _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Offer m = new Models.Offer();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.buyer = c.getString(1);
                m.amount = c.getLong(2);
                m.at = c.getLong(3);
                m.note = c.getString(4);
                out.add(m);
            }
        }
        return out;
    }

    public long addOffer(long itemId, String buyer, long amount, long at, String note) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("buyer", buyer == null ? "" : buyer.trim());
        v.put("amount", Math.max(0, amount));
        v.put("at", at);
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("item_offers", null, v);
    }

    public void deleteOffer(long id) {
        w().delete("item_offers", "_id=?", new String[]{"" + id});
    }

    /**
     * Jual barang yang dimiliki kepada penawar: status jadi terjual dengan harga sebesar tawarannya. Mengembalikan
     * false kalau barang atau tawarannya sudah tidak ada, atau barangnya bukan lagi milik. Pinjamannya ditutup.
     */
    public boolean sellToOffer(long itemId, long offerId, long now) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            Item it = item(itemId);
            if (it == null || !Models.S_OWNED.equals(it.status)) return false;
            long amount = -1;
            try (Cursor c = d.rawQuery("SELECT amount FROM item_offers WHERE _id=? AND item_id=?",
                    new String[]{"" + offerId, "" + itemId})) {
                if (c.moveToFirst()) amount = c.getLong(0);
            }
            if (amount < 0) return false;
            it.status = Models.S_SOLD;
            it.soldPrice = amount;
            it.soldAt = now;
            saveItem(it);
            d.setTransactionSuccessful();
            return true;
        } finally {
            d.endTransaction();
        }
    }

    // =========================================================== RIWAYAT HARGA INCARAN

    /** Harga yang pernah dicatat, dari yang paling lama. */
    public List<Models.PricePoint> pricesOf(long itemId) {
        List<Models.PricePoint> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, at, price, store FROM price_log WHERE item_id=? "
                + "ORDER BY at, _id", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.PricePoint m = new Models.PricePoint();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.at = c.getLong(1);
                m.price = c.getLong(2);
                m.store = c.getString(3);
                out.add(m);
            }
        }
        return out;
    }

    /**
     * Catat harga terbaru barang incaran dan jadikan harga barangnya, supaya pengingat target harga ikut berlaku.
     * Pada pencatatan pertama, harga lama barang dicatat dulu sebagai titik awal. Mengembalikan false kalau
     * barangnya bukan barang incaran atau harganya tidak valid.
     */
    public boolean recordPrice(long itemId, long price, String store, long at) {
        if (price <= 0) return false;
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            Item it = item(itemId);
            if (it == null || !Models.S_WISHLIST.equals(it.status)) return false;
            String shop = store == null ? "" : store.trim();
            if (it.price > 0 && countRows(d, "price_log", itemId) == 0) {
                long seedAt = it.acquiredAt > 0 && it.acquiredAt < at ? it.acquiredAt : at - 1;
                insertPrice(d, itemId, seedAt, it.price, it.store == null ? "" : it.store);
            }
            insertPrice(d, itemId, at, price, shop);
            it.price = price;
            if (!shop.isEmpty()) it.store = shop;
            saveItem(it);
            d.setTransactionSuccessful();
            return true;
        } finally {
            d.endTransaction();
        }
    }

    private static int countRows(SQLiteDatabase d, String table, long itemId) {
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM " + table + " WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private static void insertPrice(SQLiteDatabase d, long itemId, long at, long price, String store) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("at", at);
        v.put("price", price);
        v.put("store", store);
        d.insertOrThrow("price_log", null, v);
    }

    /** Hapus satu catatan harga. Harga barangnya sendiri tidak diubah. */
    public void deletePrice(long id) {
        w().delete("price_log", "_id=?", new String[]{"" + id});
    }

    // =========================================================== KARTU BAYANGAN SERI

    /** Nama barang yang dimiliki di satu seri (yang dihitung di progresnya). */
    public List<String> setOwnedNames(long setId) {
        List<String> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT name FROM items WHERE set_id=? AND status='OWNED'",
                new String[]{"" + setId})) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Barang incaran menurut kunci namanya (util.SetMembers.key), untuk menandai kartu bayangan. */
    public java.util.Map<String, Long> wishlistByName() {
        java.util.Map<String, Long> out = new java.util.HashMap<>();
        try (Cursor c = r().rawQuery("SELECT _id, name FROM items WHERE status='WISHLIST' ORDER BY _id DESC", null)) {
            while (c.moveToNext()) out.put(id.kurasi.app.util.SetMembers.key(c.getString(1)), c.getLong(0));
        }
        return out;
    }

    /** Koleksi yang paling banyak dipakai barang di satu seri; 0 kalau serinya masih kosong. */
    public long setCollection(long setId) {
        return sum("SELECT COALESCE((SELECT collection_id FROM items WHERE set_id=" + setId
                + " GROUP BY collection_id ORDER BY COUNT(*) DESC, collection_id LIMIT 1),0)");
    }

    /** Batalkan barang incaran yang baru saja dibuat. Barang selain incaran tidak disentuh. */
    public void discardWishlist(long id) {
        w().delete("items", "_id=? AND status='WISHLIST'", new String[]{"" + id});
    }

    // =========================================================== BIAYA PERAWATAN

    public List<Models.Cost> costsOf(long itemId) {
        List<Models.Cost> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, at, amount, note FROM item_costs WHERE item_id=? "
                + "ORDER BY at DESC, _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Cost m = new Models.Cost();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.at = c.getLong(1);
                m.amount = c.getLong(2);
                m.note = c.getString(3);
                out.add(m);
            }
        }
        return out;
    }

    public long addCost(long itemId, long at, long amount, String note) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("at", at);
        v.put("amount", Math.max(0, amount));
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("item_costs", null, v);
    }

    public void deleteCost(long id) {
        w().delete("item_costs", "_id=?", new String[]{"" + id});
    }

    /** Jumlah biaya tiap barang yang punya biaya: id barang ke total rupiah. */
    public java.util.Map<Long, Long> costTotals() {
        java.util.Map<Long, Long> out = new java.util.HashMap<>();
        try (Cursor c = r().rawQuery("SELECT item_id, SUM(amount) FROM item_costs GROUP BY item_id", null)) {
            while (c.moveToNext()) out.put(c.getLong(0), c.getLong(1));
        }
        return out;
    }

    /** Biaya barang yang masih dimiliki (bukan incaran, bukan yang sudah dilepas). */
    public long ownedCosts() {
        return sum("SELECT COALESCE(SUM(k.amount),0) FROM item_costs k JOIN items i ON i._id=k.item_id "
                + "WHERE i.status='OWNED'");
    }

    /** Semua biaya yang pernah dikeluarkan, termasuk untuk barang yang sudah dijual. */
    public long allCosts() {
        return sum("SELECT COALESCE(SUM(amount),0) FROM item_costs");
    }

    // =========================================================== KERUSAKAN

    public List<Models.Damage> damageOf(long itemId) {
        List<Models.Damage> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, at, note, photo, condition FROM damage_notes WHERE item_id=? "
                + "ORDER BY at DESC, _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Damage m = new Models.Damage();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.at = c.getLong(1);
                m.note = c.getString(2);
                m.photo = c.getString(3);
                m.condition = c.getString(4);
                out.add(m);
            }
        }
        return out;
    }

    /**
     * Simpan catatan kerusakan. Kalau [condition] diisi, kondisi barang ikut diturunkan (tidak pernah dinaikkan)
     * dan skornya dihitung ulang.
     */
    public long addDamage(long itemId, long at, String note, String photo, String condition) {
        Item it = item(itemId);
        if (it == null) return 0;
        String applied = "";
        if (condition != null && id.kurasi.app.util.Damages.worse(condition, it.condition)) {
            it.condition = condition;
            applied = condition;
            saveItem(it);
        }
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("at", at);
        v.put("note", note == null ? "" : note.trim());
        v.put("photo", photo == null ? "" : photo);
        v.put("condition", applied);
        return w().insertOrThrow("damage_notes", null, v);
    }

    /** Hapus catatan kerusakan. Kondisi barang tidak dikembalikan, karena bisa saja sudah diubah lagi. */
    public void deleteDamage(long id) {
        w().delete("damage_notes", "_id=?", new String[]{"" + id});
    }

    public int damageCount(long itemId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM damage_notes WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    // =========================================================== BARCODE, TUKAR, TABUNGAN

    /** Barang dengan barcode yang sama (sudah dinormalkan), dimiliki dulu, lalu wishlist, lalu terjual. */
    public List<Item> itemsByBarcode(String barcode) {
        List<Item> out = new ArrayList<>();
        String key = id.kurasi.app.util.Barcodes.normalize(barcode);
        if (key.isEmpty()) return out;
        try (Cursor c = r().rawQuery("SELECT _id FROM items WHERE barcode=? ORDER BY CASE status "
                + "WHEN 'OWNED' THEN 0 WHEN 'WISHLIST' THEN 1 ELSE 2 END, _id", new String[]{key})) {
            while (c.moveToNext()) {
                Item it = item(c.getLong(0));
                if (it != null) out.add(it);
            }
        }
        return out;
    }

    public void setTradeable(long itemId, boolean tradeable) {
        ContentValues v = new ContentValues();
        v.put("tradeable", tradeable ? 1 : 0);
        w().update("items", v, "_id=? AND status='OWNED'", new String[]{"" + itemId});
    }

    /** Ubah tabungan barang wishlist sebesar [delta]; tidak pernah di bawah nol. Mengembalikan tabungan baru. */
    public long addSaving(long itemId, long delta) {
        w().execSQL("UPDATE items SET saved=MAX(0, saved+?) WHERE _id=? AND status='WISHLIST'",
                new Object[]{delta, itemId});
        try (Cursor c = r().rawQuery("SELECT saved FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    // =========================================================== KEDALUWARSA, HADIAH, TAG

    /** Barang dimiliki yang tanggal kedaluwarsanya paling lambat [to], yang paling dekat dulu. */
    public List<Item> expiringBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.expires_at>0 AND i.expires_at<=?"
                + " ORDER BY i.expires_at ASC, i._id ASC", new String[]{"" + to});
    }

    /** Hadiah yang belum dibalas ucapan terima kasih, dicatat sejak [since]. */
    public List<Item> giftsToThank(long since) {
        return readItems(ITEM_SELECT + " WHERE i.status<>'WISHLIST' AND i.gift_from<>'' AND i.gift_thanked=0"
                + " AND i.created_at>=? ORDER BY i.created_at DESC", new String[]{"" + since});
    }

    public void setGiftThanked(long itemId, boolean thanked) {
        ContentValues v = new ContentValues();
        v.put("gift_thanked", thanked ? 1 : 0);
        w().update("items", v, "_id=? AND gift_from<>''", new String[]{"" + itemId});
    }

    /** Barang dimiliki yang nilainya sudah naik setidaknya [thresholdPct] persen dari harga beli. */
    public List<Item> sellSignals(int thresholdPct) {
        if (thresholdPct <= 0) return new ArrayList<>();
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.price>0 AND (i.value-i.price)*100>=?*i.price"
                + " ORDER BY (i.value*1.0/i.price) DESC, i._id ASC", new String[]{"" + thresholdPct});
    }

    /** Semua tag yang pernah dipakai, yang paling sering dulu. */
    public List<String> allTags() {
        Map<String, Integer> count = new HashMap<>();
        try (Cursor c = r().rawQuery("SELECT tags FROM items WHERE tags<>''", null)) {
            while (c.moveToNext()) {
                for (String t : id.kurasi.app.util.Tags.list(c.getString(0))) {
                    Integer n = count.get(t);
                    count.put(t, n == null ? 1 : n + 1);
                }
            }
        }
        List<String> out = new ArrayList<>(count.keySet());
        java.util.Collections.sort(out, (a, b) -> {
            int byCount = Integer.compare(count.get(b), count.get(a));
            return byCount != 0 ? byCount : a.compareTo(b);
        });
        return out;
    }

    // =========================================================== BARANG TERKAIT

    /** Barang yang dihubungkan dengan [itemId], urut nama. */
    public List<Item> linked(long itemId) {
        return readItems(ITEM_SELECT + " WHERE i._id IN (SELECT other_id FROM item_links WHERE item_id=?)"
                + " ORDER BY " + orderBy(SORT_NAME), new String[]{"" + itemId});
    }

    /** Hubungkan dua barang, dua arah. Barang tidak bisa dihubungkan dengan dirinya sendiri. */
    public void link(long a, long b) {
        if (a == b || a <= 0 || b <= 0) return;
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            insertLink(d, a, b);
            insertLink(d, b, a);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    static void insertLink(SQLiteDatabase d, long a, long b) {
        ContentValues v = new ContentValues();
        v.put("item_id", a);
        v.put("other_id", b);
        d.insertWithOnConflict("item_links", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void unlink(long a, long b) {
        w().delete("item_links", "(item_id=? AND other_id=?) OR (item_id=? AND other_id=?)",
                new String[]{"" + a, "" + b, "" + b, "" + a});
    }

    public int linkCount(long itemId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM item_links WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    // =========================================================== DIPINJAM DARI TEMAN

    /** Barang teman yang masih di tangan kita (tenggat terdekat dulu), atau yang sudah dikembalikan (terbaru dulu). */
    public List<Models.Borrowed> borrowed(boolean active) {
        String sql = active
                ? "SELECT * FROM borrowed_items WHERE returned_at=0 ORDER BY due_at=0, due_at ASC, borrowed_at DESC"
                : "SELECT * FROM borrowed_items WHERE returned_at>0 ORDER BY returned_at DESC LIMIT 30";
        return readBorrowed(sql, null);
    }

    /** Barang teman yang tenggatnya paling lambat [to] dan belum dikembalikan. */
    public List<Models.Borrowed> borrowedDueBefore(long to) {
        return readBorrowed("SELECT * FROM borrowed_items WHERE returned_at=0 AND due_at>0 AND due_at<=?"
                + " ORDER BY due_at ASC", new String[]{"" + to});
    }

    private List<Models.Borrowed> readBorrowed(String sql, String[] args) {
        List<Models.Borrowed> out = new ArrayList<>();
        try (Cursor c = r().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                Models.Borrowed b = new Models.Borrowed();
                b.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                b.name = c.getString(c.getColumnIndexOrThrow("name"));
                b.owner = c.getString(c.getColumnIndexOrThrow("owner"));
                b.borrowedAt = c.getLong(c.getColumnIndexOrThrow("borrowed_at"));
                b.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
                b.returnedAt = c.getLong(c.getColumnIndexOrThrow("returned_at"));
                b.note = c.getString(c.getColumnIndexOrThrow("note"));
                out.add(b);
            }
        }
        return out;
    }

    public long addBorrowed(String name, String owner, long borrowedAt, long dueAt, String note) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("owner", owner == null ? "" : owner.trim());
        v.put("borrowed_at", borrowedAt);
        v.put("due_at", Math.max(0, dueAt));
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("borrowed_items", null, v);
    }

    public void updateBorrowed(long id, String name, String owner, long dueAt, String note) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("owner", owner == null ? "" : owner.trim());
        v.put("due_at", Math.max(0, dueAt));
        v.put("note", note == null ? "" : note.trim());
        w().update("borrowed_items", v, "_id=?", new String[]{"" + id});
    }

    /** Tandai sudah dikembalikan ke pemiliknya; 0 berarti batal dikembalikan. */
    public void setBorrowedReturned(long id, long at) {
        ContentValues v = new ContentValues();
        v.put("returned_at", Math.max(0, at));
        w().update("borrowed_items", v, "_id=?", new String[]{"" + id});
    }

    public void deleteBorrowed(long id) {
        w().delete("borrowed_items", "_id=?", new String[]{"" + id});
    }

    /** Dipanggil saat semua data dihapus: barang teman tidak terhubung ke koleksi, jadi tidak ikut terhapus sendiri. */
    public void clearBorrowed() {
        w().delete("borrowed_items", null, null);
    }

    // =========================================================== PESANAN (PRE-ORDER)

    /** Barang yang masih dipesan: pelunasan terdekat dulu, lalu perkiraan tiba terdekat. */
    public List<Item> onOrder() {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1"
                + " ORDER BY i.pay_due=0, i.pay_due ASC, i.arrive_eta=0, i.arrive_eta ASC, i.name COLLATE NOCASE",
                null);
    }

    /** Pesanan yang belum lunas dan tenggat pelunasannya paling lambat [to]. */
    public List<Item> payDueBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1 AND i.pay_due>0 AND i.pay_due<=?"
                + " AND (i.price=0 OR i.deposit<i.price) ORDER BY i.pay_due ASC", new String[]{"" + to});
    }

    /** Pesanan yang perkiraan tibanya paling lambat [to] tetapi belum ditandai datang. */
    public List<Item> arrivalsBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1 AND i.arrive_eta>0"
                + " AND i.arrive_eta<=? ORDER BY i.arrive_eta ASC", new String[]{"" + to});
    }

    /** Pesanan sudah datang: catatan pesanannya dibersihkan, tanggal belinya tetap tanggal pesan. */
    public void markArrived(long itemId) {
        ContentValues v = new ContentValues();
        v.put("on_order", 0);
        v.put("deposit", 0);
        v.put("pay_due", 0);
        v.put("arrive_eta", 0);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    /** Batalkan markArrived, untuk tombol urungkan. */
    public void restoreOrder(long itemId, long deposit, long payDue, long arriveEta) {
        ContentValues v = new ContentValues();
        v.put("on_order", 1);
        v.put("deposit", Math.max(0, deposit));
        v.put("pay_due", Math.max(0, payDue));
        v.put("arrive_eta", Math.max(0, arriveEta));
        w().update("items", v, "_id=? AND status='OWNED'", new String[]{"" + itemId});
    }

    /** Catat pembayaran pesanan sebesar [amount]. Mengembalikan jumlah yang sudah dibayar sekarang. */
    public long addPayment(long itemId, long amount) {
        Item it = item(itemId);
        if (it == null || !it.onOrder) return 0;
        long paid = id.kurasi.app.util.PreOrder.clampDeposit(it.price, it.deposit + amount);
        ContentValues v = new ContentValues();
        v.put("deposit", paid);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
        return paid;
    }

    /** Pasang jumlah yang sudah dibayar, untuk tombol urungkan. */
    public void setDeposit(long itemId, long deposit) {
        ContentValues v = new ContentValues();
        v.put("deposit", Math.max(0, deposit));
        w().update("items", v, "_id=? AND on_order=1", new String[]{"" + itemId});
    }

    // =========================================================== KELENGKAPAN, MASA TUNGGU, PEWARISAN

    /** Ganti kelengkapan barang; skornya ikut dihitung ulang. */
    public void setExtras(long itemId, String extras) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("extras", id.kurasi.app.util.Extras.normalize(extras));
            d.update("items", v, "_id=?", new String[]{"" + itemId});
            Item it = item(itemId);
            if (it != null) applyValue(d, itemId, it.value);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Barang wishlist yang masa tunggunya sudah selesai paling lambat [to] dan belum diputuskan. */
    public List<Item> waitOverBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='WISHLIST' AND i.wait_until>0 AND i.wait_until<=?"
                + " ORDER BY i.wait_until ASC", new String[]{"" + to});
    }

    /** Ganti masa tunggu barang wishlist; 0 berarti tanpa masa tunggu (sudah diputuskan). */
    public void setWaitUntil(long itemId, long until) {
        ContentValues v = new ContentValues();
        v.put("wait_until", Math.max(0, until));
        w().update("items", v, "_id=? AND status='WISHLIST'", new String[]{"" + itemId});
    }

    /** Nama penerima yang pernah dicatat, beserta jumlah barangnya: {nama, jumlah}, terbanyak dulu. */
    public List<String[]> heirs() {
        List<String[]> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT heir, COUNT(*) AS n FROM items WHERE status='OWNED' AND heir<>'' "
                + "GROUP BY heir COLLATE NOCASE ORDER BY n DESC, heir COLLATE NOCASE", null)) {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), "" + c.getInt(1)});
        }
        return out;
    }

    /** Tentukan penerima beberapa barang sekaligus; nama kosong berarti belum ditentukan. */
    public int setHeir(java.util.Collection<Long> ids, String heir) {
        String name = heir == null ? "" : heir.trim();
        SQLiteDatabase d = w();
        int n = 0;
        d.beginTransaction();
        try {
            for (long id : ids) {
                ContentValues v = new ContentValues();
                v.put("heir", name);
                if (name.isEmpty()) v.put("heir_note", "");
                n += d.update("items", v, "_id=? AND status='OWNED'", new String[]{"" + id});
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return n;
    }

    // =========================================================== TANTANGAN, BATAS ISI, PENYUSUTAN

    /** Tanggal beli barang yang dibeli sendiri (bukan hadiah) dengan harga tercatat. */
    public List<Long> purchaseDates() {
        List<Long> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT acquired_at FROM items WHERE status<>'WISHLIST' AND price>0 "
                + "AND gift_from='' AND acquired_at>0", null)) {
            while (c.moveToNext()) out.add(c.getLong(0));
        }
        return out;
    }

    /** Jumlah barang dimiliki (termasuk yang masih dipesan) di satu koleksi, tanpa [exceptId]. */
    public int ownedIn(long collectionId, long exceptId) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM items WHERE collection_id=? AND status='OWNED' AND _id<>?",
                new String[]{"" + collectionId, "" + exceptId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /**
     * Turunkan nilai barang dimiliki di koleksi yang penyusutannya aktif, dihitung dari catatan nilai terakhir
     * (lihat util.Depreciation). Barang yang masih dipesan dilewati. Mengembalikan jumlah barang yang berubah.
     */
    public int applyDepreciation(long now) {
        List<long[]> changes = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT i._id, i.value, c.depreciation, "
                + "(SELECT MAX(h.at) FROM value_history h WHERE h.item_id=i._id), i.acquired_at, i.created_at "
                + "FROM items i JOIN collections c ON c._id=i.collection_id "
                + "WHERE i.status='OWNED' AND i.on_order=0 AND c.depreciation>0 AND i.value>0", null)) {
            while (c.moveToNext()) {
                long last = c.isNull(3) ? 0 : c.getLong(3);
                long from = last > 0 ? last : c.getLong(4) > 0 ? c.getLong(4) : c.getLong(5);
                long next = id.kurasi.app.util.Depreciation.next(c.getLong(1), c.getInt(2), from, now);
                if (next >= 0) changes.add(new long[]{c.getLong(0), next});
            }
        }
        if (changes.isEmpty()) return 0;
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            for (long[] ch : changes) {
                insertValue(d, ch[0], ch[1], now);
                applyValue(d, ch[0], ch[1]);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return changes.size();
    }

    // =========================================================== SIDIK FOTO

    /** Sidik foto yang sudah dihitung, null kalau belum. */
    public Long photoHash(String path) {
        try (Cursor c = r().rawQuery("SELECT hash FROM photo_hashes WHERE path=?", new String[]{path})) {
            return c.moveToFirst() ? c.getLong(0) : null;
        }
    }

    public void putPhotoHash(String path, long hash) {
        ContentValues v = new ContentValues();
        v.put("path", path);
        v.put("hash", hash);
        w().insertWithOnConflict("photo_hashes", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Foto sampul semua barang: {id barang, path}. Sidik foto yang sudah tidak dipakai sampul mana pun dibuang. */
    public List<Object[]> covers() {
        List<Object[]> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, photo FROM items WHERE photo<>''", null)) {
            while (c.moveToNext()) out.add(new Object[]{c.getLong(0), c.getString(1)});
        }
        w().delete("photo_hashes", "path NOT IN (SELECT photo FROM items WHERE photo<>'')", null);
        return out;
    }

    // =========================================================== BELANJA PER TAHUN

    /**
     * Belanja (harga beli menurut tanggal beli) dan hasil jual (harga jual menurut tanggal jual, tanpa barang
     * yang ditukar) tiap bulan di tahun [year]. Indeks 0 = Januari.
     */
    public long[][] yearMoney(int year) {
        long[][] out = new long[2][12];
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long from = id.kurasi.app.util.CalendarEvents.monthStart(year, 0, tz);
        long to = id.kurasi.app.util.CalendarEvents.monthStart(year + 1, 0, tz);
        Calendar cal = Calendar.getInstance(tz);
        try (Cursor c = r().rawQuery("SELECT acquired_at, price FROM items WHERE status<>'WISHLIST' "
                + "AND acquired_at>=? AND acquired_at<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                out[0][cal.get(Calendar.MONTH)] += c.getLong(1);
            }
        }
        try (Cursor c = r().rawQuery("SELECT sold_at, sold_price FROM items WHERE status='SOLD' AND trade_with='' "
                + "AND sold_at>=? AND sold_at<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                out[1][cal.get(Calendar.MONTH)] += c.getLong(1);
            }
        }
        return out;
    }

    /** Belanja per koleksi di tahun [year]; koleksi tanpa belanja tidak ikut. */
    public List<Stat> yearSpendByCollection(int year) {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long from = id.kurasi.app.util.CalendarEvents.monthStart(year, 0, tz);
        long to = id.kurasi.app.util.CalendarEvents.monthStart(year + 1, 0, tz);
        List<Stat> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT c.name, c.color, SUM(i.price) AS total, COUNT(i._id) FROM items i "
                + "JOIN collections c ON c._id=i.collection_id WHERE i.status<>'WISHLIST' AND i.acquired_at>=? "
                + "AND i.acquired_at<? GROUP BY c._id HAVING COUNT(i._id)>0 ORDER BY total DESC",
                new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                Stat s = new Stat();
                s.label = c.getString(0);
                s.color = id.kurasi.app.util.Neo.soften(c.getInt(1));
                s.amount = c.getLong(2);
                s.count = c.getInt(3);
                out.add(s);
            }
        }
        return out;
    }

    /** Tahun pertama ada catatan beli atau jual; tahun ini kalau belum ada. */
    public int firstMoneyYear() {
        long first = sum("SELECT COALESCE(MIN(at),0) FROM (SELECT acquired_at AS at FROM items WHERE "
                + "status<>'WISHLIST' AND acquired_at>0 UNION ALL SELECT sold_at FROM items WHERE sold_at>0)");
        Calendar c = Calendar.getInstance();
        if (first > 0) c.setTimeInMillis(first);
        return c.get(Calendar.YEAR);
    }

    // =========================================================== IMPOR

    /** Simpan banyak barang sekaligus dalam satu transaksi. Mengembalikan jumlah yang tersimpan. */
    public int saveAll(List<Item> items) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            for (Item it : items) saveItem(it);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return items.size();
    }

    public void setFavorite(long itemId, boolean favorite) {
        ContentValues v = new ContentValues();
        v.put("favorite", favorite ? 1 : 0);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    /** Batalkan markSold: barangnya dimiliki lagi dan pinjaman yang ditutup sejak [since] dibuka kembali. */
    public void undoSold(java.util.Collection<Long> ids, long since) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            for (long id : ids) {
                Item it = item(id);
                if (it == null || !Models.S_SOLD.equals(it.status)) continue;
                it.status = Models.S_OWNED;
                saveItem(it);
                ContentValues v = new ContentValues();
                v.put("returned_at", 0);
                d.update("loans", v, "item_id=? AND returned_at>=?", new String[]{"" + id, "" + since});
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    // =========================================================== TEMPAT SAMPAH

    /**
     * Pindahkan item beserta detail, riwayat nilai, pinjaman, dan fotonya ke tempat sampah. Mengembalikan id isi
     * sampahnya, dipakai untuk mengurungkan.
     */
    public List<Long> trashItems(java.util.Collection<Long> ids) {
        SQLiteDatabase d = w();
        List<Long> out = new ArrayList<>();
        d.beginTransaction();
        try {
            for (long id : ids) {
                long trashId = TrashBin.put(d, id, System.currentTimeMillis());
                if (trashId > 0) out.add(trashId);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return out;
    }

    public List<Long> trashItem(long id) {
        return trashItems(java.util.Collections.singletonList(id));
    }

    public List<Models.Trash> trash() {
        return TrashBin.list(r());
    }

    public int trashCount() {
        return countRows("trash");
    }

    /** Pulihkan dari tempat sampah. Mengembalikan id item, atau 0 kalau isinya tidak ada atau rusak. */
    public long restoreTrash(long trashId) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            long itemId = TrashBin.take(d, trashId);
            if (itemId > 0) {
                closeStrayLoans(d);
                d.setTransactionSuccessful();
            }
            return itemId;
        } catch (org.json.JSONException e) {
            return 0;
        } finally {
            d.endTransaction();
        }
    }

    public void deleteTrash(long trashId) {
        w().delete("trash", "_id=?", new String[]{"" + trashId});
    }

    public void emptyTrash() {
        w().delete("trash", null, null);
    }

    /** Buang isi tempat sampah yang sudah lewat masa simpannya. */
    public void purgeTrash(long now) {
        w().delete("trash", "deleted_at<=?", new String[]{"" + (now - TrashRule.KEEP)});
    }

    private String prefixOfCollection(long collectionId) {
        Collection col = collection(collectionId);
        return col == null ? "ITM" : col.prefix;
    }

    // =========================================================== PEMINJAMAN

    public Loan activeLoan(long itemId) {
        try (Cursor c = r().rawQuery("SELECT * FROM loans WHERE item_id=? AND returned_at=0 ORDER BY _id DESC LIMIT 1",
                new String[]{"" + itemId})) {
            return c.moveToFirst() ? readLoan(c) : null;
        }
    }

    public long startLoan(long itemId, String borrower, long dueAt) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("borrower", borrower);
        v.put("loaned_at", System.currentTimeMillis());
        v.put("due_at", dueAt);
        v.put("returned_at", 0);
        return w().insertOrThrow("loans", null, v);
    }

    public void returnLoan(long loanId) {
        ContentValues v = new ContentValues();
        v.put("returned_at", System.currentTimeMillis());
        w().update("loans", v, "_id=?", new String[]{"" + loanId});
    }

    /** Barang yang sudah terjual atau di wishlist tidak ada di tangan siapa pun lagi: tutup pinjamannya. */
    private void closeStrayLoans(SQLiteDatabase d) {
        ContentValues v = new ContentValues();
        v.put("returned_at", System.currentTimeMillis());
        d.update("loans", v, "returned_at=0 AND item_id IN (SELECT _id FROM items WHERE status<>'OWNED')", null);
    }

    /** Pinjamkan beberapa barang sekaligus. Yang tidak di tangan (sudah dipinjam atau bukan milik) dilewati. */
    public int startLoans(java.util.Collection<Long> ids, String borrower, long dueAt) {
        SQLiteDatabase d = w();
        int count = 0;
        d.beginTransaction();
        try {
            for (long id : ids) {
                if (!Models.S_OWNED.equals(statusOf(d, id)) || isOnOrder(d, id) || activeLoan(id) != null) continue;
                startLoan(id, borrower, dueAt);
                count++;
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return count;
    }

    /** Nama peminjam yang pernah dicatat, dari yang paling baru. */
    public List<String> borrowers() {
        List<String> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT borrower FROM loans GROUP BY borrower ORDER BY MAX(loaned_at) DESC",
                null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Pinjaman yang belum kembali dan jatuh tempo sebelum waktu tertentu. */
    public List<Loan> loansDueBefore(long ms) {
        return namedLoans("l.returned_at=0 AND l.due_at<=? ORDER BY l.due_at", new String[]{"" + ms});
    }

    /** Semua pinjaman yang belum kembali, dari yang paling mendesak. */
    public List<Loan> activeLoans() {
        return namedLoans("l.returned_at=0 ORDER BY l.due_at", null);
    }

    /** Semua pinjaman yang sudah kembali, dari yang terbaru. */
    public List<Loan> returnedLoans() {
        return namedLoans("l.returned_at>0 ORDER BY l.returned_at DESC, l._id DESC", null);
    }

    public void extendLoan(long loanId, long dueAt) {
        ContentValues v = new ContentValues();
        v.put("due_at", dueAt);
        w().update("loans", v, "_id=? AND returned_at=0", new String[]{"" + loanId});
    }

    /** Pinjaman beserta nama, kode, dan foto barangnya. */
    private List<Loan> namedLoans(String where, String[] args) {
        List<Loan> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT l.*, i.name AS iname, i.code AS icode, i.photo AS iphoto FROM loans l "
                + "JOIN items i ON i._id=l.item_id WHERE " + where, args)) {
            while (c.moveToNext()) {
                Loan l = readLoan(c);
                l.itemName = c.getString(c.getColumnIndexOrThrow("iname"));
                l.itemCode = c.getString(c.getColumnIndexOrThrow("icode"));
                l.itemPhoto = c.getString(c.getColumnIndexOrThrow("iphoto"));
                out.add(l);
            }
        }
        return out;
    }

    public List<Loan> loanHistory(long itemId) {
        List<Loan> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM loans WHERE item_id=? ORDER BY _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) out.add(readLoan(c));
        }
        return out;
    }

    private Loan readLoan(Cursor c) {
        Loan l = new Loan();
        l.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        l.itemId = c.getLong(c.getColumnIndexOrThrow("item_id"));
        l.borrower = c.getString(c.getColumnIndexOrThrow("borrower"));
        l.loanedAt = c.getLong(c.getColumnIndexOrThrow("loaned_at"));
        l.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
        l.returnedAt = c.getLong(c.getColumnIndexOrThrow("returned_at"));
        return l;
    }

    // =========================================================== RIWAYAT NILAI

    private void insertValue(SQLiteDatabase d, long itemId, long value, long at) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("value", value);
        v.put("at", at);
        d.insert("value_history", null, v);
    }

    /** Catat nilai terbaru. Nilai item dan skornya ikut diperbarui. */
    public void addValue(long itemId, long value, long at) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            insertValue(d, itemId, value, at);
            applyValue(d, itemId, value);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Hapus catatan nilai paling baru (misalnya salah ketik). Catatan satu-satunya tidak dihapus. */
    public void deleteLastValue(long itemId) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            if (countValues(d, itemId) > 1) {
                d.execSQL("DELETE FROM value_history WHERE _id=(SELECT _id FROM value_history WHERE item_id=? "
                        + "ORDER BY at DESC, _id DESC LIMIT 1)", new Object[]{itemId});
                List<ValueRecord> left = values(itemId);
                applyValue(d, itemId, left.get(left.size() - 1).value);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Pasang nilai sekarang pada item dan hitung ulang skornya. */
    private void applyValue(SQLiteDatabase d, long itemId, long value) {
        Item it = item(itemId);
        if (it == null) return;
        ContentValues v = new ContentValues();
        v.put("value", value);
        v.put("score", Rarity.withOverride(Rarity.score(value, it.condition, it.acquiredAt,
                id.kurasi.app.util.Extras.bonus(it.extras)), it.tierOverride));
        d.update("items", v, "_id=?", new String[]{"" + itemId});
    }

    /**
     * Hitung ulang skor barang yang masih dimiliki, karena lama dimiliki ikut dihitung dan terus bertambah.
     * Mengembalikan jumlah item yang skornya berubah.
     */
    public int refreshScores() {
        SQLiteDatabase d = w();
        int changed = 0;
        d.beginTransaction();
        try {
            closeStrayLoans(d); // membereskan data lama yang terlanjur dipinjam padahal sudah terjual
            try (Cursor c = d.rawQuery("SELECT _id, value, condition, acquired_at, tier_override, score, extras FROM items "
                    + "WHERE status='OWNED'", null)) {
                while (c.moveToNext()) {
                    int score = Rarity.withOverride(Rarity.score(c.getLong(1), c.getString(2), c.getLong(3),
                            id.kurasi.app.util.Extras.bonus(c.getString(6))), c.getInt(4));
                    if (score == c.getInt(5)) continue;
                    ContentValues v = new ContentValues();
                    v.put("score", score);
                    d.update("items", v, "_id=?", new String[]{"" + c.getLong(0)});
                    changed++;
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return changed;
    }

    public List<ValueRecord> values(long itemId) {
        List<ValueRecord> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM value_history WHERE item_id=? ORDER BY at, _id",
                new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                ValueRecord v = new ValueRecord();
                v.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                v.itemId = itemId;
                v.value = c.getLong(c.getColumnIndexOrThrow("value"));
                v.at = c.getLong(c.getColumnIndexOrThrow("at"));
                out.add(v);
            }
        }
        return out;
    }

    /** Riwayat nilai semua item dalam satu query: id item ke catatannya, urut dari yang terlama. */
    public Map<Long, List<ValueRecord>> allValues() {
        Map<Long, List<ValueRecord>> out = new HashMap<>();
        try (Cursor c = r().rawQuery("SELECT _id, item_id, value, at FROM value_history ORDER BY item_id, at, _id",
                null)) {
            while (c.moveToNext()) {
                ValueRecord v = new ValueRecord();
                v.id = c.getLong(0);
                v.itemId = c.getLong(1);
                v.value = c.getLong(2);
                v.at = c.getLong(3);
                List<ValueRecord> list = out.get(v.itemId);
                if (list == null) {
                    list = new ArrayList<>();
                    out.put(v.itemId, list);
                }
                list.add(v);
            }
        }
        return out;
    }

    // =========================================================== SET

    public List<SetDef> sets() {
        List<SetDef> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT s.*, (SELECT COUNT(*) FROM items i WHERE i.set_id=s._id AND i.status='OWNED') AS cnt "
                + "FROM sets s ORDER BY s._id", null)) {
            while (c.moveToNext()) {
                SetDef s = new SetDef();
                s.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                s.name = c.getString(c.getColumnIndexOrThrow("name"));
                s.targetCount = c.getInt(c.getColumnIndexOrThrow("target_count"));
                s.count = c.getInt(c.getColumnIndexOrThrow("cnt"));
                s.members = c.getString(c.getColumnIndexOrThrow("members"));
                out.add(s);
            }
        }
        return out;
    }

    public long saveSet(SetDef s) {
        ContentValues v = new ContentValues();
        v.put("name", s.name);
        v.put("target_count", s.targetCount);
        v.put("members", s.members == null ? "" : s.members);
        if (s.id == 0) s.id = w().insertOrThrow("sets", null, v);
        else w().update("sets", v, "_id=?", new String[]{"" + s.id});
        return s.id;
    }

    public void deleteSet(long id) {
        SQLiteDatabase d = w();
        ContentValues v = new ContentValues();
        v.put("set_id", 0);
        d.update("items", v, "set_id=?", new String[]{"" + id});
        d.delete("sets", "_id=?", new String[]{"" + id});
    }

    // =========================================================== KOLEKSI PINTAR

    public List<Models.Smart> smartFilters() {
        List<Models.Smart> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, name, spec FROM smart_filters ORDER BY position, _id", null)) {
            while (c.moveToNext()) {
                Models.Smart s = new Models.Smart();
                s.id = c.getLong(0);
                s.name = c.getString(1);
                s.spec = c.getString(2);
                out.add(s);
            }
        }
        return out;
    }

    public long addSmartFilter(String name, String spec) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("spec", spec);
        v.put("position", countRows("smart_filters"));
        return w().insertOrThrow("smart_filters", null, v);
    }

    public void renameSmartFilter(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        w().update("smart_filters", v, "_id=?", new String[]{"" + id});
    }

    public void deleteSmartFilter(long id) {
        w().delete("smart_filters", "_id=?", new String[]{"" + id});
    }

    // =========================================================== STATISTIK

    public long totalSpend() {
        return sum("SELECT COALESCE(SUM(price),0) FROM items WHERE status<>'WISHLIST'");
    }

    /** Nilai koleksi saat ini. Barang yang sudah terjual tidak dihitung lagi. */
    public long totalValue() {
        return sum("SELECT COALESCE(SUM(value),0) FROM items WHERE status='OWNED'");
    }

    /** Jumlah item berstatus Terjual. */
    public int soldCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='SOLD'");
    }

    /** Jumlah item terjual yang harga jualnya sudah dicatat. */
    public int soldPricedCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='SOLD' AND sold_price>0");
    }

    /**
     * Untung (positif) atau rugi (negatif) dari item terjual yang harga jualnya sudah dicatat, setelah dikurangi
     * biaya perawatannya.
     */
    public long soldProfit() {
        return sum("SELECT COALESCE(SUM(i.sold_price - i.price - COALESCE((SELECT SUM(k.amount) FROM item_costs k "
                + "WHERE k.item_id=i._id),0)),0) FROM items i WHERE i.status='SOLD' AND i.sold_price>0");
    }

    /** Modal barang yang masih dimiliki, pembanding yang adil untuk totalValue(). */
    public long ownedSpend() {
        return sum("SELECT COALESCE(SUM(price),0) FROM items WHERE status='OWNED'");
    }

    public int ownedCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST'");
    }

    public int wishlistCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='WISHLIST'");
    }

    public long wishlistTarget() {
        return sum("SELECT COALESCE(SUM(CASE WHEN target_price>0 THEN target_price ELSE price END),0) "
                + "FROM items WHERE status='WISHLIST'");
    }

    private long sum(String sql) {
        try (Cursor c = r().rawQuery(sql, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    public List<Stat> spendByCollection() {
        List<Stat> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT c.name, c.color, COALESCE(SUM(i.price),0) AS total, COUNT(i._id) AS cnt "
                + "FROM collections c LEFT JOIN items i ON i.collection_id=c._id AND i.status<>'WISHLIST' "
                + "GROUP BY c._id ORDER BY total DESC", null)) {
            while (c.moveToNext()) {
                Stat s = new Stat();
                s.label = c.getString(0);
                s.color = id.kurasi.app.util.Neo.soften(c.getInt(1));
                s.amount = c.getLong(2);
                s.count = c.getInt(3);
                out.add(s);
            }
        }
        return out;
    }

    /** Pengeluaran per bulan untuk [months] bulan terakhir, indeks terakhir = bulan ini. */
    public long[] monthlySpend(int months) {
        long[] out = new long[months];
        Calendar start = Calendar.getInstance();
        start.set(Calendar.DAY_OF_MONTH, 1);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.MONTH, -(months - 1));
        long from = start.getTimeInMillis();
        try (Cursor c = r().rawQuery("SELECT acquired_at, price FROM items WHERE status<>'WISHLIST' AND acquired_at>=?",
                new String[]{"" + from})) {
            Calendar cal = Calendar.getInstance();
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                int idx = (cal.get(Calendar.YEAR) - start.get(Calendar.YEAR)) * 12
                        + cal.get(Calendar.MONTH) - start.get(Calendar.MONTH);
                if (idx >= 0 && idx < months) out[idx] += c.getLong(1);
            }
        }
        return out;
    }

    public long spendThisMonth() {
        long[] m = monthlySpend(1);
        return m[0];
    }

    /** Jumlah item per tier: indeks sesuai urutan enum Rarity. */
    public int[] tierCounts() {
        int[] out = new int[Rarity.values().length];
        try (Cursor c = r().rawQuery("SELECT score FROM items WHERE status<>'WISHLIST'", null)) {
            while (c.moveToNext()) out[Rarity.of(c.getInt(0)).ordinal()]++;
        }
        return out;
    }

    /** Total XP: 10 per item, 5 per foto, 2 per catatan nilai, 3 per peminjaman. */
    public int xp() {
        long items = sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST'");
        long photos = sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST' AND photo<>''");
        long values = sum("SELECT COUNT(*) FROM value_history");
        long loans = sum("SELECT COUNT(*) FROM loans");
        return (int) (items * 10 + photos * 5 + values * 2 + loans * 3);
    }

    /** Waktu item paling lama dibuat, 0 kalau belum ada item. */
    public long firstItemAt() {
        return sum("SELECT COALESCE(MIN(created_at),0) FROM items");
    }

    public boolean isEmpty() {
        return countRows("items") == 0;
    }

    // =========================================================== CADANGAN

    private static final String[] TABLES = {"collections", "field_defs", "sets", "items",
            "item_values", "value_history", "loans", "item_photos", "trash", "smart_filters",
            "care_tasks", "progress_photos", "care_log", "usage_log", "damage_notes", "item_links",
            "borrowed_items", "item_costs", "item_docs", "item_offers", "price_log"};

    /**
     * Path semua foto yang masih dipakai: sampul, nota, foto tambahan, dan foto milik item di tempat sampah.
     * Berkas di luar daftar ini boleh dihapus.
     */
    public java.util.Set<String> photoPaths() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        try (Cursor c = r().rawQuery("SELECT photo, receipt_photo, signature, story_audio FROM items", null)) {
            while (c.moveToNext()) {
                for (int i = 0; i < 4; i++) {
                    String p = c.getString(i);
                    if (p != null && !p.isEmpty()) out.add(p);
                }
            }
        }
        try (Cursor c = r().rawQuery("SELECT path FROM item_photos UNION ALL SELECT path FROM progress_photos "
                + "UNION ALL SELECT path FROM item_docs "
                + "UNION ALL SELECT photo FROM damage_notes WHERE photo<>''", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        out.addAll(TrashBin.photos(r()));
        return out;
    }

    /** Seluruh isi database sebagai JSON. Foto hanya berupa path, berkasnya dibawa oleh util.Backup. */
    public org.json.JSONObject dump() throws org.json.JSONException {
        org.json.JSONObject root = new org.json.JSONObject();
        root.put("app", "kurasi");
        root.put("version", 1);
        root.put("created", System.currentTimeMillis());
        for (String t : TABLES) {
            org.json.JSONArray arr = new org.json.JSONArray();
            try (Cursor c = r().rawQuery("SELECT * FROM " + t, null)) {
                String[] names = c.getColumnNames();
                while (c.moveToNext()) {
                    org.json.JSONObject o = new org.json.JSONObject();
                    for (int i = 0; i < names.length; i++) {
                        switch (c.getType(i)) {
                            case Cursor.FIELD_TYPE_INTEGER: o.put(names[i], c.getLong(i)); break;
                            case Cursor.FIELD_TYPE_FLOAT: o.put(names[i], c.getDouble(i)); break;
                            case Cursor.FIELD_TYPE_NULL: break;
                            default: o.put(names[i], c.getString(i));
                        }
                    }
                    arr.put(o);
                }
            }
            root.put(t, arr);
        }
        // nomor kode yang pernah dipakai ikut dicadangkan, supaya di HP lain pun tidak dipakai ulang
        org.json.JSONObject counters = new org.json.JSONObject();
        try (Cursor c = r().rawQuery("SELECT prefix, last FROM " + CodeBook.TABLE, null)) {
            while (c.moveToNext()) counters.put(c.getString(0), c.getInt(1));
        }
        root.put(CodeBook.TABLE, counters);
        return root;
    }

    /** Hasil menggabungkan cadangan ke data yang ada. */
    public static final class MergeResult {
        /** Barang baru yang masuk, dan barang yang dilewati karena sudah ada. */
        public int added, skipped;
        /** Koleksi dan seri yang baru dibuat karena belum ada namanya. */
        public int collections, sets;
    }

    /**
     * Tambahkan isi cadangan ke data yang ada tanpa menghapus apa pun. Barang yang sudah ada dilewati. Foto
     * dicocokkan seperti restore(root, photoMap).
     */
    public MergeResult merge(org.json.JSONObject root, java.util.Map<String, String> photoMap)
            throws org.json.JSONException {
        return Merger.run(w(), root, photoMap);
    }

    /** Ganti seluruh isi database dengan isi cadangan. Semua data lama dihapus. */
    public void restore(org.json.JSONObject root) throws org.json.JSONException {
        restore(root, null);
    }

    /** Path foto di cadangan menunjuk HP lama. Cocokkan lewat nama berkas ke foto yang sudah dipulihkan. */
    static String remapPhoto(String path, java.util.Map<String, String> photoMap) {
        if (path == null || path.isEmpty()) return "";
        if (photoMap != null) {
            String mapped = photoMap.get(path.substring(path.lastIndexOf('/') + 1));
            if (mapped != null) return mapped;
        }
        return new java.io.File(path).exists() ? path : "";
    }

    /**
     * Seperti restore(root), tetapi foto dicocokkan dengan [photoMap] (nama berkas lama ke path baru).
     * Foto yang berkasnya tidak ditemukan dikosongkan supaya tidak menunjuk berkas yang hilang.
     */
    public void restore(org.json.JSONObject root, java.util.Map<String, String> photoMap)
            throws org.json.JSONException {
        if (!"kurasi".equals(root.optString("app"))) throw new org.json.JSONException("Bukan file cadangan Kurasi");
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            for (int i = TABLES.length - 1; i >= 0; i--) d.delete(TABLES[i], null, null);
            for (String t : TABLES) {
                org.json.JSONArray arr = root.optJSONArray(t);
                if (arr == null) continue;
                for (int k = 0; k < arr.length(); k++) {
                    org.json.JSONObject o = arr.getJSONObject(k);
                    ContentValues v = new ContentValues();
                    java.util.Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        Object val = o.get(key);
                        if (val instanceof Long || val instanceof Integer) v.put(key, ((Number) val).longValue());
                        else if (val instanceof Double) v.put(key, (Double) val);
                        else v.put(key, String.valueOf(val));
                    }
                    if ("items".equals(t)) {
                        v.put("photo", remapPhoto(v.getAsString("photo"), photoMap));
                        v.put("receipt_photo", remapPhoto(v.getAsString("receipt_photo"), photoMap));
                        if (v.containsKey("signature")) v.put("signature", remapPhoto(v.getAsString("signature"), photoMap));
                        if (v.containsKey("story_audio")) {
                            v.put("story_audio", remapPhoto(v.getAsString("story_audio"), photoMap));
                        }
                    } else if ("item_photos".equals(t) || "progress_photos".equals(t)
                            || "item_docs".equals(t)) {
                        String path = remapPhoto(v.getAsString("path"), photoMap);
                        if (path.isEmpty()) continue;
                        v.put("path", path);
                    } else if ("damage_notes".equals(t)) {
                        v.put("photo", remapPhoto(v.getAsString("photo"), photoMap));
                    } else if ("trash".equals(t)) {
                        v.put("photo", remapPhoto(v.getAsString("photo"), photoMap));
                        v.put("data", TrashBin.remap(v.getAsString("data"), photoMap));
                    }
                    d.insertOrThrow(t, null, v);
                }
            }
            // catatan nomor tidak dihapus, hanya dinaikkan: label QR yang sudah dicetak di HP ini tetap aman
            org.json.JSONObject counters = root.optJSONObject(CodeBook.TABLE);
            if (counters != null) {
                java.util.Iterator<String> prefixes = counters.keys();
                while (prefixes.hasNext()) {
                    String prefix = prefixes.next();
                    CodeBook.remember(d, prefix, counters.getInt(prefix));
                }
            }
            CodeBook.repair(d);
            closeStrayLoans(d);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }
}
