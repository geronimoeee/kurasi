package id.kurasi.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.view.WindowManager;

import id.kurasi.app.util.Prefs;

/**
 * Status kunci aplikasi: minta PIN saat pertama dibuka dan setelah aplikasi ditinggal
 * (semua layar berhenti) lebih dari 30 detik. Pindah antar layar di dalam aplikasi tidak
 * dianggap meninggalkan aplikasi.
 */
public final class Lock {
    private Lock() {}

    private static boolean unlocked;
    private static int started;     // jumlah layar (selain layar kunci) yang sedang terlihat
    private static long leftAt;
    private static final long GRACE_MS = 30_000;

    /** Dipanggil di onStart setiap layar. */
    public static void onStart(Activity a) {
        started++;
        if (!Prefs.hasPin(a)) return;
        // layar pertama yang muncul setelah aplikasi lama ditinggal harus dikunci lagi
        if (started == 1 && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) unlocked = false;
        // Selama belum dibuka, layar apa pun yang muncul ditutup layar kunci, termasuk layar yang dibuka dari
        // notifikasi atau widget saat layar kunci sudah tampil. Layar kunci yang sudah ada dibawa ke depan.
        if (!unlocked) {
            a.startActivity(new Intent(a, LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
    }

    /** Dipanggil di onStop setiap layar. */
    public static void onStop() {
        started = Math.max(0, started - 1);
        if (started == 0) leftAt = SystemClock.elapsedRealtime();
    }

    /** PIN atau sidik jari diterima. Waktu tenggang dihitung dari sekarang, bukan dari saat layar kunci muncul. */
    static void markUnlocked() {
        unlocked = true;
        leftAt = SystemClock.elapsedRealtime();
    }

    /**
     * Selama PIN terpasang, isi aplikasi tidak ditampilkan di daftar aplikasi terbaru. Android 13 ke atas cukup
     * menyembunyikan pratinjaunya, versi lama hanya bisa lewat FLAG_SECURE yang juga memblokir tangkapan layar.
     */
    static void protectPreview(Activity a) {
        boolean hide = Prefs.hasPin(a);
        if (Build.VERSION.SDK_INT >= 33) {
            a.setRecentsScreenshotEnabled(!hide);
        } else if (hide) {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }
}
