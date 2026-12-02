package id.kurasi.app.util;

import java.util.Calendar;

/** Hitungan jatuh tempo pinjaman berdasarkan hari kalender, supaya "besok" tidak bergantung pada jam. */
public final class DueDate {
    private DueDate() {}

    private static final long DAY = 24L * 3600 * 1000;

    /** Selisih hari kalender dari [from] ke [to]. Negatif kalau [to] lebih dulu. */
    public static int daysBetween(long from, long to) {
        return (int) Math.round((noon(to) - noon(from)) / (double) DAY);
    }

    /** Status pinjaman yang belum kembali. */
    public static String status(long dueAt, long now) {
        int days = daysBetween(now, dueAt);
        if (dueAt < now) return days < 0 ? "Terlambat " + (-days) + " hari" : "Lewat tempo hari ini";
        if (days <= 0) return "Jatuh tempo hari ini";
        return days == 1 ? "Jatuh tempo besok" : "Sisa " + days + " hari";
    }

    /** Status pinjaman yang sudah kembali. */
    public static String returned(long dueAt, long returnedAt) {
        int days = daysBetween(dueAt, returnedAt);
        return days > 0 ? "Terlambat " + days + " hari" : "Tepat waktu";
    }

    /** Jatuh tempo baru: seminggu setelah tempo lama, atau seminggu dari sekarang kalau sudah lewat. */
    public static long extend(long dueAt, long now) {
        return Math.max(dueAt, now) + 7 * DAY;
    }

    /** Jatuh tempo untuk tanggal yang dipilih: akhir hari itu, jadi hari ini pun belum terlambat. */
    public static long onDay(int year, int month, int day) {
        Calendar c = Calendar.getInstance();
        c.set(year, month, day, 23, 59, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long noon(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
