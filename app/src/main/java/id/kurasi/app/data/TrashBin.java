package id.kurasi.app.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Tempat sampah: item yang dihapus dibungkus utuh menjadi satu baris berisi JSON, lalu bisa dibongkar lagi.
 * Fungsi yang mengubah data dipanggil di dalam transaksi.
 */
final class TrashBin {
    private TrashBin() {}

    private static final String ITEM = "item";
    /** Tabel anak item yang ikut dibungkus. */
    private static final String[] CHILDREN = {"item_values", "value_history", "loans", "item_photos", "care_tasks",
            "progress_photos", "care_log", "usage_log", "damage_notes", "item_links", "item_costs", "item_docs",
            "item_offers", "price_log"};

    /** Mengembalikan id isi sampah yang baru, atau 0 kalau itemnya tidak ada. */
    static long put(SQLiteDatabase d, long itemId, long now) {
        String[] who = {"" + itemId};
        try {
            JSONArray rows = rows(d, "SELECT * FROM items WHERE _id=?", who);
            if (rows.length() == 0) return 0;
            JSONObject item = rows.getJSONObject(0);
            JSONObject data = new JSONObject();
            data.put(ITEM, item);
            for (String table : CHILDREN) {
                data.put(table, rows(d, "SELECT * FROM " + table + " WHERE item_id=?", who));
            }
            ContentValues v = new ContentValues();
            v.put("collection_id", item.getLong("collection_id"));
            v.put("code", item.optString("code"));
            v.put("name", item.optString("name"));
            v.put("photo", item.optString("photo"));
            v.put("deleted_at", now);
            v.put("data", data.toString());
            long trashId = d.insertOrThrow("trash", null, v);
            d.delete("items", "_id=?", who);
            return trashId;
        } catch (JSONException e) {
            // lebih baik batal seluruhnya daripada item terhapus tanpa salinan
            throw new IllegalStateException("Item tidak bisa dipindahkan ke tempat sampah", e);
        }
    }

    /** Bongkar satu isi sampah kembali menjadi item. 0 kalau tidak ada. */
    static long take(SQLiteDatabase d, long trashId) throws JSONException {
        String text;
        try (Cursor c = d.rawQuery("SELECT data FROM trash WHERE _id=?", new String[]{"" + trashId})) {
            if (!c.moveToFirst()) return 0;
            text = c.getString(0);
        }
        JSONObject data = new JSONObject(text);
        ContentValues item = values(data.getJSONObject(ITEM));
        Long oldId = item.getAsLong("_id");
        if (oldId == null || exists(d, "items", "_id", "" + oldId)) item.remove("_id");
        String code = item.getAsString("code");
        if (exists(d, "items", "code", code)) item.put("code", CodeBook.next(d, ItemCodes.prefixOf(code)));
        Long set = item.getAsLong("set_id");
        if (set != null && set > 0 && !exists(d, "sets", "_id", "" + set)) item.put("set_id", 0);
        long itemId = d.insertOrThrow("items", null, item);

        // jadwal perawatan mendapat id baru, jadi riwayatnya diarahkan ke id yang baru itu
        Map<Long, Long> careIds = new java.util.HashMap<>();
        for (String table : CHILDREN) {
            JSONArray rows = data.optJSONArray(table);
            if (rows == null) continue;
            for (int i = 0; i < rows.length(); i++) {
                ContentValues v = values(rows.getJSONObject(i));
                Long oldRowId = v.getAsLong("_id");
                v.remove("_id");
                v.put("item_id", itemId);
                // detail yang sudah dihapus dari koleksinya tidak bisa dipasang lagi
                if ("item_values".equals(table)
                        && !exists(d, "field_defs", "_id", v.getAsString("field_id"))) continue;
                // hubungan hanya dipasang lagi kalau barang pasangannya masih ada, dan selalu dua arah
                if ("item_links".equals(table)) {
                    Long other = v.getAsLong("other_id");
                    if (other == null || other == itemId || !exists(d, "items", "_id", "" + other)) continue;
                    Repo.insertLink(d, itemId, other);
                    Repo.insertLink(d, other, itemId);
                    continue;
                }
                if ("care_log".equals(table)) {
                    Long careId = careIds.get(v.getAsLong("care_id"));
                    if (careId == null) continue;
                    v.put("care_id", careId);
                }
                long newId = d.insertOrThrow(table, null, v);
                if ("care_tasks".equals(table) && oldRowId != null) careIds.put(oldRowId, newId);
            }
        }
        d.delete("trash", "_id=?", new String[]{"" + trashId});
        return itemId;
    }

    static List<Models.Trash> list(SQLiteDatabase d) {
        List<Models.Trash> out = new ArrayList<>();
        try (Cursor c = d.rawQuery("SELECT t._id, t.code, t.name, t.photo, t.deleted_at, c.name FROM trash t "
                + "JOIN collections c ON c._id=t.collection_id ORDER BY t.deleted_at DESC, t._id DESC", null)) {
            while (c.moveToNext()) {
                Models.Trash t = new Models.Trash();
                t.id = c.getLong(0);
                t.code = c.getString(1);
                t.name = c.getString(2);
                t.photo = c.getString(3);
                t.deletedAt = c.getLong(4);
                t.collectionName = c.getString(5);
                out.add(t);
            }
        }
        return out;
    }

    /** Path semua foto milik item di tempat sampah. Isi yang rusak membuat gagal, supaya fotonya tidak dibuang. */
    static List<String> photos(SQLiteDatabase d) {
        List<String> out = new ArrayList<>();
        try (Cursor c = d.rawQuery("SELECT data FROM trash", null)) {
            while (c.moveToNext()) {
                JSONObject data = new JSONObject(c.getString(0));
                JSONObject item = data.getJSONObject(ITEM);
                add(out, item.optString("photo"));
                add(out, item.optString("receipt_photo"));
                add(out, item.optString("signature"));
                add(out, item.optString("story_audio"));
                for (String table : new String[]{"item_photos", "progress_photos", "item_docs"}) {
                    JSONArray more = data.optJSONArray(table);
                    for (int i = 0; more != null && i < more.length(); i++) {
                        add(out, more.getJSONObject(i).optString("path"));
                    }
                }
                JSONArray damage = data.optJSONArray("damage_notes");
                for (int i = 0; damage != null && i < damage.length(); i++) {
                    add(out, damage.getJSONObject(i).optString("photo"));
                }
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Isi tempat sampah tidak terbaca", e);
        }
        return out;
    }

    private static void add(List<String> out, String path) {
        if (!path.isEmpty()) out.add(path);
    }

    /** Arahkan path foto di dalam [text] ke berkas yang baru dipulihkan dari cadangan. */
    static String remap(String text, Map<String, String> photoMap) throws JSONException {
        JSONObject data = new JSONObject(text);
        JSONObject item = data.getJSONObject(ITEM);
        item.put("photo", Repo.remapPhoto(item.optString("photo"), photoMap));
        item.put("receipt_photo", Repo.remapPhoto(item.optString("receipt_photo"), photoMap));
        if (item.has("signature")) item.put("signature", Repo.remapPhoto(item.optString("signature"), photoMap));
        if (item.has("story_audio")) item.put("story_audio", Repo.remapPhoto(item.optString("story_audio"), photoMap));
        for (String table : new String[]{"item_photos", "progress_photos", "item_docs"}) {
            JSONArray more = data.optJSONArray(table);
            if (more == null) continue;
            JSONArray kept = new JSONArray();
            for (int i = 0; i < more.length(); i++) {
                JSONObject photo = more.getJSONObject(i);
                String path = Repo.remapPhoto(photo.optString("path"), photoMap);
                if (path.isEmpty()) continue;
                photo.put("path", path);
                kept.put(photo);
            }
            data.put(table, kept);
        }
        JSONArray damage = data.optJSONArray("damage_notes");
        for (int i = 0; damage != null && i < damage.length(); i++) {
            JSONObject note = damage.getJSONObject(i);
            note.put("photo", Repo.remapPhoto(note.optString("photo"), photoMap));
        }
        return data.toString();
    }

    private static boolean exists(SQLiteDatabase d, String table, String column, String value) {
        try (Cursor c = d.rawQuery("SELECT 1 FROM " + table + " WHERE " + column + "=? LIMIT 1",
                new String[]{value})) {
            return c.moveToFirst();
        }
    }

    private static JSONArray rows(SQLiteDatabase d, String sql, String[] args) throws JSONException {
        JSONArray out = new JSONArray();
        try (Cursor c = d.rawQuery(sql, args)) {
            String[] names = c.getColumnNames();
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                for (int i = 0; i < names.length; i++) {
                    if (c.getType(i) == Cursor.FIELD_TYPE_INTEGER) o.put(names[i], c.getLong(i));
                    else if (c.getType(i) != Cursor.FIELD_TYPE_NULL) o.put(names[i], c.getString(i));
                }
                out.put(o);
            }
        }
        return out;
    }

    private static ContentValues values(JSONObject o) throws JSONException {
        ContentValues v = new ContentValues();
        Iterator<String> keys = o.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = o.get(key);
            if (value instanceof Number) v.put(key, ((Number) value).longValue());
            else v.put(key, String.valueOf(value));
        }
        return v;
    }
}
