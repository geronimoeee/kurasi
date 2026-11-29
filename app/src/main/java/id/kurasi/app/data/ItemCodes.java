package id.kurasi.app.data;

import java.util.Locale;

/** Bentuk kode item (misalnya SNK-014). Logika murni supaya bisa diuji tanpa emulator. */
public final class ItemCodes {
    private ItemCodes() {}

    public static String format(String prefix, int number) {
        return String.format(Locale.ROOT, "%s-%03d", prefix, number);
    }

    /** Bagian sebelum tanda hubung terakhir. Kode tanpa tanda hubung dianggap awalan seluruhnya. */
    public static String prefixOf(String code) {
        int dash = code.lastIndexOf('-');
        return dash < 0 ? code : code.substring(0, dash);
    }

    /** Nomor urut di belakang tanda hubung terakhir, atau 0 kalau tidak ada angkanya. */
    public static int numberOf(String code) {
        int dash = code.lastIndexOf('-');
        if (dash < 0) return 0;
        try {
            return Integer.parseInt(code.substring(dash + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
