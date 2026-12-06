package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Ringkasan penjualan dan belanja per toko. */
public final class Sales {
    private Sales() {}

    public static final class Summary {
        /** Barang terjual: yang bertanggal dari yang terbaru, lalu yang tanggalnya tidak tercatat. */
        public final List<Item> sold = new ArrayList<>();
        /** Hasil dan untung rugi hanya dari barang yang harga jualnya dicatat. */
        public long proceeds, profit;
        public int priced;
        /** Barang yang dilepas dengan cara ditukar; ikut daftar, tapi tidak dihitung untung ruginya. */
        public int traded;
        /** Untung rugi per bulan, indeks terakhir = bulan ini. */
        public final long[] monthly;

        Summary(int months) {
            monthly = new long[months];
        }
    }

    public static Summary summary(List<Item> items, int months, long now) {
        return summary(items, null, months, now);
    }

    /** Seperti summary(items, months, now), tetapi untung rugi ikut dikurangi biaya perawatan tiap barang. */
    public static Summary summary(List<Item> items, Map<Long, Long> costs, int months, long now) {
        Summary s = new Summary(months);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        int thisMonth = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
        for (Item it : items) {
            if (!Models.S_SOLD.equals(it.status)) continue;
            s.sold.add(it);
            if (it.traded()) {
                s.traded++;
                continue;
            }
            if (it.soldPrice <= 0) continue;
            s.priced++;
            s.proceeds += it.soldPrice;
            long gain = Costs.profit(it.soldPrice, it.price, Costs.of(costs, it.id));
            s.profit += gain;
            if (it.soldAt <= 0) continue;
            c.setTimeInMillis(it.soldAt);
            int index = months - 1 - (thisMonth - (c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)));
            if (index >= 0 && index < months) s.monthly[index] += gain;
        }
        Collections.sort(s.sold, (a, b) -> Long.compare(b.soldAt, a.soldAt));
        return s;
    }

    public static final class Store {
        public String name = "";
        public int count;
        public long spend;
    }

    /** Belanja per toko, terbesar dulu. Nama yang hanya beda huruf besar kecil digabung. */
    public static List<Store> stores(List<Item> items) {
        Map<String, Store> byName = new LinkedHashMap<>();
        for (Item it : items) {
            String name = it.store.trim();
            if (Models.S_WISHLIST.equals(it.status) || name.isEmpty()) continue;
            String key = name.toLowerCase(Locale.ROOT);
            Store s = byName.get(key);
            if (s == null) {
                s = new Store();
                s.name = name;
                byName.put(key, s);
            }
            s.count++;
            s.spend += it.price;
        }
        List<Store> out = new ArrayList<>(byName.values());
        Collections.sort(out, (a, b) -> Long.compare(b.spend, a.spend));
        return out;
    }
}
