package id.kurasi.app.util;

import java.util.Calendar;
import java.util.TimeZone;

/** Hari jadi barang: tanggal dan bulan yang sama dengan tanggal belinya, setiap tahun. */
public final class Anniversary {
    private Anniversary() {}

    private static final long DAY = 24L * 3600 * 1000;

    /** Hari jadi ke berapa yang jatuh pada hari [day], atau 0 kalau bukan hari jadi. */
    public static int yearsOn(long acquiredAt, long day, TimeZone tz) {
        if (acquiredAt <= 0) return 0;
        Calendar bought = Calendar.getInstance(tz);
        bought.setTimeInMillis(acquiredAt);
        Calendar d = Calendar.getInstance(tz);
        d.setTimeInMillis(day);
        int years = d.get(Calendar.YEAR) - bought.get(Calendar.YEAR);
        if (years < 1 || d.get(Calendar.MONTH) != bought.get(Calendar.MONTH)) return 0;
        int dayOfMonth = bought.get(Calendar.DAY_OF_MONTH);
        // dibeli 29 Februari: di tahun biasa, hari jadinya 28 Februari
        dayOfMonth = Math.min(dayOfMonth, d.getActualMaximum(Calendar.DAY_OF_MONTH));
        return d.get(Calendar.DAY_OF_MONTH) == dayOfMonth ? years : 0;
    }

    /**
     * Hari jadi yang jatuh dalam [days] hari terakhir, termasuk hari ini: {tahun ke berapa, berapa hari lalu}.
     * Null kalau tidak ada.
     */
    public static int[] recent(long acquiredAt, long now, int days, TimeZone tz) {
        for (int ago = 0; ago < days; ago++) {
            int years = yearsOn(acquiredAt, now - ago * DAY, tz);
            if (years > 0) return new int[]{years, ago};
        }
        return null;
    }

    /** "1 tahun", "2 tahun", dan seterusnya. */
    public static String label(int years) {
        return years + " tahun";
    }
}
