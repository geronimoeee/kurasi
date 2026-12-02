package id.kurasi.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import id.kurasi.app.ui.view.CardRenderer;

/** Ekspor satu kartu sebagai gambar PNG lalu buka menu bagikan. */
final class CardShare {
    private CardShare() {}

    static void share(Activity a, CardRenderer.Data data, String caption) {
        sharePng(a, CardRenderer.toBitmap(a, data, 1000), "kartu_" + data.code + ".png", caption, "Bagikan kartu");
    }

    /** Simpan [bmp] sebagai PNG di cache lalu buka menu bagikan. */
    static void sharePng(Activity a, Bitmap bmp, String fileName, String caption, String chooser) {
        File dir = new File(a.getCacheDir(), "share");
        File f = new File(dir, fileName);
        // mengompres PNG cukup berat, jadi dikerjakan di thread latar
        new Thread(() -> {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (IOException e) {
                a.runOnUiThread(() -> failed(a));
                return;
            }
            a.runOnUiThread(() -> {
                if (!a.isFinishing() && !a.isDestroyed()) open(a, f, caption, chooser);
            });
        }).start();
    }

    private static void open(Activity a, File f, String caption, String chooser) {
        shareFile(a, f, "image/png", caption, chooser);
    }

    /** Buka menu bagikan untuk berkas di folder cache/share. */
    static void shareFile(Activity a, File f, String mime, String caption, String chooser) {
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", f);
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(mime)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_TEXT, caption)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(send, chooser));
        } catch (RuntimeException e) {
            failed(a);
        }
    }

    private static void failed(Activity a) {
        Toast.makeText(a, "Gagal membagikan berkas", Toast.LENGTH_SHORT).show();
    }
}
