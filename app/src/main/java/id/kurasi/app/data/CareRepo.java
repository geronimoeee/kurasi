package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import id.kurasi.app.data.Models.Item;

/** Perawatan barang: jadwal, foto perkembangan, pemakaian, dokumen, biaya, dan kerusakan. */
class CareRepo extends TrashRepo {
    CareRepo(Context c) {
        super(c);
    }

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
}
