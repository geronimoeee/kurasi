package id.kurasi.app.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pencatat nomor kode item per awalan. Nomornya hanya naik, jadi kode item yang sudah dihapus tidak dipakai lagi
 * dan label QR lama tidak menunjuk ke barang lain. Semua fungsi dipanggil di dalam transaksi.
 */
final class CodeBook {
    private CodeBook() {}

    static final String TABLE = "code_counters";

    static void createTable(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE IF NOT EXISTS code_counters ("
                + "prefix TEXT PRIMARY KEY,"
                + "last INTEGER NOT NULL)");
    }

    /** Kode baru untuk awalan ini. Dua koleksi berawalan sama berbagi urutan nomor, jadi kodenya tidak dobel. */
    static String next(SQLiteDatabase d, String prefix) {
        int number = Math.max(last(d, prefix), highestInUse(d, prefix)) + 1;
        remember(d, prefix, number);
        return ItemCodes.format(prefix, number);
    }

    /** Catat bahwa nomor sampai [number] sudah pernah dipakai. Catatan yang lebih besar tidak diturunkan. */
    static void remember(SQLiteDatabase d, String prefix, int number) {
        if (number <= last(d, prefix)) return;
        ContentValues v = new ContentValues();
        v.put("prefix", prefix);
        v.put("last", number);
        d.insertWithOnConflict(TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /**
     * Samakan catatan nomor dengan kode yang ada, lalu beri kode baru ke item yang kodenya dobel. Item paling lama
     * mempertahankan kodenya, karena itu juga item yang selama ini terbuka saat QR-nya dipindai.
     */
    static void repair(SQLiteDatabase d) {
        List<long[]> ids = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        try (Cursor c = d.rawQuery("SELECT _id, code FROM items ORDER BY _id", null)) {
            while (c.moveToNext()) {
                ids.add(new long[]{c.getLong(0)});
                codes.add(c.getString(1));
            }
        }
        for (String code : codes) remember(d, ItemCodes.prefixOf(code), ItemCodes.numberOf(code));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < codes.size(); i++) {
            if (seen.add(codes.get(i))) continue;
            ContentValues v = new ContentValues();
            v.put("code", next(d, ItemCodes.prefixOf(codes.get(i))));
            d.update("items", v, "_id=?", new String[]{"" + ids.get(i)[0]});
        }
    }

    private static int last(SQLiteDatabase d, String prefix) {
        try (Cursor c = d.rawQuery("SELECT last FROM code_counters WHERE prefix=?", new String[]{prefix})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private static int highestInUse(SQLiteDatabase d, String prefix) {
        int max = 0;
        try (Cursor c = d.rawQuery("SELECT code FROM items", null)) {
            while (c.moveToNext()) {
                String code = c.getString(0);
                if (prefix.equals(ItemCodes.prefixOf(code))) max = Math.max(max, ItemCodes.numberOf(code));
            }
        }
        return max;
    }
}
