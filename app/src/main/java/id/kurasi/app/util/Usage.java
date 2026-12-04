package id.kurasi.app.util;

import java.util.TimeZone;

/** Hitungan pemakaian barang: biaya per pakai dan berapa lama tidak disentuh. */
public final class Usage {
    private Usage() {}

    /** Harga beli dibagi jumlah pakai, dibulatkan. 0 kalau harga atau pemakaiannya belum ada. */
    public static long costPerUse(long price, long uses) {
        if (price <= 0 || uses <= 0) return 0;
        return Math.round(price / (double) uses);
    }

    /** Hari kalender sejak terakhir dipakai. -1 kalau belum pernah dicatat. */
    public static int idleDays(long lastUsed, long now, TimeZone tz) {
        if (lastUsed <= 0) return -1;
        return Math.max(0, -CareDue.daysLeft(lastUsed, now, tz));
    }

    /** "dipakai hari ini", "kemarin", "12 hari lalu", "belum pernah". */
    public static String idleText(int idleDays) {
        if (idleDays < 0) return "belum pernah dicatat";
        if (idleDays == 0) return "dipakai hari ini";
        if (idleDays == 1) return "kemarin";
        return idleDays + " hari lalu";
    }

    /** Sudah dicatat dipakai hari ini, jadi tombolnya tidak menghitung dua kali. */
    public static boolean usedToday(long lastUsed, long now, TimeZone tz) {
        return lastUsed > 0 && CareDue.daysLeft(lastUsed, now, tz) == 0;
    }
}
