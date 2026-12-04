package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Models.ValueRecord;

/** Perjalanan satu barang: dibeli, dinilai, dipinjam, kembali, garansi, dan dijual. */
public final class Timeline {
    private Timeline() {}

    public enum Kind { ACQUIRED, VALUE, LOAN, RETURN, WARRANTY, SOLD, TRADE }

    public static final class Event {
        public final long at;
        public final Kind kind;
        /** Nama peminjam untuk LOAN dan RETURN. */
        public final String who;
        /** Harga beli, nilai baru, atau harga jual. 0 kalau tidak ada angkanya. */
        public final long amount;

        Event(long at, Kind kind, String who, long amount) {
            this.at = at;
            this.kind = kind;
            this.who = who;
            this.amount = amount;
        }
    }

    /** [values] urut dari yang terlama. Hasilnya urut dari yang terbaru. */
    public static List<Event> of(Item it, List<ValueRecord> values, List<Loan> loans, long now) {
        List<Event> out = new ArrayList<>();
        if (Models.S_WISHLIST.equals(it.status)) return out;
        if (it.acquiredAt > 0) out.add(new Event(it.acquiredAt, Kind.ACQUIRED, "", it.price));
        // catatan pertama adalah nilai saat dibeli, jadi hanya perubahan sesudahnya yang ditampilkan
        for (int i = 1; i < values.size(); i++) {
            out.add(new Event(values.get(i).at, Kind.VALUE, "", values.get(i).value));
        }
        for (Loan l : loans) {
            out.add(new Event(l.loanedAt, Kind.LOAN, l.borrower, 0));
            if (l.returnedAt > 0) out.add(new Event(l.returnedAt, Kind.RETURN, l.borrower, 0));
        }
        if (it.warrantyUntil > 0 && it.warrantyUntil <= now) {
            out.add(new Event(it.warrantyUntil, Kind.WARRANTY, "", 0));
        }
        if (Models.S_SOLD.equals(it.status) && it.soldAt > 0 && it.traded()) {
            // who berisi barang pengganti, lalu nama teman tukar kalau dicatat
            out.add(new Event(it.soldAt, Kind.TRADE, it.tradeWith + (it.tradeFrom.isEmpty() ? "" : " dari " + it.tradeFrom), 0));
        } else if (Models.S_SOLD.equals(it.status) && it.soldAt > 0) {
            out.add(new Event(it.soldAt, Kind.SOLD, "", it.soldPrice));
        }
        // pada waktu yang sama, yang secara urutan terjadi belakangan tampil di atas
        Collections.sort(out, (a, b) -> a.at != b.at ? Long.compare(b.at, a.at)
                : Integer.compare(b.kind.ordinal(), a.kind.ordinal()));
        return out;
    }
}
