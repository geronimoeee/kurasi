package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models.Item;

/** Batas isi koleksi, misalnya rak sepatu paling banyak 12 pasang: satu masuk, satu keluar. */
public final class Capacity {
    private Capacity() {}

    /** Pilihan batas di Kelola koleksi. 0 = tanpa batas. */
    public static final int[] CHOICES = {0, 5, 10, 12, 20, 30, 50, 100};

    /** Menambah [adding] barang membuat koleksi melewati batasnya. */
    public static boolean over(int count, int max, int adding) {
        return max > 0 && count + adding > max;
    }

    public static boolean full(int count, int max) {
        return max > 0 && count >= max;
    }

    public static String label(int max) {
        return max <= 0 ? "Tanpa batas" : max + " barang";
    }

    /**
     * Barang yang paling layak dilepas: yang belum pernah dicatat dipakai dulu (yang paling lama dimiliki
     * di depan), lalu yang paling lama tidak dipakai. Favorit ditaruh paling akhir.
     *
     * @param usage id barang -> {jumlah pakai, terakhir dipakai} (lihat Repo.usageSummary)
     */
    public static List<Item> leastUsed(List<Item> items, Map<Long, long[]> usage, int limit) {
        List<Item> out = new ArrayList<>(items);
        Collections.sort(out, (a, b) -> {
            if (a.favorite != b.favorite) return a.favorite ? 1 : -1;
            long la = lastUse(a, usage), lb = lastUse(b, usage);
            if (la != lb) return Long.compare(la, lb);
            return Long.compare(a.id, b.id);
        });
        return out.subList(0, Math.min(Math.max(0, limit), out.size()));
    }

    /** Waktu terakhir dipakai; yang belum pernah dipakai memakai tanggal belinya dikurangi jauh ke belakang. */
    private static long lastUse(Item it, Map<Long, long[]> usage) {
        long[] u = usage == null ? null : usage.get(it.id);
        if (u != null && u[1] > 0) return u[1];
        long since = it.acquiredAt > 0 ? it.acquiredAt : it.createdAt;
        // belum pernah dipakai selalu di depan barang yang pernah dipakai, sesama belum pernah: yang terlama dulu
        return since - 100L * 365 * 24 * 3600 * 1000;
    }
}
