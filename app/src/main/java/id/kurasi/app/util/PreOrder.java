package id.kurasi.app.util;

import java.util.TimeZone;

/** Barang yang sudah dibeli lewat pre-order tetapi belum datang: sisa bayar, pelunasan, dan perkiraan tiba. */
public final class PreOrder {
    private PreOrder() {}

    /** Pelunasan masuk daftar Perlu perhatian sejak sekian hari sebelum tenggatnya. */
    public static final int PAY_WARN_DAYS = 3;

    /** Sisa yang belum dibayar, tidak pernah negatif. */
    public static long remaining(long price, long deposit) {
        return Math.max(0, price - Math.max(0, deposit));
    }

    /** Sudah lunas: harganya dicatat dan pembayaran sudah menutupinya. */
    public static boolean paid(long price, long deposit) {
        return price > 0 && deposit >= price;
    }

    /** Uang yang sudah dibayar, dijepit ke 0 sampai harga (kalau harganya dicatat). */
    public static long clampDeposit(long price, long deposit) {
        long d = Math.max(0, deposit);
        return price > 0 ? Math.min(price, d) : d;
    }

    /**
     * Tahap pengingat pelunasan: "3" (tiga hari lagi), "0" (hari ini), "late" (sudah lewat), atau null.
     * Tiap tahap dikirim sekali.
     */
    public static String payStage(int daysLeft) {
        if (daysLeft < 0) return "late";
        if (daysLeft == 0) return "0";
        if (daysLeft <= PAY_WARN_DAYS) return "3";
        return null;
    }

    /** "lunasi hari ini", "lunasi besok", "lunasi 5 hari lagi", "pelunasan lewat 2 hari". */
    public static String payText(int daysLeft) {
        if (daysLeft < 0) return "pelunasan lewat " + -daysLeft + " hari";
        if (daysLeft == 0) return "lunasi hari ini";
        if (daysLeft == 1) return "lunasi besok";
        return "lunasi " + daysLeft + " hari lagi";
    }

    /** "tiba hari ini", "tiba sekitar 4 hari lagi", "lewat 3 hari dari perkiraan". */
    public static String arriveText(int daysLeft) {
        if (daysLeft < 0) return "lewat " + -daysLeft + " hari dari perkiraan tiba";
        if (daysLeft == 0) return "perkiraan tiba hari ini";
        if (daysLeft == 1) return "perkiraan tiba besok";
        return "perkiraan tiba " + daysLeft + " hari lagi";
    }

    public static int daysLeft(long at, long now, TimeZone tz) {
        return CareDue.daysLeft(at, now, tz);
    }
}
