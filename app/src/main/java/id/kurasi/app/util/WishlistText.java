package id.kurasi.app.util;

import java.util.List;

import id.kurasi.app.data.Models.Item;

/** Wishlist sebagai teks biasa untuk dikirim lewat aplikasi pesan. */
public final class WishlistText {
    private WishlistText() {}

    /** [withMoney] false berarti hanya nama barang, mengikuti tombol mata. */
    public static String build(List<Item> items, boolean withMoney) {
        StringBuilder b = new StringBuilder("Wishlist koleksiku (" + items.size() + " barang)");
        int n = 1;
        for (Item it : items) {
            b.append('\n').append(n++).append(". ").append(it.name);
            if (!withMoney) continue;
            if (it.price > 0) b.append(", sekarang ").append(Fmt.rp(it.price));
            if (it.targetPrice > 0) b.append(", target ").append(Fmt.rp(it.targetPrice));
        }
        return b.toString();
    }
}
