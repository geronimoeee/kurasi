package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import id.kurasi.app.data.Models.Loan;

/**
 * Teks bukti peminjaman yang dijadikan QR. Isinya teks biasa, jadi kamera HP mana pun bisa membacanya tanpa
 * aplikasi dan tanpa internet. Kurasi juga bisa membaca balik kode barangnya saat barang dikembalikan.
 */
public final class LoanReceipt {
    private LoanReceipt() {}

    public static final String HEADER = "BUKTI PINJAM KURASI";
    /** Barang yang ditulis paling banyak sekian, supaya QR tidak terlalu rapat untuk dipindai. */
    static final int MAX_ITEMS = 10;

    private static final String ITEM = "Barang: ";
    private static final Pattern NUMBERED = Pattern.compile("^\\d+\\. ");

    /** Bukti untuk satu peminjam. Semua [loans] milik peminjam yang sama dan berisi nama serta kode barang. */
    public static String text(String owner, List<Loan> loans) {
        Loan first = loans.get(0);
        StringBuilder b = new StringBuilder(HEADER);
        line(b, "Peminjam: " + clean(first.borrower));
        if (!clean(owner).isEmpty()) line(b, "Pemilik: " + clean(owner));
        if (loans.size() == 1) {
            line(b, ITEM + item(first));
            line(b, "Dipinjam: " + Fmt.date(first.loanedAt));
            line(b, "Kembali: " + Fmt.date(first.dueAt));
        } else {
            int shown = Math.min(loans.size(), MAX_ITEMS);
            for (int i = 0; i < shown; i++) {
                Loan l = loans.get(i);
                line(b, (i + 1) + ". " + item(l));
                line(b, "   Dipinjam " + Fmt.date(l.loanedAt) + ", kembali " + Fmt.date(l.dueAt));
            }
            if (loans.size() > shown) line(b, "Dan " + (loans.size() - shown) + " barang lain.");
        }
        line(b, "Mohon dijaga dan dikembalikan tepat waktu. Terima kasih!");
        return b.toString();
    }

    /**
     * Kode barang di dalam bukti, urut seperti tertulis dan tanpa kembar. Null kalau teksnya bukan bukti pinjam
     * Kurasi. Kode diambil dari kurung terakhir di baris barang, jadi nama yang berkurung tetap terbaca benar.
     */
    public static List<String> codes(String raw) {
        if (raw == null) return null;
        String t = raw.replace("\r", "").trim();
        if (!t.startsWith(HEADER)) return null;
        List<String> out = new ArrayList<>();
        for (String line : t.split("\n")) {
            String s = line.trim();
            if (!s.startsWith(ITEM) && !NUMBERED.matcher(s).find()) continue;
            int open = s.lastIndexOf('(');
            if (open < 0 || !s.endsWith(")")) continue;
            String code = s.substring(open + 1, s.length() - 1).trim();
            if (!code.isEmpty() && !out.contains(code)) out.add(code);
        }
        return out;
    }

    private static String item(Loan l) {
        return clean(l.itemName) + " (" + clean(l.itemCode) + ")";
    }

    /** Satu baris saja: pindah baris di dalam nama akan merusak susunan bukti. */
    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static void line(StringBuilder b, String s) {
        b.append('\n').append(s);
    }
}
