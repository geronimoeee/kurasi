package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.ValueRecord;
import id.kurasi.app.util.Rarity;

/** Riwayat nilai, skor, penyusutan, dan batas isi koleksi. */
class ValueRepo extends ItemRepo {
    ValueRepo(Context c) {
        super(c);
    }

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
    void applyValue(SQLiteDatabase d, long itemId, long value) {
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
}
