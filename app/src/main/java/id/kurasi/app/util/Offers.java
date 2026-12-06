package id.kurasi.app.util;

import java.util.List;

import id.kurasi.app.data.Models.Offer;

/** Tawaran pembeli untuk barang yang dimiliki. */
public final class Offers {
    private Offers() {}

    /** Tawaran tertinggi; kalau sama, yang terbaru. Null kalau belum ada tawaran. */
    public static Offer top(List<Offer> offers) {
        Offer best = null;
        if (offers == null) return null;
        for (Offer o : offers) {
            if (best == null || o.amount > best.amount || (o.amount == best.amount && o.at > best.at)) best = o;
        }
        return best;
    }

    /** Untung (positif) atau rugi (negatif) kalau barang dijual seharga [amount], setelah biaya perawatan. */
    public static long gain(long amount, long price, long costs) {
        return Costs.profit(amount, price, costs);
    }

    /** Berapa persen [amount] di atas atau di bawah harga pembukaan [ask]; null kalau harga pembukaan belum ada. */
    public static Integer percentOfAsk(long amount, long ask) {
        if (ask <= 0) return null;
        return (int) Math.round(amount * 100.0 / ask) - 100;
    }
}
