package id.kurasi.app.ui;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Progress;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.ProgressCompare;
import id.kurasi.app.util.Span;

/**
 * Foto perkembangan satu barang dari waktu ke waktu, misalnya tanaman yang tumbuh atau sepatu yang mulai aus,
 * dengan gambar sebelum dan sesudah yang bisa dibagikan.
 */
public class ProgressActivity extends ScrollScreenActivity {
    public static final String EXTRA_ID = "id";
    private static final String STATE_CAMERA = "camera", STATE_BEFORE = "before", STATE_AFTER = "after";
    private static final long DAY = 24L * 3600 * 1000;

    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();
    private Item item;
    private File pendingCamera;
    /** Id foto yang dibandingkan; 0 = otomatis (terlama dan terbaru). */
    private long beforeId, afterId;
    private Bitmap compare;
    private int ticket;

    private final ActivityResultLauncher<PickVisualMediaRequest> pick = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                io.execute(() -> {
                    try {
                        String path = ImageStore.importUri(this, uri);
                        runOnUiThread(() -> added(path));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("Gagal membuka foto"));
                    }
                });
            });
    private final ActivityResultLauncher<Uri> take = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (!ok || pendingCamera == null) return;
                final File f = pendingCamera;
                io.execute(() -> {
                    try {
                        ImageStore.normalizeInPlace(f);
                        runOnUiThread(() -> added(f.getAbsolutePath()));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("Gagal menyimpan foto"));
                    }
                });
            });
    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) launchCamera();
                else toast("Izin kamera ditolak. Aktifkan lewat Pengaturan HP, atau pilih foto dari Galeri.");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String camera = savedInstanceState.getString(STATE_CAMERA);
            if (camera != null) pendingCamera = new File(camera);
            beforeId = savedInstanceState.getLong(STATE_BEFORE);
            afterId = savedInstanceState.getLong(STATE_AFTER);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pendingCamera != null) out.putString(STATE_CAMERA, pendingCamera.getAbsolutePath());
        out.putLong(STATE_BEFORE, beforeId);
        out.putLong(STATE_AFTER, afterId);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    @Override
    protected String screenTitle() {
        return "Perkembangan";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        item = repo.item(getIntent().getLongExtra(EXTRA_ID, 0));
        if (item == null) {
            finish();
            return;
        }
        List<Progress> photos = repo.progressOf(item.id);

        TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
        intro.setText(photos.isEmpty()
                ? "Foto " + item.name + " secara berkala, misalnya sebulan sekali, lalu lihat perubahannya. "
                + "Cocok untuk tanaman yang tumbuh atau barang yang dirawat."
                : photos.size() == 1 ? item.name + " · 1 foto. Tambahkan foto berikutnya nanti untuk melihat perubahannya."
                : item.name + " · " + photos.size() + " foto dalam " + Span.days(
                (photos.get(photos.size() - 1).takenAt - photos.get(0).takenAt) / DAY) + ".");
        intro.setTextSize(14);
        content.addView(intro, wrapTop(14));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setBaselineAligned(false);
        buttons.addView(Ui.oneLine(Ui.button(this, "Kamera", 0, v -> openCamera())),
                new LinearLayout.LayoutParams(0, dp(54), 1));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, dp(54), 1);
        gl.setMarginStart(dp(10));
        buttons.addView(Ui.oneLine(Ui.button(this, "Galeri", 1, v -> pick.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()))), gl);
        content.addView(buttons, wrapTop(14));
        buildReminder(photos);

        if (photos.size() >= 2) buildCompare(photos);

        if (!photos.isEmpty()) {
            content.addView(Ui.label(this, "Semua foto · ketuk untuk mengatur"));
            for (int i = photos.size() - 1; i >= 0; i--) content.addView(photoRow(photos, photos.get(i)), wrapTop(10));
        }
    }

    /** Pilihan pengingat foto berikutnya; dihitung dari foto terakhir. */
    private void buildReminder(List<Progress> photos) {
        content.addView(Ui.label(this, "Ingatkan foto lagi"));
        id.kurasi.app.ui.view.FlowLayout row = new id.kurasi.app.ui.view.FlowLayout(this);
        int[] options = {0, 7, 14, 30, 90};
        for (int d : options) {
            row.addView(Ui.chip(this, d == 0 ? "Mati" : id.kurasi.app.util.CareDue.every(d), item.progressEvery == d, v -> {
                Repo.get(this).setProgressEvery(item.id, d);
                item.progressEvery = d;
                toast(d == 0 ? "Pengingat foto dimatikan" : "Diingatkan " + id.kurasi.app.util.CareDue.every(d)
                        + (photos.isEmpty() ? " setelah foto pertama" : " sejak foto terakhir"));
                rebuild();
            }));
        }
        content.addView(row);
        if (item.progressEvery > 0 && !photos.isEmpty()) {
            long due = photos.get(photos.size() - 1).takenAt + item.progressEvery * DAY;
            int left = id.kurasi.app.util.CareDue.daysLeft(due, System.currentTimeMillis(), java.util.TimeZone.getDefault());
            TextView next = new TextView(this, null, 0, R.style.Neo_Label);
            next.setText(("Foto berikutnya " + id.kurasi.app.util.CareDue.when(left)).toUpperCase(java.util.Locale.ROOT));
            content.addView(next, wrapTop(8));
        }
    }

    private Progress byId(List<Progress> photos, long id, Progress fallback) {
        for (Progress p : photos) if (p.id == id) return p;
        return fallback;
    }

    private void buildCompare(List<Progress> photos) {
        Progress before = byId(photos, beforeId, photos.get(0));
        Progress after = byId(photos, afterId, photos.get(photos.size() - 1));
        if (before.id == after.id) after = photos.get(photos.size() - 1) == before ? photos.get(0) : photos.get(photos.size() - 1);
        // sebelum selalu yang lebih lama
        if (before.takenAt > after.takenAt) {
            Progress t = before;
            before = after;
            after = t;
        }
        content.addView(Ui.label(this, "Sebelum dan sesudah"));
        ImageView preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setBackground(Neo.flat(this, Neo.STAGE, 16));
        preview.setClipToOutline(true);
        preview.setMinimumHeight(dp(200));
        preview.setContentDescription("Perbandingan foto " + Fmt.date(before.takenAt) + " dan " + Fmt.date(after.takenAt));
        content.addView(preview, wrapTop(0));

        int mine = ++ticket;
        compare = null;
        final Progress b = before, a = after;
        io.execute(() -> {
            Bitmap pb = ImageStore.load(b.path, 1000), pa = ImageStore.load(a.path, 1000);
            Bitmap out = pb == null || pa == null ? null
                    : ProgressCompare.build(this, item.name, pb, b.takenAt, pa, a.takenAt);
            runOnUiThread(() -> {
                if (mine != ticket || isFinishing() || isDestroyed()) return;
                compare = out;
                if (out != null) preview.setImageBitmap(out);
            });
        });
        content.addView(Ui.button(this, "Bagikan perbandingan", 0, v -> {
            if (compare == null) {
                toast("Sebentar, gambarnya sedang dibuat");
                return;
            }
            CardShare.sharePng(this, compare, "perkembangan_" + item.code + ".png",
                    item.name + ": perkembangan dalam " + Span.days((a.takenAt - b.takenAt) / DAY), "Bagikan perbandingan");
        }), Ui.fullWidth(this, 56, 12));
    }

    private View photoRow(List<Progress> photos, Progress p) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, Neo.PAPER, 16));
        row.setPadding(dp(8), dp(8), dp(12), dp(8));
        row.setOnClickListener(v -> manage(photos, p));
        row.addView(Ui.thumb(this, p.path), new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView date = new TextView(this, null, 0, R.style.Neo_Body);
        date.setText(Fmt.date(p.takenAt));
        date.setTextSize(15);
        info.addView(date);
        long since = (p.takenAt - photos.get(0).takenAt) / DAY;
        String meta = p == photos.get(0) ? "foto pertama" : Span.days(since) + " sejak foto pertama";
        TextView m = new TextView(this, null, 0, R.style.Neo_Label);
        m.setText(meta.toUpperCase(Locale.ROOT));
        m.setTextSize(10);
        info.addView(m);
        if (!p.note.isEmpty()) {
            TextView note = new TextView(this, null, 0, R.style.Neo_Body);
            note.setText(p.note);
            note.setTextSize(13);
            info.addView(note);
        }
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(12));
        row.addView(info, il);
        return row;
    }

    private void manage(List<Progress> photos, Progress p) {
        NeoSheet s = new NeoSheet(this, Fmt.date(p.takenAt));
        EditText note = new EditText(this, null, 0, R.style.Neo_Input);
        note.setHint("Catatan, misalnya daun baru keluar");
        note.setText(p.note);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        s.body().addView(Ui.label(this, "Catatan"));
        s.body().addView(note);
        long[] at = {p.takenAt};
        TextView date = Ui.button(this, Fmt.date(p.takenAt), 1, null);
        date.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(at[0]);
            DatePickerDialog dlg = new DatePickerDialog(this, (dp, y, mo, d) -> {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(at[0]);
                c.set(y, mo, d);
                at[0] = Math.min(c.getTimeInMillis(), System.currentTimeMillis());
                date.setText(Fmt.date(at[0]).toUpperCase(Locale.ROOT));
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
            dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
            dlg.show();
        });
        s.body().addView(Ui.label(this, "Tanggal foto"));
        s.body().addView(date, Ui.fullWidth(this, 50, 0));
        s.addButton("Simpan", 0, () -> {
            Repo.get(this).updateProgress(p.id, at[0], note.getText().toString());
            rebuild();
        });
        if (photos.size() >= 2) {
            s.addButton("Jadikan foto sebelum", 1, () -> {
                beforeId = p.id;
                if (afterId == p.id) afterId = 0;
                rebuild();
            });
            s.addButton("Jadikan foto sesudah", 1, () -> {
                afterId = p.id;
                if (beforeId == p.id) beforeId = 0;
                rebuild();
            });
        }
        s.addButton("Lihat besar", 1, () -> view(p.path));
        s.addButton("Hapus foto ini", 2, () -> {
            Repo.get(this).deleteProgress(p.id);
            if (beforeId == p.id) beforeId = 0;
            if (afterId == p.id) afterId = 0;
            toast("Foto dihapus");
            rebuild();
        });
        s.show();
    }

    private void view(String path) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", new File(path));
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            toast("Tidak bisa membuka foto");
        }
    }

    private void added(String path) {
        if (isFinishing() || isDestroyed()) return;
        // setelah aplikasi sempat ditutup Android saat kamera terbuka, hasilnya datang sebelum build()
        if (item == null) item = Repo.get(this).item(getIntent().getLongExtra(EXTRA_ID, 0));
        if (item == null) return;
        Repo.get(this).addProgress(item.id, path, System.currentTimeMillis(), "");
        // pengingat foto yang masih tampil sudah terjawab
        androidx.core.app.NotificationManagerCompat.from(this).cancel((int) (90_000 + item.id));
        // foto baru langsung jadi pembanding "sesudah"
        afterId = 0;
        toast("Foto perkembangan ditambahkan");
        rebuild();
    }

    private void openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else {
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCamera() {
        pendingCamera = ImageStore.newPhotoFile(this);
        take.launch(FileProvider.getUriForFile(this, getPackageName() + ".files", pendingCamera));
    }
}
