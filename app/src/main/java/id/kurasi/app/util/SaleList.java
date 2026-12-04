package id.kurasi.app.util;

import java.util.List;

/** Teks katalog jual beberapa barang sekaligus, siap ditempel ke chat atau marketplace. */
public final class SaleList {
    private SaleList() {}

    /** Satu barang di katalog. [price] 0 = harga tidak ditulis ("tanya harga"). */
    public static final class Entry {
        public final String name, condition;
        public final long price;

        public Entry(String name, String condition, long price) {
            this.name = name;
            this.condition = condition;
            this.price = price;
        }
    }

    public static String text(String title, List<Entry> entries, boolean nego) {
        StringBuilder b = new StringBuilder();
        b.append(title == null || title.trim().isEmpty() ? "DIJUAL" : title.trim()).append('\n');
        long total = 0;
        boolean allPriced = true;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            b.append('\n').append(i + 1).append(". ").append(e.name);
            if (e.condition != null && !e.condition.isEmpty()) b.append(" (").append(Fmt.cap(e.condition)).append(')');
            b.append(" - ").append(e.price > 0 ? Fmt.rp(e.price) : "tanya harga");
            total += e.price;
            if (e.price <= 0) allPriced = false;
        }
        b.append('\n');
        if (allPriced && entries.size() > 1) b.append("\nTotal semua: ").append(Fmt.rp(total));
        b.append('\n').append(nego ? "Harga masih bisa nego." : "Harga pas.");
        b.append(" Minat? Kirim pesan saja.");
        return b.toString();
    }
}
