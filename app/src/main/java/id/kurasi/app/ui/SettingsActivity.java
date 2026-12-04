package id.kurasi.app.ui;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.biometric.BiometricManager;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import id.kurasi.app.R;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.SampleData;
import id.kurasi.app.data.TrashRule;
import id.kurasi.app.notify.BackupSharedReceiver;
import id.kurasi.app.notify.ReminderWorker;
import id.kurasi.app.util.AutoBackup;
import id.kurasi.app.util.Backup;
import id.kurasi.app.util.CsvExport;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.ReportPdf;
import id.kurasi.app.widget.KurasiWidget;

/** Pengaturan: pengingat, kunci PIN, ekspor/cadangan data, dan data contoh. */
public class SettingsActivity extends ScrollScreenActivity {
    private static final int FOLDER_ACCESS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private final ActivityResultLauncher<String> askNotif = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) toast("Izin notifikasi ditolak, pengingat tidak akan muncul");
                rebuild();
            });

    private final ActivityResultLauncher<String[]> openBackup = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) previewRestore(uri);
            });

    private final ActivityResultLauncher<String[]> openCsv = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) CsvImportSheet.open(this, uri);
            });

    private final ActivityResultLauncher<Uri> pickBackupFolder = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), uri -> {
                if (uri != null) useBackupFolder(uri);
            });

    @Override
    protected String screenTitle() {
        return "Pengaturan";
    }

    @Override
    protected void build() {
        // ---- Tampilan
        content.addView(Ui.label(this, "Tampilan"));
        final String[] themeNames = {"Ikuti sistem", "Terang", "Gelap"};
        content.addView(action("Tema: " + themeNames[Prefs.themeMode(this)],
                "Pilih tampilan terang, gelap, atau ikuti pengaturan HP.", () -> {
                    int cur = Prefs.themeMode(this);
                    NeoSheet s = new NeoSheet(this, "Tema");
                    for (int i = 0; i < themeNames.length; i++) {
                        final int mode = i;
                        s.addButton((cur == i ? "• " : "") + themeNames[i], cur == i ? 0 : 1, () -> {
                            Prefs.setThemeMode(this, mode);
                            id.kurasi.app.KurasiApp.applyTheme(mode);
                        });
                    }
                    s.show();
                }));
        content.addView(toggle("Warna kartu ikut foto",
                "Badan kartu memakai warna dari foto barangnya. Tier tetap tertulis di kartu.",
                Prefs.cardToneFromPhoto(this), on -> {
                    Prefs.setCardToneFromPhoto(this, on);
                    KurasiWidget.refresh(this);
                    rebuild();
                }), wrapTop(10));
        content.addView(action("Lihat tutorial", "Ulangi pengenalan singkat aplikasi.",
                () -> startActivity(new Intent(this, OnboardingActivity.class))), wrapTop(10));

        // ---- Pengingat
        content.addView(Ui.label(this, "Pengingat"));
        content.addView(toggle("Notifikasi pengingat",
                "Jatuh tempo pinjaman, barang teman, garansi, kedaluwarsa, hari jadi barang, perawatan, foto perkembangan, sinyal jual, batas pengeluaran, dan cadangan data.",
                Prefs.notificationsOn(this), on -> {
                    Prefs.setNotificationsOn(this, on);
                    if (on && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                            Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        askNotif.launch(Manifest.permission.POST_NOTIFICATIONS);
                    } else {
                        rebuild();
                    }
                }));
        int sell = Prefs.sellSignal(this);
        content.addView(action("Sinyal jual: " + id.kurasi.app.util.SellSignal.label(sell).toLowerCase(java.util.Locale.ROOT),
                "Diberi tahu saat nilai barang sudah naik sejauh ini dari harga belinya.", () -> {
                    NeoSheet s = new NeoSheet(this, "Sinyal jual");
                    for (int pct : id.kurasi.app.util.SellSignal.CHOICES) {
                        s.addButton((pct == sell ? "• " : "") + id.kurasi.app.util.SellSignal.label(pct),
                                pct == sell ? 0 : 1, () -> {
                                    Prefs.setSellSignal(this, pct);
                                    rebuild();
                                });
                    }
                    s.show();
                }), wrapTop(10));
        content.addView(action("Cek pengingat sekarang", "Jalankan pemeriksaan tanpa menunggu jadwal harian.", () -> {
            ReminderWorker.runNow(this);
            toast("Pemeriksaan dijalankan");
        }), wrapTop(10));

        // ---- Keamanan
        content.addView(Ui.label(this, "Keamanan"));
        boolean hasPin = Prefs.hasPin(this);
        Runnable changePin = hasPin ? () -> askPin(this::pinSheet) : this::pinSheet;
        content.addView(action(hasPin ? "Ubah PIN" : "Pasang PIN 4 angka",
                "Aplikasi meminta PIN saat dibuka atau setelah ditinggal 30 detik.", changePin));
        if (hasPin) {
            boolean bioOk = BiometricManager.from(this).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS;
            if (bioOk) {
                content.addView(toggle("Buka dengan sidik jari atau wajah", "PIN tetap bisa dipakai sebagai cadangan.",
                        Prefs.useBiometric(this), on -> {
                            Prefs.setUseBiometric(this, on);
                            rebuild();
                        }), wrapTop(10));
            }
            content.addView(action("Hapus PIN", "Nonaktifkan kunci aplikasi.", () -> askPin(() -> {
                Prefs.setPin(this, "");
                Prefs.setUseBiometric(this, false);
                Lock.protectPreview(this);
                KurasiWidget.refresh(this);
                rebuild();
            })), wrapTop(10));
        }

        // ---- Data
        content.addView(Ui.label(this, "Data"));
        content.addView(action("Laporan koleksi (PDF)",
                "Daftar barang yang dimiliki beserta foto, nilai, dan garansi. Cocok untuk arsip atau bukti kepemilikan.",
                this::reportSheet));
        content.addView(action("Ekspor ke CSV", "Buka di Excel atau Google Sheets.", this::exportCsv), wrapTop(10));
        content.addView(action("Impor dari CSV", "Tambah banyak barang dari Excel atau Google Sheets. Cukup ada kolom nama.",
                () -> openCsv.launch(new String[]{"text/csv", "text/comma-separated-values", "text/plain",
                        "application/vnd.ms-excel", "*/*"})), wrapTop(10));
        long backupAt = Prefs.lastBackup(this);
        content.addView(action("Cadangkan data (ZIP)", "Simpan seluruh koleksi beserta fotonya. Bisa dipulihkan di HP lain. "
                        + (backupAt > 0 ? "Cadangan terakhir " + Fmt.date(backupAt) + "." : "Belum pernah dicadangkan."),
                this::exportBackup), wrapTop(10));
        boolean auto = !Prefs.autoBackupFolder(this).isEmpty();
        content.addView(toggle("Cadangan otomatis mingguan", autoBackupStatus(), auto,
                on -> autoBackupSheet(auto)), wrapTop(10));
        content.addView(action("Pulihkan dari cadangan", "Pilih berkas cadangan (.zip atau .json lama). Mengganti semua data yang ada sekarang.",
                () -> openBackup.launch(new String[]{"application/zip", "application/json", "text/plain", "*/*"})), wrapTop(10));
        int trashed = Repo.get(this).trashCount();
        content.addView(action("Tempat sampah" + (trashed > 0 ? " · " + trashed : ""),
                "Item yang dihapus bisa dipulihkan selama " + TrashRule.KEEP_DAYS + " hari.",
                () -> startActivity(new Intent(this, TrashActivity.class))), wrapTop(10));
        content.addView(action("Muat data contoh", "Isi binder dengan contoh untuk mencoba semua fitur.", () -> {
            boolean added = SampleData.load(this);
            KurasiWidget.refresh(this);
            toast(added ? "Data contoh dimuat" : "Data contoh sudah ada di binder");
        }), wrapTop(10));
        content.addView(action("Hapus semua data",
                "Menghapus koleksi, item, set, pinjaman, riwayat, dan isi tempat sampah.", () ->
                new NeoSheet(this, "Hapus semua data?")
                        .addButton("Ya, hapus semuanya", 2, () -> {
                            SampleData.clearAll(this);
                            KurasiWidget.refresh(this);
                            toast("Semua data dihapus");
                        })
                        .addButton("Batal", 1, null)
                        .show()), wrapTop(10));

        // ---- Tentang
        content.addView(Ui.label(this, "Tentang"));
        content.addView(action("Cek pembaruan",
                "Versi " + id.kurasi.app.util.Updater.currentVersion(this) + ". Cek apakah ada versi baru, lalu pasang langsung dari sini.",
                () -> UpdatePrompt.check(this, true)));

        TextView about = new TextView(this, null, 0, R.style.Neo_Label);
        about.setText("KURASI " + id.kurasi.app.util.Updater.currentVersion(this) + " · KARTU KOLEKSI DENGAN QR\n"
                + "© 2026 KAKA ANDITYA PAMBAYUNG");
        about.setPadding(0, dp(24), 0, 0);
        content.addView(about);
    }

    private interface OnToggle {
        void on(boolean v);
    }

    private LinearLayout toggle(String title, String desc, boolean on, OnToggle cb) {
        LinearLayout box = row(title, desc);
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setText(on ? "ON" : "OFF");
        tag.setBackground(Neo.flat(this, on ? Neo.MINT : Neo.COMMON, 99));
        tag.setTextColor(Neo.ON_FILL);
        tag.setPadding(dp(12), dp(3), dp(12), dp(3));
        box.addView(tag);
        box.setOnClickListener(v -> cb.on(!on));
        return box;
    }

    private LinearLayout action(String title, String desc, Runnable r) {
        LinearLayout box = row(title, desc);
        box.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        box.setLayoutParams(lp);
        return box;
    }

    private LinearLayout row(String title, String desc) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.flat(this, Neo.PAPER, 16));
        box.setPadding(dp(14), dp(10), dp(14), dp(12));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText(title);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        TextView d = new TextView(this, null, 0, R.style.Neo_Label);
        d.setText(desc);
        d.setTextSize(11);
        d.setLetterSpacing(0);
        col.addView(t);
        col.addView(d);
        box.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return box;
    }

    // ---------------------------------------------------------- PIN

    private void pinSheet() {
        NeoSheet s = new NeoSheet(this, "PIN baru");
        s.body().addView(Ui.label(this, "PIN 4 angka"));
        EditText a = pinField();
        s.body().addView(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.body().addView(Ui.label(this, "Ulangi PIN"));
        EditText b = pinField();
        s.body().addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.addButton("Simpan PIN", 0, null);
        s.body().getChildAt(s.body().getChildCount() - 1).setOnClickListener(v -> {
            String p = a.getText().toString();
            if (p.length() != 4) {
                a.setError("PIN harus 4 angka");
                return;
            }
            if (!p.equals(b.getText().toString())) {
                b.setError("PIN tidak sama");
                return;
            }
            Prefs.setPin(this, p);
            Lock.markUnlocked();
            Lock.protectPreview(this);
            KurasiWidget.refresh(this);
            s.dismiss();
            toast("PIN dipasang");
            rebuild();
        });
        s.show();
    }

    /** Minta PIN yang sedang dipakai sebelum PIN boleh diubah atau dihapus. */
    private void askPin(Runnable ok) {
        NeoSheet s = new NeoSheet(this, "PIN sekarang");
        s.body().addView(Ui.label(this, "PIN yang sedang dipakai"));
        EditText e = pinField();
        s.body().addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.addButton("Lanjut", 0, null);
        s.body().getChildAt(s.body().getChildCount() - 1).setOnClickListener(v -> {
            String pin = e.getText().toString();
            if (pin.length() != 4) {
                e.setError("PIN harus 4 angka");
                return;
            }
            long wait = Prefs.pinWaitMs(this);
            if (wait > 0) {
                e.setError("Terlalu sering salah. Tunggu " + (wait + 999) / 1000 + " detik.");
                return;
            }
            if (!Prefs.checkPin(this, pin)) {
                Prefs.pinFailed(this);
                e.setText("");
                e.setError("PIN salah");
                return;
            }
            Prefs.pinSucceeded(this);
            s.dismiss();
            ok.run();
        });
        s.show();
    }

    private EditText pinField() {
        EditText e = new EditText(this, null, 0, R.style.Neo_Input);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        e.setGravity(Gravity.CENTER);
        e.setTextSize(24);
        return e;
    }

    // ---------------------------------------------------------- DATA

    private void share(File f, String mime, String chooser) {
        share(f, mime, chooser, null);
    }

    /** [chosen] (boleh null) dipanggil sistem setelah pengguna memilih tujuan berbagi. */
    private void share(File f, String mime, String chooser, IntentSender chosen) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        Intent send = new Intent(Intent.ACTION_SEND).setType(mime)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, chooser, chosen));
    }

    private File shareFile(String name, String text) throws Exception {
        File dir = new File(getCacheDir(), "share");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    private void exportCsv() {
        try {
            share(shareFile("kurasi_export.csv", CsvExport.build(Repo.get(this))), "text/csv", "Ekspor CSV");
        } catch (Exception e) {
            toast("Gagal mengekspor");
        }
    }

    private void reportSheet() {
        // pilihan yang disorot mengikuti tombol mata
        boolean hidden = Prefs.hideValue(this);
        new NeoSheet(this, "Laporan PDF")
                .addButton("Dengan nilai rupiah", hidden ? 1 : 0, () -> exportReport(true))
                .addButton("Tanpa nilai rupiah", hidden ? 0 : 1, () -> exportReport(false))
                .show();
    }

    /** Dibuat di thread latar karena memuat semua foto. */
    private void exportReport(boolean withMoney) {
        toast("Menyiapkan laporan…");
        new Thread(() -> {
            try {
                File dir = new File(getCacheDir(), "share");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, "kurasi_laporan.pdf");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    ReportPdf.write(this, out, withMoney);
                }
                runOnUiThread(() -> {
                    if (!isFinishing()) share(f, "application/pdf", "Laporan koleksi");
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuat laporan"));
            }
        }).start();
    }

    /** Cadangan ZIP (data + foto). Disalin di thread latar karena foto bisa banyak. */
    private void exportBackup() {
        toast("Menyiapkan cadangan…");
        new Thread(() -> {
            try {
                File f = Backup.write(this);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    PendingIntent chosen = PendingIntent.getBroadcast(this, 0,
                            new Intent(this, BackupSharedReceiver.class),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    share(f, "application/zip", "Cadangan Kurasi", chosen.getIntentSender());
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuat cadangan"));
            }
        }).start();
    }

    // ---------------------------------------------------------- CADANGAN OTOMATIS

    private String autoBackupStatus() {
        if (Prefs.autoBackupFolder(this).isEmpty()) {
            return "Simpan cadangan ZIP ke folder pilihanmu seminggu sekali, tanpa perlu diingat.";
        }
        String name = Prefs.autoBackupFolderName(this);
        String where = name.isEmpty() ? "folder pilihan" : "folder " + name;
        long done = Prefs.autoBackupAt(this), failed = Prefs.autoBackupFailedAt(this);
        if (failed > 0) {
            return "Gagal menulis ke " + where + " pada " + Fmt.date(failed) + ". Ketuk untuk memilih ulang.";
        }
        return "Ke " + where + ". " + (done > 0 ? "Terakhir " + Fmt.date(done) + "."
                : Repo.get(this).firstItemAt() > 0 ? "Belum ada cadangan tersimpan."
                : "Cadangan pertama dibuat setelah ada item.");
    }

    private void autoBackupSheet(boolean on) {
        NeoSheet s = new NeoSheet(this, "Cadangan otomatis");
        TextView info = new TextView(this, null, 0, R.style.Neo_Body);
        info.setText("Pilih atau buat folder, misalnya Documents/Kurasi. Yang disimpan " + AutoBackup.KEEP
                + " cadangan terbaru. Berkasnya tidak dikunci PIN, jadi bisa dibuka siapa pun yang bisa membuka folder itu.");
        info.setTextSize(14);
        s.body().addView(info);
        if (on) {
            s.addButton("Cadangkan sekarang", 0, () -> runAutoBackup())
                    .addButton("Ganti folder", 1, this::chooseBackupFolder)
                    .addButton("Matikan", 2, this::stopAutoBackup);
        } else {
            s.addButton("Pilih folder", 0, this::chooseBackupFolder)
                    .addButton("Batal", 1, null);
        }
        s.show();
    }

    private void chooseBackupFolder() {
        try {
            pickBackupFolder.launch(null);
        } catch (android.content.ActivityNotFoundException e) {
            toast("HP ini tidak punya pemilih folder");
        }
    }

    private void useBackupFolder(Uri uri) {
        String old = Prefs.autoBackupFolder(this);
        try {
            getContentResolver().takePersistableUriPermission(uri, FOLDER_ACCESS);
        } catch (SecurityException e) {
            toast("Folder itu tidak bisa dipakai. Pilih folder lain.");
            return;
        }
        if (!old.equals(uri.toString())) releaseFolder(old);
        Prefs.setAutoBackupFolder(this, uri.toString(), AutoBackup.folderName(this, uri));
        rebuild();
        runAutoBackup();
    }

    private void stopAutoBackup() {
        releaseFolder(Prefs.autoBackupFolder(this));
        Prefs.setAutoBackupFolder(this, "", "");
        toast("Cadangan otomatis dimatikan. Berkas yang sudah ada tidak dihapus.");
        rebuild();
    }

    private void releaseFolder(String folder) {
        if (folder.isEmpty()) return;
        try {
            getContentResolver().releasePersistableUriPermission(Uri.parse(folder), FOLDER_ACCESS);
        } catch (SecurityException ignored) {
            // izinnya sudah dicabut sistem
        }
    }

    private void runAutoBackup() {
        toast("Menyiapkan cadangan…");
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            AutoBackup.Outcome outcome = AutoBackup.run(app);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                rebuild();
                toast(outcome == AutoBackup.Outcome.SAVED ? "Cadangan tersimpan"
                        : outcome == AutoBackup.Outcome.EMPTY ? "Belum ada item untuk dicadangkan"
                        : "Gagal menulis ke folder itu");
            });
        }).start();
    }

    /** Baca isinya dulu, supaya salah pilih berkas ketahuan sebelum data diganti. */
    private void previewRestore(Uri uri) {
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Berkas tidak bisa dibuka");
                Backup.Summary summary = Backup.peek(in);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) confirmRestore(uri, summary);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("File cadangan tidak valid"));
            }
        }).start();
    }

    private void confirmRestore(Uri uri, Backup.Summary summary) {
        Repo repo = Repo.get(this);
        TextView info = new TextView(this, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText("Isi cadangan" + (summary.createdAt > 0 ? " (dibuat " + Fmt.date(summary.createdAt) + ")" : "")
                + ": " + summary.items + " item di " + summary.collections + " koleksi"
                + (summary.trash > 0 ? ", " + summary.trash + " di tempat sampah" : "") + ".\n\nData di HP sekarang: "
                + repo.items(0, null, null).size() + " item di " + repo.collections().size()
                + " koleksi. Semuanya akan diganti.");
        NeoSheet sheet = new NeoSheet(this, "Pulihkan data?");
        sheet.body().addView(info);
        sheet.addButton("Ya, ganti semua data", 2, () -> {
                    toast("Memulihkan data…");
                    new Thread(() -> {
                        try (InputStream in = getContentResolver().openInputStream(uri)) {
                            if (in == null) throw new java.io.IOException("Berkas tidak bisa dibuka");
                            int photos = Backup.read(this, in);
                            // data sekarang sama dengan berkas cadangan itu
                            Prefs.setLastBackup(this, System.currentTimeMillis());
                            runOnUiThread(() -> {
                                rebuild();
                                KurasiWidget.refresh(this);
                                toast(photos > 0 ? "Data dan " + photos + " foto dipulihkan" : "Data dipulihkan");
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> toast("File cadangan tidak valid"));
                        }
                    }).start();
                })
                .addButton("Batal", 1, null)
                .show();
    }
}
