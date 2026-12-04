package id.kurasi.app.util;

/** Jarak waktu yang mudah dibaca, misalnya antara dua foto perkembangan. */
public final class Span {
    private Span() {}

    /** "hari yang sama", "12 hari", "3 bulan", "1 tahun 2 bulan". */
    public static String days(long days) {
        if (days <= 0) return "hari yang sama";
        if (days < 31) return days + " hari";
        long months = Math.round(days / 30.44);
        if (months < 12) return months + " bulan";
        long years = months / 12, rest = months % 12;
        return years + " tahun" + (rest > 0 ? " " + rest + " bulan" : "");
    }
}
