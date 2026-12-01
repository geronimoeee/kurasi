package id.kurasi.app.data;

/** Masa simpan tempat sampah. */
public final class TrashRule {
    private TrashRule() {}

    private static final long DAY = 24L * 3600 * 1000;
    public static final int KEEP_DAYS = 30;
    static final long KEEP = KEEP_DAYS * DAY;

    /** Sisa hari sebelum dibuang, dibulatkan ke atas. 0 berarti sudah waktunya. */
    public static int daysLeft(long deletedAt, long now) {
        long left = deletedAt + KEEP - now;
        // jam HP yang dimundurkan tidak boleh membuat sisanya lebih dari masa simpan
        return left <= 0 ? 0 : (int) Math.min(KEEP_DAYS, (left + DAY - 1) / DAY);
    }
}
