package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.util.Rarity;

/** Item: daftar, baca, simpan, aksi banyak item, dan impor. */
class ItemRepo extends LoanRepo {
    ItemRepo(Context c) {
        super(c);
    }

    static final String ITEM_SELECT = "SELECT i.*, c.name AS cname, c.color AS ccolor, c.frame AS cframe, "
            + "(SELECT COUNT(*) FROM loans l WHERE l.item_id=i._id AND l.returned_at=0) AS loaned "
            + "FROM items i JOIN collections c ON c._id=i.collection_id";

    // Pilihan urutan daftar item
    public static final int SORT_NEWEST = 0, SORT_SCORE = 1, SORT_PRICE = 2, SORT_NAME = 3, SORT_OLDEST = 4;

    /**
     * @param collectionId 0 = semua koleksi
     * @param status       null = semua, "NOT_WISHLIST" = pemilik + terjual, atau status tertentu
     * @param query        pencarian nama, kode, catatan, atau detail item; boleh kosong
     */
    public List<Item> items(long collectionId, String status, String query) {
        return items(collectionId, status, query, SORT_NEWEST);
    }

    static String orderBy(int sort) {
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

    List<Item> readItems(String sql, String[] args) {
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

    int countValues(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM value_history WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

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

    void insertValue(SQLiteDatabase d, long itemId, long value, long at) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("value", value);
        v.put("at", at);
        d.insert("value_history", null, v);
    }
}
