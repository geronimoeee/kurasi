package id.kurasi.app.util;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Rangkuman satu tahun koleksi, untuk gambar yang bisa dibagikan. */
public final class Recap {
    public int year, bought, sold;
    public long spend, keptValue, proceeds;
    /** Pembelian termahal tahun itu, null kalau tidak ada pembelian. */
    public Item priciest;
    /** Koleksi yang paling banyak ditambah, kosong kalau tidak ada pembelian. */
    public String busiest = "";
    public int busiestCount;
    /** Jumlah barang yang dibeli per tier, indeks mengikuti enum Rarity. */
    public final int[] tiers = new int[Rarity.values().length];

    public static Recap of(List<Item> items, int year) {
        Recap r = new Recap();
        r.year = year;
        Map<String, Integer> perCollection = new LinkedHashMap<>();
        Calendar c = Calendar.getInstance();
        for (Item it : items) {
            if (Models.S_WISHLIST.equals(it.status)) continue;
            if (Models.S_SOLD.equals(it.status) && it.soldAt > 0) {
                c.setTimeInMillis(it.soldAt);
                if (c.get(Calendar.YEAR) == year) {
                    r.sold++;
                    r.proceeds += it.soldPrice;
                }
            }
            if (it.acquiredAt <= 0) continue;
            c.setTimeInMillis(it.acquiredAt);
            if (c.get(Calendar.YEAR) != year) continue;
            r.bought++;
            r.spend += it.price;
            if (Models.S_OWNED.equals(it.status)) r.keptValue += it.value;
            if (r.priciest == null || it.price > r.priciest.price) r.priciest = it;
            r.tiers[Rarity.of(it.score).ordinal()]++;
            Integer n = perCollection.get(it.collectionName);
            perCollection.put(it.collectionName, n == null ? 1 : n + 1);
        }
        for (Map.Entry<String, Integer> e : perCollection.entrySet()) {
            if (e.getValue() > r.busiestCount) {
                r.busiest = e.getKey();
                r.busiestCount = e.getValue();
            }
        }
        return r;
    }
}
