package id.kurasi.app.ui;

import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.widget.KurasiWidget;

/** Banyak foto dari galeri jadi banyak kartu sekaligus; nama dan harga diisi singkat, sisanya dilengkapi nanti. */
public class BatchAddActivity extends ScrollScreenActivity {
    /** Batas foto sekali pilih, sama dengan batas pemilih foto Android yang wajar untuk satu layar. */
    static final int MAX = 30;

    private static final class Entry {
        String path;
        String name = "";
        long price;
    }

    private final List<Entry> entries = new ArrayList<>();
    private long collectionId;
    private boolean wishlist, busy, saved;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<PickVisualMediaRequest> pick = registerForActivityResult(
            new ActivityResultContracts.PickMultipleVisualMedia(MAX), this::importAll);

    @Override
    protected String screenTitle() {
        return "Tambah banyak";
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        guardBack(() -> !entries.isEmpty());
    }

    @Override
    protected void onBackTapped() {
        closeOrAsk(() -> !entries.isEmpty());
    }

    @Override
    protected void build() {
        List<Collection> cols = Repo.get(this).collections();
        if (cols.isEmpty()) {
            finish();
            return;
        }
        boolean known = false;
        for (Collection c : cols) if (c.id == collectionId) known = true;
        if (!known) collectionId = cols.get(0).id;

        TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
        intro.setText("Pilih sampai " + MAX + " foto, tiap foto jadi satu kartu. Isi nama dan harga seperlunya; "
                + "detail lain bisa dilengkapi nanti dari kartunya.");
        intro.setTextSize(14);
        content.addView(intro, wrapTop(16));

        content.addView(Ui.label(this, "Masuk ke koleksi"));
        FlowLayout colRow = new FlowLayout(this);
        for (Collection c : cols) {
            colRow.addView(Ui.chip(this, c.name, c.id == collectionId, v -> {
                collectionId = c.id;
                rebuild();
            }));
        }
        content.addView(colRow);
        content.addView(Ui.label(this, "Sebagai"));
        FlowLayout status = new FlowLayout(this);
        status.addView(Ui.chip(this, "Barang dimiliki", !wishlist, v -> {
            wishlist = false;
            rebuild();
        }));
        status.addView(Ui.chip(this, "Wishlist", wishlist, v -> {
            wishlist = true;
            rebuild();
        }));
        content.addView(status);

        if (entries.size() < MAX) {
            content.addView(Ui.button(this, busy ? "Menyalin foto..." : entries.isEmpty() ? "Pilih foto"
                    : "Tambah foto lagi", 1, v -> {
                if (busy) return;
                pick.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            }), Ui.fullWidth(this, 54, 16));
        }

        for (int i = 0; i < entries.size(); i++) content.addView(row(entries.get(i), i), wrapTop(10));

        if (!entries.isEmpty()) {
            content.addView(Ui.button(this, "Simpan " + entries.size() + " kartu", 0, v -> saveAll()),
                    Ui.fullWidth(this, 56, 16));
        }
    }

    private LinearLayout row(Entry e, int index) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, Neo.PAPER, 16));
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.addView(Ui.thumb(this, e.path), new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText name = field("Nama barang " + (index + 1), e.name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.addTextChangedListener(watch(() -> e.name = name.getText().toString().trim()));
        fields.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        EditText price = field(wishlist ? "Harga sekarang" : "Harga beli", e.price == 0 ? ""
                : String.format(new Locale("id", "ID"), "%,d", e.price), InputType.TYPE_CLASS_NUMBER);
        price.addTextChangedListener(new MoneyWatcher(price, () -> e.price = Fmt.parseMoney(price.getText())));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        pl.topMargin = dp(6);
        fields.addView(price, pl);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        fl.setMarginStart(dp(10));
        row.addView(fields, fl);
        TextView remove = Ui.chip(this, "Buang", false, v -> {
            entries.remove(e);
            new File(e.path).delete();
            rebuild();
        });
        remove.setContentDescription("Buang foto " + (index + 1));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.setMarginStart(dp(8));
        row.addView(remove, rl);
        return row;
    }

    private EditText field(String hint, String value, int type) {
        EditText e = new EditText(this, null, 0, R.style.Neo_Input);
        e.setHint(hint);
        e.setInputType(type);
        e.setText(value);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        return e;
    }

    private static TextWatcher watch(Runnable r) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                r.run();
            }
        };
    }

    /** Foto disalin ke penyimpanan aplikasi di latar belakang, lalu daftar dibangun ulang sekali. */
    private void importAll(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) return;
        int room = MAX - entries.size();
        List<Uri> wanted = new ArrayList<>(uris.subList(0, Math.min(room, uris.size())));
        busy = true;
        rebuild();
        io.execute(() -> {
            List<String> paths = new ArrayList<>();
            int failed = 0;
            for (Uri u : wanted) {
                try {
                    paths.add(ImageStore.importUri(this, u));
                } catch (Exception ex) {
                    failed++;
                }
            }
            int lost = failed, cut = uris.size() - wanted.size();
            runOnUiThread(() -> {
                busy = false;
                if (isFinishing() || isDestroyed()) {
                    for (String p : paths) new File(p).delete();
                    return;
                }
                for (String p : paths) {
                    Entry e = new Entry();
                    e.path = p;
                    entries.add(e);
                }
                if (lost > 0) toast(lost + " foto tidak bisa dibaca");
                else if (cut > 0) toast("Hanya " + MAX + " foto yang dipakai");
                rebuild();
            });
        });
    }

    private void saveAll() {
        if (busy || entries.isEmpty()) return;
        long now = System.currentTimeMillis();
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            Item it = new Item();
            it.collectionId = collectionId;
            it.name = e.name.isEmpty() ? "Barang baru " + (i + 1) : e.name;
            it.photo = e.path;
            it.price = e.price;
            it.status = wishlist ? Models.S_WISHLIST : Models.S_OWNED;
            it.acquiredAt = wishlist ? 0 : now;
            items.add(it);
        }
        int n = Repo.get(this).saveAll(items);
        saved = true;
        KurasiWidget.refresh(this);
        toast(n + " kartu dibuat. Lengkapi detailnya dari tiap kartu.");
        entries.clear();
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
        // foto yang batal disimpan tidak dibiarkan memenuhi penyimpanan
        if (!saved && isFinishing()) for (Entry e : entries) new File(e.path).delete();
    }
}
