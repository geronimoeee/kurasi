package id.kurasi.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import id.kurasi.app.data.Repo;
import id.kurasi.app.notify.ReminderWorker;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Prefs;

public class KurasiApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        applyTheme(Prefs.themeMode(this));
        ReminderWorker.schedule(this);
        tidyUp();
    }

    /**
     * Perawatan di thread latar: perbarui skor kartu (lama dimiliki bertambah), lalu buang berkas foto yang sudah
     * tidak dipakai item mana pun dan berumur lebih dari sehari.
     */
    private void tidyUp() {
        new Thread(() -> {
            try {
                Repo.get(this).refreshScores();
                // sampah kedaluwarsa dibuang dulu, supaya fotonya ikut dibersihkan
                Repo.get(this).purgeTrash(System.currentTimeMillis());
                ImageStore.removeOrphans(this, Repo.get(this).photoPaths(), 24L * 3600 * 1000);
            } catch (RuntimeException ignored) {
                // daftar foto gagal dibaca: jangan hapus apa pun, coba lagi saat aplikasi dibuka berikutnya
            }
        }).start();
    }

    /** mode: 0 ikuti sistem, 1 terang, 2 gelap. Layar yang terbuka dibuat ulang otomatis. */
    public static void applyTheme(int mode) {
        AppCompatDelegate.setDefaultNightMode(mode == 1 ? AppCompatDelegate.MODE_NIGHT_NO
                : mode == 2 ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }
}
