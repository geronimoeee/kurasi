package id.kurasi.app.util;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;

/** Hal yang perlu ditindaklanjuti sekarang, ditampilkan di tombol lonceng Binder. */
public final class Attention {
    private Attention() {}

    private static final long DAY = 24L * 3600 * 1000;
    private static final int WARRANTY_DAYS = 30;
    /** Hadiah yang dicatat lebih lama dari ini tidak lagi diingatkan untuk dibalas terima kasih. */
    private static final int GIFT_DAYS = 60;
    /** Sinyal jual yang ditampilkan satu per satu; sisanya dirangkum. */
    private static final int SELL_SHOWN = 3;

    public static final String SETTINGS = "settings", BORROWED = "borrowed";

    public static final class Note {
        public final String title, detail;
        /** Item yang dibuka saat catatan diketuk; 0 berarti membuka layar [screen]. */
        public final long itemId;
        /** Layar yang dibuka kalau itemId 0: SETTINGS atau BORROWED. */
        public final String screen;

        Note(String title, String detail, long itemId) {
            this(title, detail, itemId, SETTINGS);
        }

        Note(String title, String detail, long itemId, String screen) {
            this.title = title;
            this.detail = detail;
            this.itemId = itemId;
            this.screen = screen;
        }
    }

    /**
     * Urutannya dari yang paling mendesak: pinjaman, barang teman, pelunasan dan kedatangan pre-order, masa tunggu
     * wishlist, kedaluwarsa, garansi, harga wishlist,
     * sinyal jual, hadiah yang belum dibalas, lalu cadangan.
     */
    public static List<Note> list(Context c) {
        Repo repo = Repo.get(c);
        long now = System.currentTimeMillis();
        List<Note> out = new ArrayList<>();

        for (Loan l : repo.loansDueBefore(now + DAY)) {
            out.add(new Note(l.dueAt < now ? "Pinjaman terlambat" : "Jatuh tempo besok",
                    l.itemName + " dipinjam " + l.borrower + ", tempo " + Fmt.date(l.dueAt), l.itemId));
        }
        for (Models.Borrowed b : repo.borrowedDueBefore(now + DAY)) {
            out.add(new Note(b.dueAt < now ? "Barang teman terlambat dikembalikan" : "Kembalikan besok",
                    b.name + (b.owner.isEmpty() ? "" : " milik " + b.owner) + ", tempo " + Fmt.date(b.dueAt), 0, BORROWED));
        }
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        boolean hidden = Prefs.hideValue(c);
        for (Item it : repo.payDueBefore(now + (PreOrder.PAY_WARN_DAYS + 1) * DAY)) {
            int left = PreOrder.daysLeft(it.payDue, now, tz);
            if (left > PreOrder.PAY_WARN_DAYS) continue;
            String rest = it.price > 0 ? ", sisa " + (hidden ? "Rp ••••" : Fmt.rp(PreOrder.remaining(it.price, it.deposit))) : "";
            out.add(new Note(left < 0 ? "Pelunasan terlambat" : "Pelunasan pre-order",
                    it.name + ", " + PreOrder.payText(left) + rest, it.id));
        }
        for (Item it : repo.arrivalsBefore(now + DAY)) {
            int left = PreOrder.daysLeft(it.arriveEta, now, tz);
            if (left > 0) continue;
            out.add(new Note("Pesanan sudah datang?", it.name + ", " + PreOrder.arriveText(left), it.id));
        }
        for (Item it : repo.waitOverBefore(now + DAY)) {
            if (!WishWait.done(it.waitUntil, now, tz)) continue;
            out.add(new Note("Masa tunggu selesai", "Masih mau " + it.name + "?", it.id));
        }
        for (Item it : repo.expiringBefore(now + Expiry.WARN_DAYS * DAY)) {
            int left = Expiry.daysLeft(it.expiresAt, now, tz);
            out.add(new Note(left < 0 ? "Sudah kedaluwarsa" : "Hampir kedaluwarsa",
                    it.name + ", " + Expiry.text(left), it.id));
        }
        // hanya barang yang relevan yang dibaca, karena daftar ini dihitung ulang setiap Binder tampil
        for (Item it : repo.warrantyEndingBetween(now, now + WARRANTY_DAYS * DAY)) {
            long days = (long) Math.ceil((it.warrantyUntil - now) / (double) DAY);
            out.add(new Note("Garansi hampir habis", it.name + ", sisa " + days + " hari", it.id));
        }
        for (Item it : repo.wishlistAtTarget()) {
            String price = Prefs.hideValue(c) ? "Rp ••••" : Fmt.rp(it.price);
            out.add(new Note("Harga sudah di bawah target", it.name + ", sekarang " + price, it.id));
        }
        int threshold = Prefs.sellSignal(c);
        List<Item> rising = repo.sellSignals(threshold);
        for (int i = 0; i < Math.min(SELL_SHOWN, rising.size()); i++) {
            Item it = rising.get(i);
            int pct = SellSignal.gainPct(it.price, it.value);
            out.add(new Note("Nilai naik " + pct + "%", it.name + (Prefs.hideValue(c) ? ""
                    : ", beli " + Fmt.jt(it.price) + ", sekarang " + Fmt.jt(it.value)) + ". Saatnya dijual?", it.id));
        }
        if (rising.size() > SELL_SHOWN) {
            out.add(new Note("Nilai naik", (rising.size() - SELL_SHOWN) + " barang lain juga naik " + threshold
                    + "% atau lebih. Atur ambangnya di Pengaturan.", 0));
        }
        for (Item it : repo.giftsToThank(now - GIFT_DAYS * DAY)) {
            out.add(new Note("Belum bilang terima kasih", it.name + " dari " + it.giftFrom, it.id));
        }
        if (BackupReminder.isDue(now, Prefs.lastBackup(c), 0, repo.firstItemAt())) {
            out.add(new Note("Waktunya mencadangkan data", "Koleksimu hanya tersimpan di HP ini", 0));
        }
        return out;
    }
}
