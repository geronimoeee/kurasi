package id.kurasi.app.util;

import java.util.TimeZone;

/** Masa tunggu wishlist: barang incaran ditahan dulu beberapa hari, supaya tidak dibeli karena terbawa suasana. */
public final class WishWait {
    private WishWait() {}

    private static final long DAY = 24L * 3600 * 1000;
    /** Pilihan masa tunggu dalam hari. 0 = tanpa masa tunggu. */
    public static final int[] CHOICES = {0, 7, 14, 30};

    /** Tanggal selesai menunggu kalau mulai [now] selama [days] hari; 0 kalau tanpa masa tunggu. */
    public static long until(long now, int days) {
        return days <= 0 ? 0 : now + days * DAY;
    }

    /** Masih dalam masa tunggu. */
    public static boolean waiting(long waitUntil, long now, TimeZone tz) {
        return waitUntil > 0 && CareDue.daysLeft(waitUntil, now, tz) > 0;
    }

    /** Masa tunggu sudah selesai dan belum diputuskan. */
    public static boolean done(long waitUntil, long now, TimeZone tz) {
        return waitUntil > 0 && CareDue.daysLeft(waitUntil, now, tz) <= 0;
    }

    /** "tunggu 5 hari lagi", "tunggu sampai besok", "masa tunggu selesai". */
    public static String text(long waitUntil, long now, TimeZone tz) {
        if (waitUntil <= 0) return "";
        int left = CareDue.daysLeft(waitUntil, now, tz);
        if (left <= 0) return "masa tunggu selesai";
        if (left == 1) return "tunggu sampai besok";
        return "tunggu " + left + " hari lagi";
    }

    public static String label(int days) {
        return days <= 0 ? "Tanpa tunggu" : days == 7 ? "1 minggu" : days == 14 ? "2 minggu"
                : days == 30 ? "1 bulan" : days + " hari";
    }
}
