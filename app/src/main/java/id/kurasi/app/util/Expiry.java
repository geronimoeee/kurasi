package id.kurasi.app.util;

import java.util.TimeZone;

/** Tanggal kedaluwarsa barang habis pakai: roll film, baterai, pupuk, tinta, dan sejenisnya. */
public final class Expiry {
    private Expiry() {}

    /** Masuk daftar Perlu perhatian sejak sekian hari sebelum kedaluwarsa. */
    public static final int WARN_DAYS = 14;

    /** Sisa hari sampai kedaluwarsa menurut tanggal kalender; negatif kalau sudah lewat. */
    public static int daysLeft(long expiresAt, long now, TimeZone tz) {
        return CareDue.daysLeft(expiresAt, now, tz);
    }

    /** "kedaluwarsa hari ini", "3 hari lagi", "sudah lewat 2 hari". */
    public static String text(int daysLeft) {
        if (daysLeft == 0) return "kedaluwarsa hari ini";
        if (daysLeft < 0) return "sudah lewat " + -daysLeft + " hari";
        if (daysLeft == 1) return "besok";
        return daysLeft + " hari lagi";
    }

    /**
     * Tahap pengingat: "30" (sebulan lagi), "7" (seminggu lagi), "0" (hari ini atau sudah lewat), atau null.
     * Tiap tahap dikirim sekali, jadi pengingat tidak berulang tiap hari.
     */
    public static String stage(int daysLeft) {
        if (daysLeft <= 0) return "0";
        if (daysLeft <= 7) return "7";
        if (daysLeft <= 30) return "30";
        return null;
    }
}
