package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.common.api.OptionalModuleApi;
import com.google.android.gms.common.moduleinstall.InstallStatusListener;
import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallClient;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Hapus latar foto dan baca teks nota dengan ML Kit. Model disediakan Google Play services: diunduh sekali,
 * setelah itu berjalan di HP tanpa mengirim foto ke mana pun. Semua callback dipanggil di thread utama.
 */
public final class Vision {
    private Vision() {}

    /** Hasil yang bisa gagal: [value] terisi kalau berhasil, selain itu [error] berisi pesan untuk pengguna. */
    public interface Done<T> {
        void ok(T value);

        void fail(String message);
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // ------------------------------------------------------------ hapus latar

    /**
     * Potong benda utama dari foto [path]. Hasilnya berkas PNG baru berlatar transparan, sudah dirapatkan ke
     * bendanya. Foto asal tidak diubah.
     */
    public static void cutout(Context c, String path, Consumer<String> progress, Done<String> done) {
        Context app = c.getApplicationContext();
        SubjectSegmenter segmenter = SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder()
                .enableForegroundBitmap().build());
        ready(app, segmenter, progress, () -> WORK.execute(() -> {
            Bitmap src = ImageStore.load(path, 1280);
            if (src == null) {
                post(() -> done.fail("Foto tidak bisa dibuka"));
                return;
            }
            post(() -> segmenter.process(InputImage.fromBitmap(src, 0))
                    .addOnSuccessListener(result -> WORK.execute(() -> {
                        Bitmap fg = result.getForegroundBitmap();
                        Rect box = fg == null ? null : opaqueBounds(fg);
                        if (box == null) {
                            post(() -> done.fail("Tidak ada benda yang jelas di foto ini"));
                            segmenter.close();
                            return;
                        }
                        try {
                            String out = ImageStore.savePng(app, trim(fg, box));
                            post(() -> done.ok(out));
                        } catch (Exception e) {
                            post(() -> done.fail("Gagal menyimpan foto"));
                        }
                        segmenter.close();
                    }))
                    .addOnFailureListener(e -> {
                        segmenter.close();
                        done.fail("Gagal memisahkan benda dari latarnya");
                    }));
        }), closing(segmenter, done));
    }

    /** Teruskan kegagalan ke [done] setelah [client] ditutup, untuk kegagalan sebelum foto sempat diproses. */
    private static <T> Done<T> closing(java.io.Closeable client, Done<T> done) {
        return new Done<T>() {
            @Override
            public void ok(T value) {
                done.ok(value);
            }

            @Override
            public void fail(String message) {
                try {
                    client.close();
                } catch (java.io.IOException ignored) {
                }
                done.fail(message);
            }
        };
    }

    /** Kotak terkecil yang memuat semua piksel tidak transparan, atau null kalau semuanya transparan. */
    static Rect opaqueBounds(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] row = new int[w];
        int left = w, top = h, right = -1, bottom = -1;
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) > 24) {
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    bottom = y;
                }
            }
        }
        return right < 0 ? null : new Rect(left, top, right + 1, bottom + 1);
    }

    /** Potong ke [box] dengan sedikit ruang kosong di sekelilingnya. */
    private static Bitmap trim(Bitmap b, Rect box) {
        int margin = Math.round(Math.max(box.width(), box.height()) * 0.06f);
        int l = Math.max(0, box.left - margin), t = Math.max(0, box.top - margin);
        int r = Math.min(b.getWidth(), box.right + margin), btm = Math.min(b.getHeight(), box.bottom + margin);
        Bitmap out = Bitmap.createBitmap(r - l, btm - t, Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(out).drawBitmap(b, -l, -t, null);
        return out;
    }

    // ------------------------------------------------------------ baca nota

    /** Baca foto nota [path] lalu tebak total, tanggal, dan nama tokonya. */
    public static void readReceipt(Context c, String path, Consumer<String> progress, Done<ReceiptReader.Result> done) {
        Context app = c.getApplicationContext();
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        ready(app, recognizer, progress, () -> WORK.execute(() -> {
            Bitmap src = ImageStore.load(path, 2000);
            if (src == null) {
                post(() -> done.fail("Foto nota tidak bisa dibuka"));
                return;
            }
            post(() -> recognizer.process(InputImage.fromBitmap(src, 0))
                    .addOnSuccessListener(text -> {
                        recognizer.close();
                        List<ReceiptReader.Piece> pieces = new ArrayList<>();
                        for (Text.TextBlock block : text.getTextBlocks()) {
                            for (Text.Line line : block.getLines()) {
                                Rect r = line.getBoundingBox();
                                if (r == null) continue;
                                pieces.add(new ReceiptReader.Piece(line.getText(), r.left, r.top, r.bottom));
                            }
                        }
                        ReceiptReader.Result result = ReceiptReader.read(ReceiptReader.rows(pieces),
                                System.currentTimeMillis(), TimeZone.getDefault());
                        if (result.isEmpty()) done.fail("Tulisan di nota tidak terbaca. Coba foto lebih dekat dan terang.");
                        else done.ok(result);
                    })
                    .addOnFailureListener(e -> {
                        recognizer.close();
                        done.fail("Gagal membaca nota");
                    }));
        }), closing(recognizer, done));
    }

    // ------------------------------------------------------------ label benda

    /** Label paling tidak seyakin ini yang dipakai. */
    private static final float MIN_CONFIDENCE = 0.55f;

    /** Kenali benda di foto [path]. Hasilnya label bahasa Inggris, urut dari yang paling yakin. */
    public static void labels(Context c, String path, Consumer<String> progress, Done<List<String>> done) {
        Context app = c.getApplicationContext();
        ImageLabeler labeler = ImageLabeling.getClient(new ImageLabelerOptions.Builder()
                .setConfidenceThreshold(MIN_CONFIDENCE).build());
        ready(app, labeler, progress, () -> WORK.execute(() -> {
            Bitmap src = ImageStore.load(path, 640);
            if (src == null) {
                post(() -> done.fail("Foto tidak bisa dibuka"));
                labeler.close();
                return;
            }
            post(() -> labeler.process(InputImage.fromBitmap(src, 0))
                    .addOnSuccessListener(found -> {
                        labeler.close();
                        List<String> out = new ArrayList<>();
                        for (ImageLabel l : found) out.add(l.getText());
                        done.ok(out);
                    })
                    .addOnFailureListener(e -> {
                        labeler.close();
                        done.fail("Gagal mengenali isi foto");
                    }));
        }), closing(labeler, done));
    }

    // ------------------------------------------------------------ model

    /** Batas menunggu unduhan model. Tanpa internet, Play services menunda unduhan tanpa kabar. */
    private static final long DOWNLOAD_WAIT_MS = 45_000;

    /**
     * Pastikan model [api] sudah ada di HP. Kalau belum, minta Play services mengunduhnya dulu.
     * [go] atau [done].fail dipanggil tepat sekali.
     */
    private static void ready(Context c, OptionalModuleApi api, Consumer<String> progress, Runnable go, Done<?> done) {
        ModuleInstallClient client = ModuleInstall.getClient(c);
        AtomicBoolean settled = new AtomicBoolean();
        client.areModulesAvailable(api)
                .addOnSuccessListener(r -> {
                    if (r.areModulesAvailable()) {
                        go.run();
                        return;
                    }
                    progress.accept("Mengunduh model sekali saja, butuh internet…");
                    InstallStatusListener listener = new InstallStatusListener() {
                        @Override
                        public void onInstallStatusUpdated(ModuleInstallStatusUpdate update) {
                            int state = update.getInstallState();
                            if (state == ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED) {
                                client.unregisterListener(this);
                                if (settled.compareAndSet(false, true)) go.run();
                            } else if (state == ModuleInstallStatusUpdate.InstallState.STATE_FAILED
                                    || state == ModuleInstallStatusUpdate.InstallState.STATE_CANCELED) {
                                client.unregisterListener(this);
                                if (settled.compareAndSet(false, true)) {
                                    done.fail("Model gagal diunduh. Periksa internet, lalu coba lagi.");
                                }
                            }
                        }
                    };
                    client.installModules(ModuleInstallRequest.newBuilder().addApi(api).setListener(listener).build())
                            .addOnSuccessListener(res -> {
                                if (res.areModulesAlreadyInstalled()) {
                                    client.unregisterListener(listener);
                                    if (settled.compareAndSet(false, true)) go.run();
                                }
                            })
                            .addOnFailureListener(e -> {
                                client.unregisterListener(listener);
                                if (settled.compareAndSet(false, true)) done.fail(unavailable());
                            });
                    // unduhan tetap berjalan di latar; percobaan berikutnya langsung memakai model yang sudah ada
                    MAIN.postDelayed(() -> {
                        if (!settled.compareAndSet(false, true)) return;
                        client.unregisterListener(listener);
                        done.fail("Model belum selesai diunduh. Pastikan HP tersambung internet, lalu coba lagi sebentar lagi.");
                    }, DOWNLOAD_WAIT_MS);
                })
                .addOnFailureListener(e -> done.fail(unavailable()));
    }

    private static String unavailable() {
        return "Fitur ini butuh Google Play services, yang tidak tersedia atau perlu diperbarui di HP ini.";
    }

    private static void post(Runnable r) {
        MAIN.post(r);
    }
}
