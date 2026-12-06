package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;

/**
 * Kejadian koleksi dalam satu bulan: beli, jual, tukar, tempo pinjam, garansi habis, kedaluwarsa, barang teman
 * yang harus dikembalikan, pelunasan dan perkiraan tiba pre-order, dan jadwal rawat.
 */
public final class CalendarEvents {
    private CalendarEvents() {}

    public enum Kind { BUY, SELL, TRADE, LOAN_DUE, WARRANTY, CARE, EXPIRY, BORROW_DUE, PAY_DUE, ARRIVE }

    public static final class Event {
        public final long at;
        public final Kind kind;
        public final String title;
        public final long itemId;

        Event(long at, Kind kind, String title, long itemId) {
            this.at = at;
            this.kind = kind;
            this.title = title;
            this.itemId = itemId;
        }
    }

    /** Batas jumlah jadwal rawat per tugas dalam sebulan, supaya jadwal harian tidak membanjiri daftar. */
    static final int MAX_CARE_PER_TASK = 31;

    /** Awal bulan [month0] (0 = Januari) pada [tz]. */
    public static long monthStart(int year, int month0, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(year, month0, 1, 0, 0, 0);
        return c.getTimeInMillis();
    }

    /** Hari ke berapa dalam bulan untuk waktu [at]. */
    public static int dayOfMonth(long at, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(at);
        return c.get(Calendar.DAY_OF_MONTH);
    }

    /** Semua kejadian di bulan itu, urut waktu. [loans] hanya yang masih dipinjam. */
    public static List<Event> forMonth(int year, int month0, List<Item> items, List<Loan> loans, List<Care> cares,
                                       TimeZone tz) {
        return forMonth(year, month0, items, loans, cares, new ArrayList<>(), tz);
    }

    /** Sama seperti di atas, ditambah barang teman yang belum dikembalikan. */
    public static List<Event> forMonth(int year, int month0, List<Item> items, List<Loan> loans, List<Care> cares,
                                       List<Models.Borrowed> borrowed, TimeZone tz) {
        long from = monthStart(year, month0, tz);
        long to = month0 == 11 ? monthStart(year + 1, 0, tz) : monthStart(year, month0 + 1, tz);
        List<Event> out = new ArrayList<>();
        for (Item it : items) {
            if (Models.S_WISHLIST.equals(it.status)) continue;
            add(out, from, to, it.acquiredAt, Kind.BUY, it.name, it.id);
            if (Models.S_SOLD.equals(it.status)) {
                add(out, from, to, it.soldAt, it.traded() ? Kind.TRADE : Kind.SELL, it.name, it.id);
            } else {
                add(out, from, to, it.warrantyUntil, Kind.WARRANTY, it.name, it.id);
                add(out, from, to, it.expiresAt, Kind.EXPIRY, it.name, it.id);
                if (it.onOrder) {
                    if (!PreOrder.paid(it.price, it.deposit)) add(out, from, to, it.payDue, Kind.PAY_DUE, it.name, it.id);
                    add(out, from, to, it.arriveEta, Kind.ARRIVE, it.name, it.id);
                }
            }
        }
        for (Loan l : loans) {
            if (l.returnedAt > 0) continue;
            add(out, from, to, l.dueAt, Kind.LOAN_DUE, l.itemName + " · " + l.borrower, l.itemId);
        }
        for (Models.Borrowed b : borrowed) {
            if (b.returnedAt > 0) continue;
            add(out, from, to, b.dueAt, Kind.BORROW_DUE, b.name + (b.owner.isEmpty() ? "" : " · " + b.owner), 0);
        }
        for (Care t : cares) {
            long every = Math.max(1, t.everyDays) * CareDue.DAY;
            long at = CareDue.dueAt(t);
            if (at < from) at += ((from - at + every - 1) / every) * every;
            for (int n = 0; at < to && n < MAX_CARE_PER_TASK; n++, at += every) {
                add(out, from, to, at, Kind.CARE, t.name + " " + t.itemName, t.itemId);
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(a.at, b.at));
        return out;
    }

    private static void add(List<Event> out, long from, long to, long at, Kind kind, String title, long itemId) {
        if (at > 0 && at >= from && at < to) out.add(new Event(at, kind, title, itemId));
    }

    /** "Beli", "Jual", dan seterusnya untuk label kecil di daftar. */
    public static String label(Kind k) {
        switch (k) {
            case BUY: return "Beli";
            case SELL: return "Jual";
            case TRADE: return "Tukar";
            case LOAN_DUE: return "Tempo pinjam";
            case WARRANTY: return "Garansi habis";
            case EXPIRY: return "Kedaluwarsa";
            case BORROW_DUE: return "Kembalikan";
            case PAY_DUE: return "Pelunasan";
            case ARRIVE: return "Perkiraan tiba";
            default: return "Rawat";
        }
    }
}
