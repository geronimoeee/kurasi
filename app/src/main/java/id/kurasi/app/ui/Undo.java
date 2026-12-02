package id.kurasi.app.ui;

import android.os.SystemClock;
import android.view.View;

import com.google.android.material.snackbar.Snackbar;

import id.kurasi.app.R;

/**
 * Tawaran "Urungkan" setelah aksi yang mengubah banyak hal. Disimpan sebentar karena layar yang melakukan aksinya
 * sering langsung ditutup; layar berikutnya yang tampil menunjukkannya.
 */
final class Undo {
    private Undo() {}

    private static final long OFFER_MS = 8000;
    private static String message;
    private static Runnable action;
    private static long expiresAt;

    /** [undo] tidak boleh memegang layar mana pun; pakai context aplikasi. */
    static void offer(String text, Runnable undo) {
        message = text;
        action = undo;
        expiresAt = SystemClock.elapsedRealtime() + OFFER_MS;
    }

    static void show(BaseActivity a) {
        if (message == null) return;
        View content = a.findViewById(android.R.id.content);
        // ditunda satu putaran: layar yang ternyata langsung menutup diri tidak boleh menghabiskan tawarannya
        content.post(() -> {
            if (message == null || a.isFinishing() || a.isDestroyed()) return;
            String text = message;
            Runnable undo = action;
            message = null;
            action = null;
            if (SystemClock.elapsedRealtime() > expiresAt) return;
            Snackbar bar = Snackbar.make(content, text, (int) OFFER_MS);
            View dock = a.findViewById(R.id.dock);
            if (dock != null && dock.getVisibility() == View.VISIBLE) bar.setAnchorView(dock);
            bar.setActionTextColor(id.kurasi.app.util.Neo.PRIMARY);
            bar.setBackgroundTint(id.kurasi.app.util.Neo.STAGE);
            bar.setTextColor(id.kurasi.app.util.Neo.STAGE_TEXT);
            bar.setAction("URUNGKAN", v -> {
                undo.run();
                a.onUndone();
            });
            bar.show();
        });
    }
}
