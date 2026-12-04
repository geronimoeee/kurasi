package id.kurasi.app.util;

import id.kurasi.app.data.Models.Item;

/** Tabungan untuk barang wishlist: targetnya harga incaran kalau ada, kalau tidak harga sekarang. */
public final class Savings {
    private Savings() {}

    public static long goal(Item it) {
        return it.targetPrice > 0 ? it.targetPrice : Math.max(0, it.price);
    }

    /** Persen terkumpul, 0 sampai 100. */
    public static int percent(long saved, long goal) {
        if (goal <= 0) return saved > 0 ? 100 : 0;
        return (int) Math.min(100, Math.max(0, saved * 100 / goal));
    }

    /** Kekurangan tabungan, tidak pernah negatif. */
    public static long remaining(long saved, long goal) {
        return Math.max(0, goal - Math.max(0, saved));
    }
}
