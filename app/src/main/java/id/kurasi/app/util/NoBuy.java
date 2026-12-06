package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/**
 * Tantangan tidak belanja: berapa hari sejak terakhir membeli barang, dan rekor terpanjangnya. Dihitung dari
 * tanggal beli barang yang sudah ada, jadi tidak perlu dicatat terpisah dan ikut benar setelah data dipulihkan.
 */
public final class NoBuy {
    private NoBuy() {}

    /** Pilihan target dalam hari. 0 = tantangan mati. */
    public static final int[] CHOICES = {0, 7, 14, 30, 60, 90};

    /**
     * {hari sejak belanja terakhir, rekor terpanjang}. Hari ini membeli berarti 0. {-1, 0} kalau belum ada
     * catatan belanja. Tanggal beli di masa depan diabaikan.
     */
    public static int[] streak(List<Long> purchases, long now, TimeZone tz) {
        List<Long> past = new ArrayList<>();
        for (Long at : purchases) if (at != null && at > 0 && at <= now) past.add(at);
        if (past.isEmpty()) return new int[]{-1, 0};
        Collections.sort(past);
        int best = 0;
        for (int i = 1; i < past.size(); i++) {
            best = Math.max(best, CareDue.daysLeft(past.get(i), past.get(i - 1), tz));
        }
        int current = Math.max(0, CareDue.daysLeft(now, past.get(past.size() - 1), tz));
        return new int[]{current, Math.max(best, current)};
    }

    /** Persen menuju target, 0 sampai 100. */
    public static int progress(int current, int target) {
        if (target <= 0 || current <= 0) return 0;
        return (int) Math.min(100, current * 100L / target);
    }

    public static String label(int target) {
        return target <= 0 ? "Mati" : target + " hari";
    }

    /** "Belanja hari ini", "1 hari tanpa belanja", "12 hari tanpa belanja". */
    public static String text(int current) {
        if (current < 0) return "Belum ada catatan belanja";
        if (current == 0) return "Belanja hari ini";
        return current + " hari tanpa belanja";
    }
}
