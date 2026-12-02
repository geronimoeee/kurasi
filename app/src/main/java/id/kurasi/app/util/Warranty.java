package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Pengelompokan garansi barang yang dimiliki. */
public final class Warranty {
    private Warranty() {}

    private static final long DAY = 24L * 3600 * 1000;
    /** Garansi dianggap segera habis kalau sisanya paling banyak sekian hari. */
    public static final int SOON_DAYS = 30;

    public static final class Groups {
        /** Segera habis dan masih berlaku diurutkan dari yang paling cepat habis. */
        public final List<Item> soon = new ArrayList<>(), active = new ArrayList<>();
        /** Sudah habis, dari yang baru saja habis. */
        public final List<Item> expired = new ArrayList<>();
    }

    /** Sisa hari dibulatkan ke atas, 0 atau kurang berarti sudah habis. */
    public static long daysLeft(long until, long now) {
        return (long) Math.ceil((until - now) / (double) DAY);
    }

    public static Groups group(List<Item> items, long now) {
        Groups g = new Groups();
        for (Item it : items) {
            if (!Models.S_OWNED.equals(it.status) || it.warrantyUntil <= 0) continue;
            if (it.warrantyUntil <= now) g.expired.add(it);
            else if (daysLeft(it.warrantyUntil, now) <= SOON_DAYS) g.soon.add(it);
            else g.active.add(it);
        }
        Collections.sort(g.soon, (a, b) -> Long.compare(a.warrantyUntil, b.warrantyUntil));
        Collections.sort(g.active, (a, b) -> Long.compare(a.warrantyUntil, b.warrantyUntil));
        Collections.sort(g.expired, (a, b) -> Long.compare(b.warrantyUntil, a.warrantyUntil));
        return g;
    }
}
