package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/** Cadangan: ekspor, pulihkan, dan gabung data. */
class BackupRepo extends StatsRepo {
    BackupRepo(Context c) {
        super(c);
    }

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
