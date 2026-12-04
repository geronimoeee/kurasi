package id.kurasi.app.util;

/** Sinyal jual: nilai barang sudah naik jauh dari harga belinya. */
public final class SellSignal {
    private SellSignal() {}

    /** Pilihan ambang kenaikan di Pengaturan, dalam persen. 0 = mati. */
    public static final int[] CHOICES = {0, 25, 50, 100, 200};
    public static final int DEFAULT = 50;

    /** Kenaikan nilai dalam persen (dibulatkan ke bawah). 0 kalau harga belinya tidak dicatat. */
    public static int gainPct(long price, long value) {
        if (price <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, (value - price) * 100 / price);
    }

    /** Nilai sudah naik setidaknya [thresholdPct] persen dari harga beli. */
    public static boolean hit(long price, long value, int thresholdPct) {
        if (thresholdPct <= 0 || price <= 0 || value <= price) return false;
        return (value - price) * 100 >= (long) thresholdPct * price;
    }

    public static String label(int thresholdPct) {
        return thresholdPct <= 0 ? "Mati" : "Naik " + thresholdPct + "%";
    }
}
