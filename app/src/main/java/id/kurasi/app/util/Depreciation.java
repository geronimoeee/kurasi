package id.kurasi.app.util;

/**
 * Penyusutan nilai otomatis per koleksi, misalnya elektronik turun 15% per tahun. Nilai baru dihitung dari
 * catatan nilai terakhir, jadi menilai ulang barang secara manual otomatis menjadi titik awal yang baru.
 */
public final class Depreciation {
    private Depreciation() {}

    private static final long DAY = 24L * 3600 * 1000;
    /** Pilihan persen per tahun di Kelola koleksi. 0 = mati. */
    public static final int[] CHOICES = {0, 5, 10, 15, 20, 30};
    /** Nilai baru paling cepat dicatat sebulan sekali, supaya riwayat nilai tidak penuh catatan kecil. */
    public static final int MIN_GAP_DAYS = 30;

    /**
     * Nilai setelah menyusut [ratePct] persen per tahun dari [from] sampai [now], dibulatkan ke ribuan.
     * -1 kalau belum waktunya (kurang dari sebulan), penyusutan mati, atau nilainya tidak berubah.
     */
    public static long next(long value, int ratePct, long from, long now) {
        if (ratePct <= 0 || ratePct >= 100 || value <= 0 || from <= 0) return -1;
        if (now - from < MIN_GAP_DAYS * DAY) return -1;
        double years = (now - from) / (365.25 * DAY);
        double v = value * Math.pow(1 - ratePct / 100.0, years);
        long out = value >= 10_000 ? Math.round(v / 1000.0) * 1000 : Math.round(v);
        out = Math.max(0, out);
        return out < value ? out : -1;
    }

    public static String label(int ratePct) {
        return ratePct <= 0 ? "Tidak menyusut" : "Turun " + ratePct + "% per tahun";
    }
}
