package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.HashSet;
import id.kurasi.app.util.Fmt;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.SetDef;

/** Koleksi beserta isiannya, set, dan koleksi pintar (saringan tersimpan). */
class CollectionRepo extends RepoBase {
    CollectionRepo(Context c) {
        super(c);
    }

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

    String prefixOfCollection(long collectionId) {
        Collection col = collection(collectionId);
        return col == null ? "ITM" : col.prefix;
    }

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
}
