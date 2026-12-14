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

/** Keterangan tambahan item: lokasi, barcode, hadiah, tag, barang terkait, pewarisan, sidik foto. */
class ItemDetailRepo extends CareRepo {
    ItemDetailRepo(Context c) {
        super(c);
    }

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
}
