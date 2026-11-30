package id.kurasi.app.data;

/** Hubungan harga beli dan nilai sekarang. Logika murni supaya bisa diuji tanpa emulator. */
public final class ValueRule {
    private ValueRule() {}

    /**
     * True selama nilai item belum pernah dicatat terpisah dari harga belinya. Selama itu nilai ikut berubah saat
     * harga dibetulkan; setelah pengguna mencatat nilai sendiri, harga tidak lagi menimpanya.
     *
     * @param records jumlah catatan di riwayat nilai
     */
    public static boolean followsPrice(long price, long value, int records) {
        return records <= 1 && value == price;
    }
}
