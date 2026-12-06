package id.kurasi.app.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import id.kurasi.app.R;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Backup;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.util.Transfer;

/**
 * Pindah ke HP baru lewat Wi-Fi yang sama. HP lama menampilkan QR, HP baru memindainya lalu menerima seluruh
 * koleksi beserta fotonya, dan memulihkannya dengan pratinjau yang sama seperti cadangan biasa.
 */
public class MoveActivity extends ScrollScreenActivity {
    /** Isi QR pindah HP yang sudah dipindai di halaman Scan; langsung menyambung. */
    static final String EXTRA_TICKET = "ticket";
    /** Batas menunggu HP baru, supaya sambungan tidak dibiarkan terbuka. */
    private static final long WAIT_MS = 10 * 60 * 1000L;

    private enum Mode { CHOOSE, SEND, RECEIVE }

    private Mode mode = Mode.CHOOSE;
    /** Pesan keadaan terakhir; ikut dibangun ulang bersama layar. */
    private String status = "";
    private boolean working;
    private Bitmap qr;
    private String address = "";
    private Transfer.Server server;
    private DecoratedBarcodeView scanner;
    private TextView statusView;
    private boolean asked;

    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) toast("Pindai QR butuh izin kamera. Bisa juga pilih gambar QR dari galeri.");
                rebuild();
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickQr = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) decodeImage(uri);
            });

    @Override
    protected String screenTitle() {
        return "Pindah HP";
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Transfer.Ticket t = Transfer.Ticket.parse(getIntent().getStringExtra(EXTRA_TICKET));
        if (t != null && savedInstanceState == null) {
            mode = Mode.RECEIVE;
            receive(t);
        }
    }

    @Override
    protected void build() {
        statusView = null;
        scanner = null;
        switch (mode) {
            case SEND: buildSend(); break;
            case RECEIVE: buildReceive(); break;
            default: buildChoose();
        }
    }

    private void buildChoose() {
        TextView intro = body("Pindahkan seluruh koleksi, foto, riwayat, dan tempat sampah ke HP lain. Kedua HP harus "
                + "tersambung ke Wi-Fi yang sama, atau HP baru tersambung ke hotspot HP lama. Tidak butuh internet.");
        content.addView(intro, wrapTop(16));
        content.addView(Ui.button(this, "Kirim dari HP ini", 0, v -> startSend()), Ui.fullWidth(this, 58, 18));
        content.addView(body("Pilih ini di HP lama. HP ini akan menampilkan QR."), wrapTop(6));
        content.addView(Ui.button(this, "Terima di HP ini", 1, v -> {
            mode = Mode.RECEIVE;
            status = "";
            rebuild();
        }), Ui.fullWidth(this, 58, 18));
        content.addView(body("Pilih ini di HP baru, lalu pindai QR di HP lama. Semua data di HP ini akan diganti."),
                wrapTop(6));
    }

    // ------------------------------------------------------------ HP lama

    private void startSend() {
        if (Repo.get(this).isEmpty()) {
            toast("Belum ada barang untuk dikirim");
            return;
        }
        String ip = Transfer.localIp();
        mode = Mode.SEND;
        if (ip == null) {
            status = "HP ini belum tersambung ke Wi-Fi. Sambungkan ke Wi-Fi yang sama dengan HP baru, atau nyalakan "
                    + "hotspot lalu sambungkan HP baru ke hotspot itu.";
            qr = null;
            rebuild();
            return;
        }
        byte[] key = Transfer.newKey();
        try {
            server = new Transfer.Server(key);
        } catch (java.io.IOException e) {
            status = "Sambungan tidak bisa dibuka. Coba lagi sebentar lagi.";
            rebuild();
            return;
        }
        Transfer.Ticket ticket = new Transfer.Ticket(ip, server.port(), key);
        qr = QrUtil.bitmap(ticket.encode(), 640);
        address = ip + ":" + server.port();
        status = "Menunggu HP baru memindai QR ini…";
        working = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        rebuild();
        Transfer.Server running = server;
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            String result;
            try {
                boolean sent = running.serve(out -> Backup.writeTo(app, out), WAIT_MS,
                        total -> show("Mengirim " + Transfer.size(total) + "…"));
                result = sent ? "Terkirim. Lanjutkan di HP baru: periksa isinya, lalu pilih Ya, ganti semua data."
                        : "Waktu menunggu habis. Ketuk Mulai lagi untuk membuat QR baru.";
            } catch (Exception e) {
                result = "Pengiriman terputus. Pastikan kedua HP tetap di Wi-Fi yang sama, lalu mulai lagi.";
            }
            running.close();
            String done = result;
            runOnUiThread(() -> {
                if (running != server) return;
                working = false;
                qr = null;
                status = done;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (!isFinishing() && !isDestroyed()) rebuild();
            });
        }).start();
    }

    private void buildSend() {
        if (qr != null) {
            content.addView(body("Di HP baru, buka Kurasi lalu Pengaturan, Pindah ke HP baru, Terima di HP ini. "
                    + "Pindai QR ini. Biarkan layar ini terbuka sampai selesai."), wrapTop(16));
            FrameLayout frame = new FrameLayout(this);
            // QR selalu di atas putih dengan tepi lega, juga di tema gelap, supaya mudah terbaca kamera
            frame.setBackground(Neo.flat(this, 0xFFFFFFFF, 18));
            frame.setPadding(dp(18), dp(18), dp(18), dp(18));
            ImageView img = new ImageView(this);
            img.setImageBitmap(qr);
            img.setContentDescription("QR untuk pindah HP");
            frame.addView(img, new FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            fl.gravity = Gravity.CENTER_HORIZONTAL;
            fl.topMargin = dp(16);
            content.addView(frame, fl);
            TextView where = new TextView(this, null, 0, R.style.Neo_Label);
            where.setText(("Alamat " + address + " · QR berlaku sekali").toUpperCase(Locale.ROOT));
            where.setGravity(Gravity.CENTER);
            content.addView(where, wrapTop(8));
        }
        statusView = body(status);
        content.addView(statusView, wrapTop(14));
        if (!working) {
            content.addView(Ui.button(this, "Mulai lagi", 0, v -> startSend()), Ui.fullWidth(this, 56, 16));
            content.addView(Ui.button(this, "Kembali", 1, v -> {
                mode = Mode.CHOOSE;
                rebuild();
            }), Ui.fullWidth(this, 54, 10));
        }
    }

    // ------------------------------------------------------------ HP baru

    private void buildReceive() {
        if (!working) {
            content.addView(body("Pindai QR di layar HP lama. Pastikan kedua HP di Wi-Fi yang sama."), wrapTop(16));
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                scanner = new DecoratedBarcodeView(this);
                scanner.setStatusText("");
                scanner.getBarcodeView().setDecoderFactory(new com.journeyapps.barcodescanner.DefaultDecoderFactory(
                        Collections.singletonList(BarcodeFormat.QR_CODE)));
                scanner.decodeContinuous(result -> onScanned(result.getText()));
                scanner.setBackground(Neo.flat(this, Neo.INK, 18));
                content.addView(scanner, Ui.fullWidth(this, 320, 14));
            } else {
                content.addView(Ui.button(this, "Izinkan kamera", 0, v -> askCamera.launch(Manifest.permission.CAMERA)),
                        Ui.fullWidth(this, 56, 14));
            }
            content.addView(Ui.button(this, "Pilih gambar QR dari galeri", 1, v -> pickQr.launch(
                    new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build())),
                    Ui.fullWidth(this, 54, 12));
        }
        statusView = body(status);
        content.addView(statusView, wrapTop(14));
        if (!working) {
            content.addView(Ui.button(this, "Kembali", 1, v -> {
                mode = Mode.CHOOSE;
                status = "";
                rebuild();
            }), Ui.fullWidth(this, 54, 12));
        }
    }

    private void onScanned(String text) {
        if (working) return;
        Transfer.Ticket t = Transfer.Ticket.parse(text);
        if (t == null) {
            show("QR ini bukan QR pindah HP dari Kurasi.");
            return;
        }
        receive(t);
    }

    private void receive(Transfer.Ticket t) {
        working = true;
        status = "Menyambung ke HP lama…";
        if (scanner != null) scanner.pause();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (content != null) rebuild();
        File dir = new File(getCacheDir(), "transfer");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File file = new File(dir, "kurasi_pindah.zip");
        new Thread(() -> {
            String error = null;
            try (FileOutputStream out = new FileOutputStream(file)) {
                Transfer.receive(t, out, total -> show("Menerima " + Transfer.size(total) + "…"), 8000);
            } catch (java.net.SocketTimeoutException | java.net.ConnectException e) {
                error = "Tidak bisa tersambung ke HP lama. Pastikan kedua HP di Wi-Fi yang sama dan layar "
                        + "Pindah HP di HP lama masih terbuka.";
            } catch (Exception e) {
                error = e.getMessage() == null ? "Penerimaan gagal. Coba lagi." : e.getMessage();
            }
            String failed = error;
            runOnUiThread(() -> {
                working = false;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (isFinishing() || isDestroyed()) return;
                if (failed != null) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    status = failed;
                    rebuild();
                    return;
                }
                status = "Data diterima. Periksa isinya sebelum mengganti data di HP ini.";
                rebuild();
                RestoreFlow.preview(this, Uri.fromFile(file), () -> {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    finish();
                });
            });
        }).start();
    }

    /** Baca QR dari gambar, misalnya tangkapan layar yang dikirim dari HP lama. */
    private void decodeImage(Uri uri) {
        new Thread(() -> {
            String text = null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight) / opts.inSampleSize > 1600) opts.inSampleSize *= 2;
                Bitmap b;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    b = BitmapFactory.decodeStream(in, null, opts);
                }
                if (b != null) {
                    int w = b.getWidth(), h = b.getHeight();
                    int[] px = new int[w * h];
                    b.getPixels(px, 0, w, 0, 0, w, h);
                    Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
                    hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
                    hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
                    text = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
                            new RGBLuminanceSource(w, h, px))), hints).getText();
                }
            } catch (Exception ignored) {
                // tidak ada QR yang terbaca
            }
            String found = text;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (found == null) show("Tidak ada QR yang terbaca di gambar itu.");
                else onScanned(found);
            });
        }).start();
    }

    // ------------------------------------------------------------ umum

    private TextView body(String text) {
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText(text);
        t.setTextSize(14);
        return t;
    }

    /** Ganti pesan keadaan tanpa membangun ulang layar; aman dipanggil dari thread mana pun. */
    private void show(String text) {
        runOnUiThread(() -> {
            status = text;
            if (statusView != null) statusView.setText(text);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (scanner != null) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                scanner.resume();
            }
        } else if (mode == Mode.RECEIVE && !working && !asked
                && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            asked = true;
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (scanner != null) scanner.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (server != null) server.close();
    }

    @Override
    protected void rebuild() {
        if (scanner != null) scanner.pause();
        super.rebuild();
        if (scanner != null && !isFinishing() && getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            scanner.resume();
        }
    }
}
