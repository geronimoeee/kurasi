package id.kurasi.app.util;

/** Aturan jeda setelah PIN salah berkali-kali. Logika murni supaya bisa diuji tanpa emulator. */
public final class PinGuard {
    private PinGuard() {}

    private static final int TRIES = 5;
    private static final long FIRST_WAIT = 30_000;
    private static final long MAX_WAIT = 15 * 60_000;

    /** Lama jeda setelah salah ke-[fails]: tiap kelipatan 5 ada jeda 30 detik yang berlipat dua, paling lama 15 menit. */
    public static long waitAfter(int fails) {
        if (fails <= 0 || fails % TRIES != 0) return 0;
        int step = fails / TRIES - 1;
        return step >= 5 ? MAX_WAIT : FIRST_WAIT << step;
    }

    /**
     * Sisa jeda. Waktunya memakai jam sejak HP menyala, jadi memajukan jam HP tidak memperpendek jeda.
     * Kalau [now] lebih kecil dari [start], HP baru dinyalakan ulang dan jedanya diulang penuh.
     */
    public static long remaining(long wait, long start, long now) {
        if (wait <= 0) return 0;
        if (now < start) return wait;
        return Math.max(0, wait - (now - start));
    }
}
