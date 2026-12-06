package id.kurasi.app.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import id.kurasi.app.util.SetMembers;

/**
 * Gabungkan isi cadangan ke data yang sudah ada, tanpa menghapus apa pun. Koleksi, isian, dan seri yang namanya
 * sama dipakai bersama. Barang yang sudah ada (koleksi, nama, dan tanggal beli sama) dilewati beserta riwayatnya,
 * supaya menggabungkan dua kali tidak membuat kartu dobel. Tempat sampah dan koleksi pintar tidak ikut digabung.
 */
final class Merger {
    private Merger() {}

    private static final long DAY = 24L * 3600 * 1000;

    /** Tabel anak barang, urut supaya jadwal perawatan masuk sebelum riwayatnya. */
    private static final String[] CHILDREN = {"item_values", "value_history", "loans", "item_photos",
            "care_tasks", "progress_photos", "care_log", "usage_log", "damage_notes", "item_costs", "item_docs",
            "item_offers", "price_log"};

    static Repo.MergeResult run(SQLiteDatabase d, JSONObject root, Map<String, String> photoMap)
            throws JSONException {
        if (!"kurasi".equals(root.optString("app"))) throw new JSONException("Bukan file cadangan Kurasi");
        Repo.MergeResult out = new Repo.MergeResult();
        Map<String, Set<String>> columns = new HashMap<>();
        d.beginTransaction();
        try {
            Map<Long, Long> cols = collections(d, root.optJSONArray("collections"), columns, out);
            Map<Long, Long> fields = fields(d, root.optJSONArray("field_defs"), cols, columns);
            Map<Long, Long> sets = sets(d, root.optJSONArray("sets"), columns, out);

            // barang: yang sudah ada dipetakan ke barang lokal, yang baru dimasukkan. Tiap barang lokal hanya
            // dipakai sekali, jadi dua barang kembar di cadangan tetap jadi dua kalau di HP ini baru ada satu.
            Map<String, java.util.ArrayDeque<Long>> local = new HashMap<>();
            try (Cursor c = d.rawQuery("SELECT _id, collection_id, name, acquired_at FROM items ORDER BY _id", null)) {
                while (c.moveToNext()) {
                    String key = itemKey(c.getLong(1), c.getString(2), c.getLong(3));
                    java.util.ArrayDeque<Long> q = local.get(key);
                    if (q == null) local.put(key, q = new java.util.ArrayDeque<>());
                    q.add(c.getLong(0));
                }
            }
            Map<Long, Long> items = new HashMap<>();
            Set<Long> added = new HashSet<>();
            JSONArray arr = root.optJSONArray("items");
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                long oldId = o.optLong("_id");
                Long col = cols.get(o.optLong("collection_id"));
                if (col == null) continue;
                String key = itemKey(col, o.optString("name"), o.optLong("acquired_at"));
                java.util.ArrayDeque<Long> same = local.get(key);
                Long existing = same == null ? null : same.poll();
                if (existing != null) {
                    items.put(oldId, existing);
                    out.skipped++;
                    continue;
                }
                ContentValues v = values(d, "items", o, columns);
                v.remove("_id");
                v.put("collection_id", col);
                Long set = sets.get(o.optLong("set_id"));
                v.put("set_id", set == null ? 0 : set);
                for (String p : new String[]{"photo", "receipt_photo", "signature", "story_audio"}) {
                    if (v.containsKey(p)) v.put(p, Repo.remapPhoto(v.getAsString(p), photoMap));
                }
                long newId = d.insertOrThrow("items", null, v);
                items.put(oldId, newId);
                added.add(newId);
                out.added++;
            }

            // riwayat hanya untuk barang yang baru masuk; barang lama sudah punya riwayatnya sendiri
            Map<Long, Long> cares = new HashMap<>();
            for (String table : CHILDREN) {
                JSONArray rows = root.optJSONArray(table);
                for (int i = 0; rows != null && i < rows.length(); i++) {
                    JSONObject o = rows.getJSONObject(i);
                    Long item = items.get(o.optLong("item_id"));
                    if (item == null || !added.contains(item)) continue;
                    ContentValues v = values(d, table, o, columns);
                    long oldRow = o.optLong("_id");
                    v.remove("_id");
                    v.put("item_id", item);
                    if ("item_values".equals(table)) {
                        Long field = fields.get(o.optLong("field_id"));
                        if (field == null) continue;
                        v.put("field_id", field);
                    } else if ("care_log".equals(table)) {
                        Long care = cares.get(o.optLong("care_id"));
                        if (care == null) continue;
                        v.put("care_id", care);
                    } else if ("item_photos".equals(table) || "progress_photos".equals(table)
                            || "item_docs".equals(table)) {
                        String path = Repo.remapPhoto(v.getAsString("path"), photoMap);
                        if (path.isEmpty()) continue;
                        v.put("path", path);
                    } else if ("damage_notes".equals(table)) {
                        v.put("photo", Repo.remapPhoto(v.getAsString("photo"), photoMap));
                    }
                    long newRow = d.insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_IGNORE);
                    if ("care_tasks".equals(table) && newRow > 0) cares.put(oldRow, newRow);
                }
            }

            // hubungan antarbarang: dipasang kalau salah satunya baru, selalu dua arah
            JSONArray links = root.optJSONArray("item_links");
            for (int i = 0; links != null && i < links.length(); i++) {
                JSONObject o = links.getJSONObject(i);
                Long a = items.get(o.optLong("item_id")), b = items.get(o.optLong("other_id"));
                if (a == null || b == null || a.equals(b) || (!added.contains(a) && !added.contains(b))) continue;
                Repo.insertLink(d, a, b);
                Repo.insertLink(d, b, a);
            }

            borrowed(d, root.optJSONArray("borrowed_items"), columns);

            // kode yang sama dengan barang lama diberi nomor baru; barang lama tetap memegang kodenya
            CodeBook.repair(d);
            ContentValues closed = new ContentValues();
            closed.put("returned_at", System.currentTimeMillis());
            d.update("loans", closed,
                    "returned_at=0 AND item_id IN (SELECT _id FROM items WHERE status<>'OWNED')", null);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return out;
    }

    /** Kunci barang yang sama: koleksi, nama (tanpa beda huruf dan tanda baca), dan hari beli. */
    static String itemKey(long collectionId, String name, long acquiredAt) {
        return collectionId + "|" + SetMembers.key(name) + "|" + Math.floorDiv(acquiredAt, DAY);
    }

    private static String nameKey(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    private static Map<Long, Long> collections(SQLiteDatabase d, JSONArray arr, Map<String, Set<String>> columns,
                                               Repo.MergeResult out) throws JSONException {
        Map<String, Long> local = new HashMap<>();
        int position = 0;
        try (Cursor c = d.rawQuery("SELECT _id, name, position FROM collections", null)) {
            while (c.moveToNext()) {
                local.put(nameKey(c.getString(1)), c.getLong(0));
                position = Math.max(position, c.getInt(2) + 1);
            }
        }
        Map<Long, Long> map = new HashMap<>();
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String key = nameKey(o.optString("name"));
            Long id = local.get(key);
            if (id == null) {
                ContentValues v = values(d, "collections", o, columns);
                v.remove("_id");
                // koleksi baru ditaruh di belakang koleksi yang sudah ada
                v.put("position", position++);
                id = d.insertOrThrow("collections", null, v);
                local.put(key, id);
                out.collections++;
            }
            map.put(o.optLong("_id"), id);
        }
        return map;
    }

    private static Map<Long, Long> fields(SQLiteDatabase d, JSONArray arr, Map<Long, Long> cols,
                                          Map<String, Set<String>> columns) throws JSONException {
        Map<String, Long> local = new HashMap<>();
        Map<Long, Integer> next = new HashMap<>();
        try (Cursor c = d.rawQuery("SELECT _id, collection_id, name, position FROM field_defs", null)) {
            while (c.moveToNext()) {
                local.put(c.getLong(1) + "|" + nameKey(c.getString(2)), c.getLong(0));
                Integer n = next.get(c.getLong(1));
                next.put(c.getLong(1), Math.max(n == null ? 0 : n, c.getInt(3) + 1));
            }
        }
        Map<Long, Long> map = new HashMap<>();
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Long col = cols.get(o.optLong("collection_id"));
            if (col == null) continue;
            String key = col + "|" + nameKey(o.optString("name"));
            Long id = local.get(key);
            if (id == null) {
                ContentValues v = values(d, "field_defs", o, columns);
                v.remove("_id");
                v.put("collection_id", col);
                Integer n = next.get(col);
                v.put("position", n == null ? 0 : n);
                next.put(col, (n == null ? 0 : n) + 1);
                id = d.insertOrThrow("field_defs", null, v);
                local.put(key, id);
            }
            map.put(o.optLong("_id"), id);
        }
        return map;
    }

    private static Map<Long, Long> sets(SQLiteDatabase d, JSONArray arr, Map<String, Set<String>> columns,
                                        Repo.MergeResult out) throws JSONException {
        Map<String, long[]> local = new HashMap<>();
        Map<Long, String> members = new HashMap<>();
        boolean hasMembers = columns(d, "sets", columns).contains("members");
        try (Cursor c = d.rawQuery("SELECT * FROM sets", null)) {
            while (c.moveToNext()) {
                long id = c.getLong(c.getColumnIndexOrThrow("_id"));
                local.put(nameKey(c.getString(c.getColumnIndexOrThrow("name"))),
                        new long[]{id, c.getInt(c.getColumnIndexOrThrow("target_count"))});
                if (hasMembers) members.put(id, c.getString(c.getColumnIndexOrThrow("members")));
            }
        }
        Map<Long, Long> map = new HashMap<>();
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String key = nameKey(o.optString("name"));
            long[] found = local.get(key);
            long id;
            if (found == null) {
                ContentValues v = values(d, "sets", o, columns);
                v.remove("_id");
                id = d.insertOrThrow("sets", null, v);
                local.put(key, new long[]{id, o.optInt("target_count")});
                members.put(id, o.optString("members"));
                out.sets++;
            } else {
                id = found[0];
                // seri yang sama: daftar isinya disatukan, targetnya diambil yang lebih besar
                String theirs = o.optString("members");
                ContentValues v = new ContentValues();
                java.util.List<String> joined = SetMembers.parse(
                        (members.containsKey(id) ? members.get(id) : "") + "\n" + theirs);
                if (hasMembers) {
                    v.put("members", SetMembers.join(joined));
                    members.put(id, v.getAsString("members"));
                }
                int target = (int) Math.max(found[1], o.optInt("target_count"));
                v.put("target_count", SetMembers.target(target, joined));
                d.update("sets", v, "_id=?", new String[]{"" + id});
            }
            map.put(o.optLong("_id"), id);
        }
        return map;
    }

    private static void borrowed(SQLiteDatabase d, JSONArray arr, Map<String, Set<String>> columns)
            throws JSONException {
        if (arr == null) return;
        Set<String> local = new HashSet<>();
        try (Cursor c = d.rawQuery("SELECT name, owner, borrowed_at FROM borrowed_items", null)) {
            while (c.moveToNext()) local.add(borrowKey(c.getString(0), c.getString(1), c.getLong(2)));
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String key = borrowKey(o.optString("name"), o.optString("owner"), o.optLong("borrowed_at"));
            if (!local.add(key)) continue;
            ContentValues v = values(d, "borrowed_items", o, columns);
            v.remove("_id");
            d.insertOrThrow("borrowed_items", null, v);
        }
    }

    private static String borrowKey(String name, String owner, long at) {
        return SetMembers.key(name) + "|" + SetMembers.key(owner) + "|" + Math.floorDiv(at, DAY);
    }

    /** Kolom yang ada di tabel lokal; kolom dari cadangan versi lebih baru yang tidak dikenal dilewati. */
    private static Set<String> columns(SQLiteDatabase d, String table, Map<String, Set<String>> cache) {
        Set<String> cols = cache.get(table);
        if (cols != null) return cols;
        cols = new HashSet<>();
        try (Cursor c = d.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int name = c.getColumnIndexOrThrow("name");
            while (c.moveToNext()) cols.add(c.getString(name));
        }
        cache.put(table, cols);
        return cols;
    }

    private static ContentValues values(SQLiteDatabase d, String table, JSONObject o,
                                        Map<String, Set<String>> cache) throws JSONException {
        Set<String> cols = columns(d, table, cache);
        ContentValues v = new ContentValues();
        Iterator<String> keys = o.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!cols.contains(key)) continue;
            Object val = o.get(key);
            if (val == JSONObject.NULL) continue;
            if (val instanceof Long || val instanceof Integer) v.put(key, ((Number) val).longValue());
            else if (val instanceof Double) v.put(key, (Double) val);
            else v.put(key, String.valueOf(val));
        }
        return v;
    }
}
