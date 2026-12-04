package id.kurasi.app.util;

import java.util.Calendar;
import java.util.TimeZone;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Batas belanja bulanan: berapa yang ditambahkan sebuah barang ke pengeluaran bulan ini. */
public final class Budget {
    private Budget() {}

    /** Sama bulan dan tahunnya dengan [now]. */
    public static boolean sameMonth(long at, long now, TimeZone tz) {
        if (at <= 0) return false;
        Calendar a = Calendar.getInstance(tz);
        a.setTimeInMillis(at);
        Calendar b = Calendar.getInstance(tz);
        b.setTimeInMillis(now);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.MONTH) == b.get(Calendar.MONTH);
    }

    /** Bagian harga barang yang dihitung sebagai belanja bulan ini (sama dengan perhitungan di Statistik). */
    public static long counted(Item it, long now, TimeZone tz) {
        if (it == null || Models.S_WISHLIST.equals(it.status)) return 0;
        return sameMonth(it.acquiredAt, now, tz) ? Math.max(0, it.price) : 0;
    }

    /** Tambahan belanja bulan ini kalau [before] diganti menjadi [after]. [before] null untuk barang baru. */
    public static long added(Item before, Item after, long now, TimeZone tz) {
        return counted(after, now, tz) - counted(before, now, tz);
    }

    /** Setelah barang ini disimpan, belanja bulan ini berada di atas batas. Tidak dihitung kalau belanjanya turun. */
    public static boolean over(long used, long limit, long added) {
        return limit > 0 && added > 0 && used + added > limit;
    }
}
