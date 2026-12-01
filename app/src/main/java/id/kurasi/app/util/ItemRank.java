package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import id.kurasi.app.data.Models.Item;

/** Daftar barang teratas untuk Statistik. */
public final class ItemRank {
    private ItemRank() {}

    /** Paling banyak [n] barang dengan nilai sekarang tertinggi. Barang tanpa nilai tidak ikut. */
    public static List<Item> mostValuable(List<Item> items, int n) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) if (it.value > 0) out.add(it);
        return top(out, n, (a, b) -> Long.compare(b.value, a.value));
    }

    /** Paling banyak [n] barang dengan kenaikan rupiah terbesar dari harga belinya. Yang tidak naik tidak ikut. */
    public static List<Item> biggestGain(List<Item> items, int n) {
        List<Item> out = new ArrayList<>();
        // tanpa harga beli tidak ada pembanding
        for (Item it : items) if (it.price > 0 && it.value > it.price) out.add(it);
        return top(out, n, (a, b) -> Long.compare(b.value - b.price, a.value - a.price));
    }

    private static List<Item> top(List<Item> list, int n, Comparator<Item> order) {
        Collections.sort(list, order);
        return list.size() <= n ? list : new ArrayList<>(list.subList(0, n));
    }
}
