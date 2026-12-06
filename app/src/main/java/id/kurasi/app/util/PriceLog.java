package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import id.kurasi.app.data.Models.PricePoint;

/** Riwayat harga barang incaran: harga terendah, arah perubahan, dan data untuk grafik. */
public final class PriceLog {
    private PriceLog() {}

    /** Harga terendah yang pernah dicatat; kalau sama, yang terbaru. Null kalau kosong. */
    public static PricePoint lowest(List<PricePoint> log) {
        PricePoint best = null;
        if (log == null) return null;
        for (PricePoint p : log) {
            if (best == null || p.price < best.price || (p.price == best.price && p.at >= best.at)) best = p;
        }
        return best;
    }

    public static PricePoint latest(List<PricePoint> log) {
        return log == null || log.isEmpty() ? null : log.get(log.size() - 1);
    }

    /** Selisih harga terbaru dengan sebelumnya: negatif turun, positif naik, 0 kalau sama atau baru satu catatan. */
    public static long lastChange(List<PricePoint> log) {
        if (log == null || log.size() < 2) return 0;
        return log.get(log.size() - 1).price - log.get(log.size() - 2).price;
    }

    /** Persen perubahan dari harga pertama ke terbaru, dibulatkan; 0 kalau datanya kurang. */
    public static int percentSinceFirst(List<PricePoint> log) {
        if (log == null || log.size() < 2 || log.get(0).price <= 0) return 0;
        return (int) Math.round((log.get(log.size() - 1).price - log.get(0).price) * 100.0 / log.get(0).price);
    }

    /** Titik grafik. Garis putus-putus mengikuti [target] kalau ada, kalau tidak mengikuti harganya sendiri. */
    public static List<Analytics.Point> chart(List<PricePoint> log, long target) {
        List<Analytics.Point> out = new ArrayList<>();
        if (log == null) return out;
        for (PricePoint p : log) out.add(new Analytics.Point(p.at, p.price, target > 0 ? target : p.price, 1));
        return out;
    }

    /** Nama toko yang pernah dipakai, yang terbaru dulu, tanpa dobel (huruf besar kecil diabaikan), paling banyak [max]. */
    public static List<String> stores(List<PricePoint> log, String current, int max) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        List<String> names = new ArrayList<>();
        if (current != null) names.add(current);
        if (log != null) for (int i = log.size() - 1; i >= 0; i--) names.add(log.get(i).store);
        for (String n : names) {
            String t = n == null ? "" : n.trim();
            if (t.isEmpty() || !seen.add(t.toLowerCase(Locale.ROOT)) || out.size() >= max) continue;
            out.add(t);
        }
        return out;
    }

    public static boolean atOrBelowTarget(long price, long target) {
        return target > 0 && price > 0 && price <= target;
    }
}
