package id.kurasi.app.util;

/** Kapan pengguna diingatkan untuk mencadangkan data. Logika murni supaya bisa diuji tanpa emulator. */
public final class BackupReminder {
    private BackupReminder() {}

    /** Jarak sejak cadangan terakhir, sekaligus jarak antar pengingat. */
    public static final long EVERY = 14L * 24 * 3600 * 1000;

    /**
     * @param lastBackup   waktu cadangan terakhir, 0 = belum pernah
     * @param lastReminded waktu pengingat terakhir terkirim, 0 = belum pernah
     * @param firstItemAt  waktu item paling lama dibuat, 0 = belum ada item
     */
    public static boolean isDue(long now, long lastBackup, long lastReminded, long firstItemAt) {
        if (firstItemAt <= 0) return false; // belum ada yang perlu dicadangkan
        // yang belum pernah mencadangkan dihitung sejak item pertamanya, supaya tidak langsung ditagih
        long since = lastBackup > 0 ? lastBackup : firstItemAt;
        return now - Math.max(since, lastReminded) >= EVERY;
    }
}
