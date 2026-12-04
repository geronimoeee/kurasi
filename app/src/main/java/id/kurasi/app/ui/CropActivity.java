package id.kurasi.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.ui.view.CropView;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;

/** Potong foto barang. Hasilnya berkas baru; foto asal tidak diubah. */
public class CropActivity extends BaseActivity {
    static final String EXTRA_PATH = "path";

    /** Buka layar potong untuk foto [path]. */
    static Intent open(Context c, String path) {
        return new Intent(c, CropActivity.class).putExtra(EXTRA_PATH, path);
    }

    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean saving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_PATH);
        Bitmap photo = path == null ? null : ImageStore.load(path, 1600);
        if (photo == null) {
            toast("Foto tidak bisa dibuka");
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Neo.STAGE);
        root.setPadding(dp(20), dp(16), dp(20), dp(20));

        TextView title = new TextView(this, null, 0, R.style.Neo_Display);
        title.setText("POTONG FOTO");
        title.setTextSize(26);
        title.setTextColor(Neo.STAGE_TEXT);
        root.addView(title);
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setText("GESER BINGKAI ATAU TARIK SUDUTNYA");
        hint.setTextColor(Neo.STAGE_MUTED);
        root.addView(hint);

        CropView crop = new CropView(this, photo);
        // bingkai kotak sama dengan bingkai foto kartu di Binder
        crop.setRatio(1f);

        LinearLayout ratios = new LinearLayout(this);
        ratios.setGravity(Gravity.CENTER_VERTICAL);
        String[] names = {"Kotak", "3:4", "4:3", "Bebas"};
        float[] values = {1f, 3f / 4f, 4f / 3f, 0f};
        List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView chip = Ui.chip(this, names[i], i == 0, null);
            chip.setOnClickListener(v -> {
                for (int k = 0; k < chips.size(); k++) chips.get(k).setSelected(k == index);
                crop.setRatio(values[index]);
            });
            chips.add(chip);
            ratios.addView(chip);
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = dp(12);
        root.addView(ratios, rl);

        root.addView(crop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setBaselineAligned(false);
        buttons.addView(Ui.oneLine(Ui.button(this, "Batal", 1, v -> finish())), new LinearLayout.LayoutParams(0, dp(56), 1));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, dp(56), 1);
        sl.setMarginStart(dp(12));
        View save = Ui.oneLine(Ui.button(this, "Pakai potongan", 0, v -> save(path, crop)));
        buttons.addView(save, sl);
        root.addView(buttons);
        setContentView(root);
    }

    private void save(String path, CropView crop) {
        if (saving) return;
        saving = true;
        android.graphics.RectF frac = crop.fraction();
        io.execute(() -> {
            try {
                String out = ImageStore.cropped(this, path, frac);
                runOnUiThread(() -> {
                    setResult(RESULT_OK, new Intent().putExtra(EXTRA_PATH, out));
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    saving = false;
                    toast("Gagal memotong foto");
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
