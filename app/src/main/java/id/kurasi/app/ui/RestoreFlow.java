package id.kurasi.app.ui;

import android.net.Uri;
import android.widget.EditText;
import android.widget.TextView;

import java.io.InputStream;

import id.kurasi.app.R;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Backup;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.SealedFile;
import id.kurasi.app.widget.KurasiWidget;

/**
 * Pulihkan cadangan dengan pratinjau dulu: isinya dibaca, dibandingkan dengan data sekarang, lalu diganti atau
 * digabung. Cadangan terkunci meminta kata sandinya lebih dulu.
 */
final class RestoreFlow {
    private RestoreFlow() {}

    /** Baca isinya dulu, supaya salah pilih berkas ketahuan sebelum data diubah. [done] dipanggil setelah selesai. */
    static void preview(BaseActivity a, Uri uri, Runnable done) {
        peek(a, uri, null, done);
    }

    private static void peek(BaseActivity a, Uri uri, char[] password, Runnable done) {
        new Thread(() -> {
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Berkas tidak bisa dibuka");
                Backup.Summary summary = Backup.peek(in, password);
                ui(a, () -> confirm(a, uri, summary, password, done));
            } catch (Backup.NeedPassword e) {
                ui(a, () -> askPassword(a, uri, false, done));
            } catch (SealedFile.WrongPassword e) {
                ui(a, () -> askPassword(a, uri, true, done));
            } catch (Exception e) {
                ui(a, () -> a.toast("File cadangan tidak valid"));
            }
        }).start();
    }

    private static void ui(BaseActivity a, Runnable r) {
        a.runOnUiThread(() -> {
            if (!a.isFinishing() && !a.isDestroyed()) r.run();
        });
    }

    private static void askPassword(BaseActivity a, Uri uri, boolean wrong, Runnable done) {
        NeoSheet s = new NeoSheet(a, "Cadangan terkunci");
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText(wrong ? "Kata sandinya salah. Coba lagi, huruf besar dan kecil dibedakan."
                : "Cadangan ini dikunci kata sandi. Masukkan kata sandi yang dipakai saat membuatnya.");
        s.body().addView(info);
        EditText pw = Ui.password(a, "Kata sandi");
        s.body().addView(pw, Ui.fullWidth(a, 52, 12));
        s.body().addView(Ui.button(a, "Buka cadangan", 0, v -> {
            if (pw.length() == 0) {
                pw.setError("Isi kata sandinya");
                return;
            }
            char[] chars = new char[pw.length()];
            pw.getText().getChars(0, chars.length, chars, 0);
            pw.setText("");
            s.dismiss();
            a.toast("Membuka cadangan…");
            peek(a, uri, chars, done);
        }), Ui.fullWidth(a, 56, 14));
        s.show();
    }

    private static void confirm(BaseActivity a, Uri uri, Backup.Summary summary, char[] password, Runnable done) {
        Repo repo = Repo.get(a);
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText("Isi cadangan" + (summary.createdAt > 0 ? " (dibuat " + Fmt.date(summary.createdAt) + ")" : "")
                + ": " + summary.items + " item di " + summary.collections + " koleksi"
                + (summary.trash > 0 ? ", " + summary.trash + " di tempat sampah" : "") + ".\n\nData di HP sekarang: "
                + repo.items(0, null, null).size() + " item di " + repo.collections().size()
                + " koleksi.\n\nGabungkan: barang dari cadangan ditambahkan, yang sudah ada dilewati, tidak ada yang "
                + "dihapus.\nGanti: semua data sekarang dihapus dan diganti isi cadangan.");
        NeoSheet sheet = new NeoSheet(a, "Pulihkan data?");
        sheet.body().addView(info);
        sheet.addButton("Gabungkan dengan data sekarang", 0, () -> merge(a, uri, password, done))
                .addButton("Ya, ganti semua data", 2, () -> replace(a, uri, password, done))
                .addButton("Batal", 1, null)
                .show();
    }

    private static void replace(BaseActivity a, Uri uri, char[] password, Runnable done) {
        a.toast("Memulihkan data…");
        new Thread(() -> {
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Berkas tidak bisa dibuka");
                int photos = Backup.read(a, in, password);
                // data sekarang sama dengan berkas cadangan itu
                Prefs.setLastBackup(a, System.currentTimeMillis());
                a.runOnUiThread(() -> {
                    KurasiWidget.refresh(a);
                    a.toast(photos > 0 ? "Data dan " + photos + " foto dipulihkan" : "Data dipulihkan");
                    if (done != null) done.run();
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> a.toast("File cadangan tidak valid"));
            }
        }).start();
    }

    private static void merge(BaseActivity a, Uri uri, char[] password, Runnable done) {
        a.toast("Menggabungkan data…");
        new Thread(() -> {
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Berkas tidak bisa dibuka");
                Repo.MergeResult r = Backup.merge(a, in, password);
                a.runOnUiThread(() -> {
                    KurasiWidget.refresh(a);
                    a.toast(mergeText(r));
                    if (done != null) done.run();
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> a.toast("Gagal menggabungkan cadangan"));
            }
        }).start();
    }

    static String mergeText(Repo.MergeResult r) {
        if (r.added == 0) {
            return r.skipped > 0 ? "Semua " + r.skipped + " barang sudah ada, tidak ada yang ditambahkan"
                    : "Tidak ada barang baru di cadangan";
        }
        return r.added + " barang ditambahkan"
                + (r.collections > 0 ? ", " + r.collections + " koleksi baru" : "")
                + (r.skipped > 0 ? ", " + r.skipped + " dilewati karena sudah ada" : "");
    }
}
