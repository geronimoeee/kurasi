package id.kurasi.app.util;

import java.util.List;

/** Teks iklan jual siap tempel ke marketplace atau grup jual beli. */
public final class SaleAd {
    private SaleAd() {}

    private static final long DAY = 24L * 3600 * 1000;

    public static final class Input {
        public String name = "";
        public String condition = "";
        /** Kelengkapan dalam bentuk tersimpan, lihat {@link Extras}. */
        public String extras = "";
        public long acquiredAt;
        /** Isian detail koleksi: {label, nilai}. Yang kosong dilewati. */
        public List<String[]> details;
        public String note = "";
        /** 0 = harga tidak dicantumkan. */
        public long price;
        public boolean nego;
        public boolean withNote;
    }

    public static String text(Input in, long now) {
        StringBuilder sb = new StringBuilder();
        sb.append("DIJUAL: ").append(in.name.trim()).append("\n\n");
        if (!in.condition.isEmpty()) sb.append("Kondisi: ").append(Fmt.cap(in.condition)).append('\n');
        String extras = Extras.adText(in.extras);
        if (!extras.isEmpty()) sb.append("Kelengkapan: ").append(extras).append('\n');
        if (in.acquiredAt > 0 && in.acquiredAt <= now) {
            sb.append("Dimiliki sejak: ").append(Fmt.monthYear(in.acquiredAt));
            String held = held(in.acquiredAt, now);
            if (!held.isEmpty()) sb.append(" (").append(held).append(')');
            sb.append('\n');
        }
        if (in.details != null) {
            for (String[] d : in.details) {
                if (d == null || d[1] == null || d[1].trim().isEmpty()) continue;
                sb.append(d[0]).append(": ").append(d[1].trim()).append('\n');
            }
        }
        if (in.withNote && in.note != null && !in.note.trim().isEmpty()) {
            sb.append("Catatan: ").append(in.note.trim()).append('\n');
        }
        sb.append('\n');
        if (in.price > 0) {
            sb.append("Harga: ").append(Fmt.rp(in.price)).append(in.nego ? " (bisa nego)" : " (harga pas)").append('\n');
        } else {
            sb.append("Harga: tanya lewat pesan\n");
        }
        sb.append("Minat? Kirim pesan saja.");
        return sb.toString();
    }

    /** "3 bulan", "1 tahun", "2 tahun 4 bulan"; kosong kalau belum sebulan. */
    static String held(long acquiredAt, long now) {
        long months = (now - acquiredAt) / DAY * 12 / 365;
        if (months < 1) return "";
        long years = months / 12, rest = months % 12;
        if (years == 0) return months + " bulan";
        return years + " tahun" + (rest > 0 ? " " + rest + " bulan" : "");
    }
}
