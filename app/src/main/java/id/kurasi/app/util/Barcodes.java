package id.kurasi.app.util;

import java.util.Locale;

/** Barcode dan ISBN kemasan: dirapikan supaya hasil scan dan ketikan tangan bisa dicocokkan. */
public final class Barcodes {
    private Barcodes() {}

    /**
     * Buang spasi dan tanda hubung, huruf dibesarkan. UPC-A (12 angka) ditulis sebagai EAN-13 dengan angka 0 di
     * depan, karena keduanya kode yang sama dan sebagian pemindai membacanya berbeda. Isi yang bukan barcode
     * (huruf di luar X penanda ISBN-10, terlalu pendek, atau terlalu panjang) menjadi kosong.
     */
    public static String normalize(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        String t = raw.trim().toUpperCase(Locale.ROOT);
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch == ' ' || ch == '-') continue;
            if (ch >= '0' && ch <= '9') b.append(ch);
            else if (ch == 'X' && i == t.length() - 1) b.append(ch);
            else return "";
        }
        if (b.length() < 6 || b.length() > 14) return "";
        if (b.length() == 12 && b.indexOf("X") < 0) b.insert(0, '0');
        return b.toString();
    }

    /** Barcode yang dikenali dari hasil scan, atau null kalau isinya bukan barcode produk. */
    public static String fromScan(String text) {
        String n = normalize(text);
        return n.isEmpty() ? null : n;
    }
}
