package id.kurasi.app.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/** Dasar: koneksi database dan hitungan yang dipakai banyak topik. */
class RepoBase {
    final Db helper;

    RepoBase(Context c) {
        helper = new Db(c.getApplicationContext());
    }

    SQLiteDatabase r() {
        return helper.getReadableDatabase();
    }

    SQLiteDatabase w() {
        return helper.getWritableDatabase();
    }

    int countRows(String table) {
        try (Cursor c = r().rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    static int countRows(SQLiteDatabase d, String table, long itemId) {
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM " + table + " WHERE item_id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    long sum(String sql) {
        try (Cursor c = r().rawQuery(sql, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }
}
