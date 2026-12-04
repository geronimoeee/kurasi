package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.data.Models.Care;

/** Hitungan jadwal perawatan: kapan jatuh tempo, sisa harinya, dan cara menuliskannya. */
public final class CareDue {
    private CareDue() {}

    static final long DAY = 24L * 3600 * 1000;
    /** Pilihan jarak yang ditawarkan saat membuat jadwal, dalam hari. */
    public static final int[] PRESETS = {1, 3, 7, 14, 30, 90, 180, 365};

    /** Waktu jatuh tempo berikutnya: dari perawatan terakhir, atau dari saat jadwal dibuat kalau belum pernah. */
    public static long dueAt(Care t) {
        long from = t.lastDone > 0 ? t.lastDone : t.createdAt;
        return from + Math.max(1, t.everyDays) * DAY;
    }

    /** Selisih hari kalender dari [now] ke [due]. 0 = hari ini, negatif = sudah lewat. */
    public static int daysLeft(long due, long now, TimeZone tz) {
        return (int) Math.round((startOfDay(due, tz) - startOfDay(now, tz)) / (double) DAY);
    }

    /** Sudah dirawat hari ini, jadi ketukan Sudah berikutnya tidak dihitung dua kali. */
    public static boolean doneToday(Care t, long now, TimeZone tz) {
        return t.lastDone > 0 && daysLeft(t.lastDone, now, tz) == 0;
    }

    /**
     * Berapa kali berturut-turut perawatan dilakukan tepat waktu, dihitung mundur dari yang terbaru.
     * [doneAts] urut terbaru dulu. Rangkaian putus kalau jaraknya melebihi jadwal, atau kalau sekarang sudah
     * terlambat.
     */
    public static int streak(List<Long> doneAts, int everyDays, long now, TimeZone tz) {
        if (doneAts.isEmpty()) return 0;
        int every = Math.max(1, everyDays);
        if (daysLeft(doneAts.get(0) + every * DAY, now, tz) < 0) return 0;
        int n = 1;
        for (int i = 1; i < doneAts.size(); i++) {
            if (daysLeft(doneAts.get(i - 1), doneAts.get(i), tz) > every) break;
            n++;
        }
        return n;
    }

    public static boolean isDue(Care t, long now, TimeZone tz) {
        return daysLeft(dueAt(t), now, tz) <= 0;
    }

    /** "hari ini", "besok", "3 hari lagi", "terlambat 2 hari". */
    public static String when(int daysLeft) {
        if (daysLeft == 0) return "hari ini";
        if (daysLeft == 1) return "besok";
        if (daysLeft > 1) return daysLeft + " hari lagi";
        return "terlambat " + (-daysLeft) + " hari";
    }

    /** "tiap hari", "tiap minggu", "tiap 3 bulan", "tiap 10 hari". */
    public static String every(int days) {
        switch (days) {
            case 1: return "tiap hari";
            case 7: return "tiap minggu";
            case 14: return "tiap 2 minggu";
            case 30: return "tiap bulan";
            case 90: return "tiap 3 bulan";
            case 180: return "tiap 6 bulan";
            case 365: return "tiap tahun";
            default: return "tiap " + days + " hari";
        }
    }

    /** Jadwal yang paling dekat jatuh temponya di depan. */
    public static List<Care> byDue(List<Care> tasks) {
        List<Care> out = new ArrayList<>(tasks);
        Collections.sort(out, (a, b) -> Long.compare(dueAt(a), dueAt(b)));
        return out;
    }

    /** Nama perawatan yang biasa dipakai, untuk pilihan cepat. */
    public static String[] suggestions(String collectionName) {
        String n = collectionName == null ? "" : collectionName.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("tanam") || n.contains("plant") || n.contains("bunga")) {
            return new String[]{"Siram", "Pupuk", "Ganti pot", "Bersihkan daun"};
        }
        if (n.contains("sepatu") || n.contains("sneaker")) {
            return new String[]{"Cuci", "Semir", "Ganti silica gel", "Cek sol"};
        }
        if (n.contains("kamera") || n.contains("lensa") || n.contains("camera")) {
            return new String[]{"Bersihkan lensa", "Ganti silica gel", "Servis", "Cek baterai"};
        }
        if (n.contains("buku") || n.contains("komik")) {
            return new String[]{"Bersihkan debu", "Cek jamur", "Ganti silica gel"};
        }
        return new String[]{"Bersihkan", "Cek kondisi", "Ganti silica gel", "Servis"};
    }

    private static long startOfDay(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
