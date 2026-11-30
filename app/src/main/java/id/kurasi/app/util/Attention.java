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

    public static final class Note {
        public final String title, detail;
        /** Item yang dibuka saat catatan diketuk; 0 berarti membuka Pengaturan. */
        public final long itemId;

        Note(String title, String detail, long itemId) {
            this.title = title;
            this.detail = detail;
            this.itemId = itemId;
        }
    }

    /** Urutannya dari yang paling mendesak: pinjaman, garansi, harga wishlist, lalu cadangan. */
    public static List<Note> list(Context c) {
        Repo repo = Repo.get(c);
        long now = System.currentTimeMillis();
        List<Note> out = new ArrayList<>();

        for (Loan l : repo.loansDueBefore(now + DAY)) {
            out.add(new Note(l.dueAt < now ? "Pinjaman terlambat" : "Jatuh tempo besok",
                    l.itemName + " dipinjam " + l.borrower + ", tempo " + Fmt.date(l.dueAt), l.itemId));
        }
        List<Item> items = repo.items(0, null, null);
        for (Item it : items) {
            long days = (long) Math.ceil((it.warrantyUntil - now) / (double) DAY);
            if (Models.S_OWNED.equals(it.status) && it.warrantyUntil > now && days <= 30) {
                out.add(new Note("Garansi hampir habis", it.name + ", sisa " + days + " hari", it.id));
            }
        }
        for (Item it : items) {
            if (Models.S_WISHLIST.equals(it.status) && it.targetPrice > 0 && it.price > 0 && it.price <= it.targetPrice) {
                String price = Prefs.hideValue(c) ? "Rp ••••" : Fmt.rp(it.price);
                out.add(new Note("Harga sudah di bawah target", it.name + ", sekarang " + price, it.id));
            }
        }
        if (BackupReminder.isDue(now, Prefs.lastBackup(c), 0, repo.firstItemAt())) {
            out.add(new Note("Waktunya mencadangkan data", "Koleksimu hanya tersimpan di HP ini", 0));
        }
        return out;
    }
}
