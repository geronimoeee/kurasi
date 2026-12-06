package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.ValueRecord;

/**
 * Hitungan halaman Analitik. Semuanya logika murni dari item dan riwayat nilainya, jadi bisa diuji tanpa emulator.
 *
 * Garis waktu mencakup barang yang masih dimiliki dan barang terjual yang tanggal jualnya tercatat (lihat
 * tracked). Barang terjual dihitung sampai hari dijual; yang tanggalnya tidak tercatat tidak bisa ditempatkan.
 */
public final class Analytics {
    private Analytics() {}

    public static final int RANGE_3_MONTHS = 0, RANGE_6_MONTHS = 1, RANGE_YEAR = 2, RANGE_ALL = 3;
    private static final long DAY = 24L * 3600 * 1000;

    /** Satu titik grafik. */
    public static final class Point {
        public final long at, value, cost;
        public final int count;

        public Point(long at, long value, long cost, int count) {
            this.at = at;
            this.value = value;
            this.cost = cost;
            this.count = count;
        }
    }

    /** Perubahan nilai satu barang selama periode. */
    public static final class Move {
        public final Item item;
        /** Nilai di awal periode, atau nilai pertamanya kalau barang baru masuk di tengah periode. */
        public final long from;
        public final long to;
        public final boolean isNew;

        Move(Item item, long from, long to, boolean isNew) {
            this.item = item;
            this.from = from;
            this.to = to;
            this.isNew = isNew;
        }

        public long change() {
            return to - from;
        }

        /** Perubahan dalam persen dari nilai awal, 0 kalau nilai awalnya nol. */
        public int percent() {
            return from <= 0 ? 0 : Math.round(change() * 100f / from);
        }
    }

    /** Ringkasan periode. Selalu berlaku: endValue = startValue + fromNewItems + fromValueChange - soldValue. */
    public static final class Period {
        public long startValue, endValue, fromNewItems, fromValueChange;
        public int newItems;
        /** Nilai yang keluar dari koleksi karena dijual, memakai nilai barang saat dijual. */
        public long soldValue;
        public int soldItems;
        /** Yang naik, dari kenaikan terbesar. */
        public final List<Move> up = new ArrayList<>();
        /** Yang turun, dari penurunan terdalam. */
        public final List<Move> down = new ArrayList<>();
    }

    /** Pembelian (termasuk barang yang sesudahnya terjual) dan penjualan dalam satu tahun. */
    public static final class Year {
        public int year, count;
        /** Barang yang dijual pada tahun ini, hasil penjualannya, dan untung ruginya (yang harga jualnya dicatat). */
        public int soldCount;
        public long proceeds, profit;
        public long spend;
        /** Nilai sekarang dari pembelian tahun itu yang masih dimiliki. */
        public long keptValue;
        public Item priciest;
    }

    /** Bagian satu koleksi dari nilai seluruhnya. */
    public static final class Share {
        public String name = "";
        public int color;
        public long value;
        public int percent;
    }

    /** Barang yang bisa ditempatkan di garis waktu: dimiliki, atau terjual dengan tanggal jual tercatat. */
    public static List<Item> tracked(List<Item> items) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) {
            if (Models.S_OWNED.equals(it.status) || Models.S_SOLD.equals(it.status) && it.soldAt > 0) out.add(it);
        }
        return out;
    }

    private static boolean isSold(Item it) {
        return Models.S_SOLD.equals(it.status);
    }

    /** Sejak kapan barang dihitung dimiliki. Tidak pernah melewati [now]. */
    static long ownedSince(Item it, List<ValueRecord> history, long now) {
        long since = it.acquiredAt > 0 ? it.acquiredAt
                : history != null && !history.isEmpty() ? history.get(0).at : it.createdAt;
        // pemilih tanggal menyimpan jam 12 siang, yang bisa sedikit di depan jam sekarang
        return Math.min(since, now);
    }

    /** Nilai barang pada waktu [t]. [history] urut dari yang terlama. 0 kalau saat itu belum dimiliki. */
    static long valueAt(Item it, List<ValueRecord> history, long t, long now) {
        if (t >= now) return it.value;
        if (t < ownedSince(it, history, now)) return 0;
        if (history == null || history.isEmpty()) return it.value;
        long value = history.get(0).value;
        for (ValueRecord r : history) {
            if (r.at > t) break;
            value = r.value;
        }
        return value;
    }

    /** Awal periode. Untuk RANGE_ALL dimulai dari barang yang paling lama dimiliki. */
    public static long rangeStart(int range, List<Item> items, Map<Long, List<ValueRecord>> history, long now) {
        if (range == RANGE_ALL) {
            long first = now;
            for (Item it : items) first = Math.min(first, ownedSince(it, history.get(it.id), now));
            // paling pendek sebulan supaya grafiknya tetap berbentuk
            return Math.min(first, now - 30 * DAY);
        }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.MONTH, range == RANGE_3_MONTHS ? -3 : range == RANGE_6_MONTHS ? -6 : -12);
        return c.getTimeInMillis();
    }

    /** [points] titik berjarak sama dari [from] sampai [now]. */
    public static List<Point> series(List<Item> items, Map<Long, List<ValueRecord>> history,
                                     long from, long now, int points) {
        List<Point> out = new ArrayList<>();
        for (int i = 0; i < points; i++) {
            long t = i == points - 1 ? now : from + (now - from) * i / (points - 1);
            long value = 0, cost = 0;
            int count = 0;
            for (Item it : items) {
                List<ValueRecord> h = history.get(it.id);
                if (t < ownedSince(it, h, now) || isSold(it) && t >= Math.min(it.soldAt, now)) continue;
                value += valueAt(it, h, t, now);
                cost += it.price;
                count++;
            }
            out.add(new Point(t, value, cost, count));
        }
        return out;
    }

    public static Period period(List<Item> items, Map<Long, List<ValueRecord>> history,
                                long from, long now, int top) {
        Period p = new Period();
        for (Item it : items) {
            // sudah keluar sebelum periodenya mulai
            if (isSold(it) && it.soldAt <= from) continue;
            List<ValueRecord> h = history.get(it.id);
            long since = ownedSince(it, h, now);
            boolean isNew = since > from;
            long base = valueAt(it, h, isNew ? since : from, now);
            // barang yang masuk tepat sekarang: nilai awalnya catatan pertama, bukan nilai sekarang
            if (isNew && since >= now && h != null && !h.isEmpty()) base = h.get(0).value;
            if (isNew) {
                p.fromNewItems += base;
                p.newItems++;
            } else {
                p.startValue += base;
            }
            p.fromValueChange += it.value - base;
            if (isSold(it)) {
                p.soldValue += it.value;
                p.soldItems++;
                continue;
            }
            p.endValue += it.value;
            Move m = new Move(it, base, it.value, isNew);
            if (m.change() > 0) p.up.add(m);
            else if (m.change() < 0) p.down.add(m);
        }
        Collections.sort(p.up, (a, b) -> Long.compare(b.change(), a.change()));
        Collections.sort(p.down, (a, b) -> Long.compare(a.change(), b.change()));
        trim(p.up, top);
        trim(p.down, top);
        return p;
    }

    private static void trim(List<?> list, int size) {
        while (list.size() > size) list.remove(list.size() - 1);
    }

    /** Ringkasan per tahun beli, terbaru dulu. [items] boleh berisi wishlist; itu dilewati. */
    public static List<Year> years(List<Item> items) {
        return years(items, null);
    }

    /** Seperti years(items), tetapi untung penjualan ikut dikurangi biaya perawatan tiap barang. */
    public static List<Year> years(List<Item> items, Map<Long, Long> costs) {
        Map<Integer, Year> byYear = new java.util.TreeMap<>(Collections.reverseOrder());
        Calendar c = Calendar.getInstance();
        for (Item it : items) {
            if (Models.S_WISHLIST.equals(it.status)) continue;
            if (isSold(it) && it.soldAt > 0) {
                c.setTimeInMillis(it.soldAt);
                Year sale = yearOf(byYear, c.get(Calendar.YEAR));
                sale.soldCount++;
                if (it.soldPrice > 0) {
                    sale.proceeds += it.soldPrice;
                    sale.profit += Costs.profit(it.soldPrice, it.price, Costs.of(costs, it.id));
                }
            }
            if (it.acquiredAt <= 0) continue;
            c.setTimeInMillis(it.acquiredAt);
            Year y = yearOf(byYear, c.get(Calendar.YEAR));
            y.count++;
            y.spend += it.price;
            if (Models.S_OWNED.equals(it.status)) y.keptValue += it.value;
            if (y.priciest == null || it.price > y.priciest.price) y.priciest = it;
        }
        return new ArrayList<>(byYear.values());
    }

    private static Year yearOf(Map<Integer, Year> byYear, int year) {
        Year y = byYear.get(year);
        if (y == null) {
            y = new Year();
            y.year = year;
            byYear.put(year, y);
        }
        return y;
    }

    /** Bagian tiap koleksi dari nilai barang yang dimiliki, terbesar dulu. Koleksi bernilai nol tidak ikut. */
    public static List<Share> shares(List<Item> owned) {
        Map<Long, Share> byCollection = new LinkedHashMap<>();
        long total = 0;
        for (Item it : owned) {
            if (it.value <= 0) continue;
            Share s = byCollection.get(it.collectionId);
            if (s == null) {
                s = new Share();
                s.name = it.collectionName;
                s.color = it.collectionColor;
                byCollection.put(it.collectionId, s);
            }
            s.value += it.value;
            total += it.value;
        }
        List<Share> out = new ArrayList<>(byCollection.values());
        for (Share s : out) s.percent = Math.round(s.value * 100f / total);
        Collections.sort(out, (a, b) -> Long.compare(b.value, a.value));
        return out;
    }

    /** Persen nilai yang dipegang [n] barang termahal, 0 kalau belum ada nilai. */
    public static int concentration(List<Item> owned, int n) {
        long total = 0, top = 0;
        for (Item it : owned) total += Math.max(0, it.value);
        for (Item it : ItemRank.mostValuable(owned, n)) top += it.value;
        return total <= 0 ? 0 : Math.round(top * 100f / total);
    }
}
