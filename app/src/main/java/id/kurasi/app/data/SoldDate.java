package id.kurasi.app.data;

import java.util.Calendar;

/** Aturan tanggal jual. Logika murni supaya bisa diuji tanpa emulator. */
public final class SoldDate {
    private SoldDate() {}

    /**
     * Tanggal jual yang disimpan.
     *
     * @param status    status yang akan disimpan
     * @param oldStatus status di database, null untuk item baru
     * @param given     tanggal yang diisi, 0 = tidak diisi
     */
    static long resolve(String status, String oldStatus, long given, long now) {
        if (!Models.S_SOLD.equals(status)) return 0;
        if (given > 0) return given;
        // barang yang baru saja dijual dicatat hari ini; barang yang sudah lama terjual dibiarkan tidak tercatat,
        // karena mengisinya dengan hari ini akan mengarang tanggal
        return Models.S_SOLD.equals(oldStatus) ? 0 : now;
    }

    /** True kalau tanggal jual jatuh pada hari sebelum tanggal beli. Jam diabaikan. */
    public static boolean beforePurchase(long soldAt, long acquiredAt) {
        return soldAt > 0 && acquiredAt > 0 && day(soldAt) < day(acquiredAt);
    }

    private static int day(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
    }
}
