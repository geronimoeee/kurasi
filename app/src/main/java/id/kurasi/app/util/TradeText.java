package id.kurasi.app.util;

import java.util.List;

import id.kurasi.app.data.Models.Item;

/** Daftar barang siap tukar beserta wishlist, sebagai teks untuk dikirim ke teman. */
public final class TradeText {
    private TradeText() {}

    /** [withValue] false berarti tanpa angka rupiah, mengikuti tombol mata. */
    public static String build(List<Item> offer, List<Item> wanted, boolean withValue) {
        StringBuilder b = new StringBuilder("Barang yang bisa aku tukar (" + offer.size() + ")");
        int n = 1;
        for (Item it : offer) {
            b.append('\n').append(n++).append(". ").append(it.name);
            if (!it.collectionName.isEmpty()) b.append(" (").append(it.collectionName).append(')');
            b.append(", ").append(it.condition.toLowerCase(java.util.Locale.ROOT));
            if (withValue && it.value > 0) b.append(", nilai sekitar ").append(Fmt.rp(it.value));
        }
        if (!wanted.isEmpty()) {
            b.append("\n\nYang lagi aku cari (").append(wanted.size()).append(')');
            n = 1;
            for (Item it : wanted) b.append('\n').append(n++).append(". ").append(it.name);
        }
        b.append("\n\nKabari kalau ada yang cocok ya.");
        return b.toString();
    }
}
