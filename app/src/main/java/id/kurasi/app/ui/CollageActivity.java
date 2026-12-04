package id.kurasi.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.CollageCard;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.SaleCatalog;
import id.kurasi.app.util.SaleList;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

/** Kolase kartu untuk dibagikan: kartu pilihan dari Binder, atau disusun otomatis dari koleksi. */
public class CollageActivity extends ScrollScreenActivity {
    static final String EXTRA_IDS = "ids";

    static Intent open(Context c, long[] ids) {
        Intent i = new Intent(c, CollageActivity.class);
        if (ids != null) i.putExtra(EXTRA_IDS, ids);
        return i;
    }

    private static final String[] SOURCES = {"Pilihanmu", "Skor tertinggi", "Favorit", "Terbaru", "Paling lama"};
    private int source = -1;
    private long collection;
    private Bitmap shown;
    /** Nomor gambar terakhir yang diminta; [shown] baru boleh dibagikan kalau sudah sesuai pilihan sekarang. */
    private int generation, shownGeneration = -1;
    /** Katalog jual: daftar harga beberapa barang sekaligus, bukan kolase kartu. */
    private boolean catalog;
    private boolean nego = true;
    private String caption = "";

    @Override
    protected String screenTitle() {
        return "Kolase dan katalog";
    }

    @Override
    protected void build() {
        long[] ids = getIntent().getLongArrayExtra(EXTRA_IDS);
        if (source < 0) source = ids != null && ids.length > 0 ? 0 : 1;
        Repo repo = Repo.get(this);

        content.addView(Ui.label(this, "Buat"));
        FlowLayout modes = new FlowLayout(this);
        modes.addView(Ui.chip(this, "Kolase kartu", !catalog, v -> {
            catalog = false;
            rebuild();
        }));
        modes.addView(Ui.chip(this, "Katalog jual", catalog, v -> {
            catalog = true;
            rebuild();
        }));
        content.addView(modes);

        content.addView(Ui.label(this, "Kartu"));
        FlowLayout sources = new FlowLayout(this);
        for (int i = 0; i < SOURCES.length; i++) {
            if (i == 0 && (ids == null || ids.length == 0)) continue;
            final int index = i;
            sources.addView(Ui.chip(this, SOURCES[i], i == source, v -> {
                source = index;
                rebuild();
            }));
        }
        content.addView(sources);

        if (source > 0) {
            content.addView(Ui.label(this, "Dari koleksi"));
            FlowLayout cols = new FlowLayout(this);
            cols.addView(Ui.chip(this, "Semua", collection == 0, v -> {
                collection = 0;
                rebuild();
            }));
            for (Collection c : repo.collections()) {
                cols.addView(Ui.chip(this, c.name, collection == c.id, v -> {
                    collection = c.id;
                    rebuild();
                }));
            }
            content.addView(cols);
        }

        if (catalog) {
            TextView chip = Ui.chip(this, "Harga bisa nego", nego, v -> {
                nego = !nego;
                rebuild();
            });
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            nl.topMargin = dp(10);
            content.addView(chip, nl);
        }

        int max = catalog ? SaleCatalog.MAX : CollageCard.MAX;
        List<Item> items = pick(repo, ids, max);
        String title = catalog ? (source == 0 || collection == 0 || repo.collection(collection) == null
                ? "Dijual" : repo.collection(collection).name + " dijual")
                : source == 0 || collection == 0 ? "Koleksiku" : repo.collection(collection) == null
                ? "Koleksiku" : repo.collection(collection).name;
        String subtitle = items.size() + " kartu · " + SOURCES[source].toLowerCase(java.util.Locale.ROOT);

        ImageView preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setBackground(Neo.flat(this, Neo.STAGE, 16));
        preview.setClipToOutline(true);
        preview.setContentDescription((catalog ? "Pratinjau katalog jual " : "Pratinjau kolase ") + items.size() + " kartu");
        if (shown != null) preview.setImageBitmap(shown);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        pl.topMargin = dp(16);
        content.addView(preview, pl);

        if (items.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada kartu untuk pilihan ini.");
            content.addView(none, wrapTop(12));
            preview.setVisibility(android.view.View.GONE);
            return;
        }
        if (source == 0 && ids != null && ids.length > max) {
            TextView note = new TextView(this, null, 0, R.style.Neo_Label);
            note.setText(("Hanya " + max + " kartu pertama yang masuk " + (catalog ? "katalog" : "kolase"))
                    .toUpperCase(java.util.Locale.ROOT));
            content.addView(note, wrapTop(8));
        }
        boolean hidden = Prefs.hideValue(this);
        if (catalog && hidden) {
            TextView note = new TextView(this, null, 0, R.style.Neo_Label);
            note.setText("ANGKA RUPIAH DISEMBUNYIKAN, JADI SEMUA HARGA DITULIS TANYA HARGA");
            content.addView(note, wrapTop(8));
        }
        content.addView(Ui.button(this, catalog ? "Bagikan katalog" : "Bagikan kolase", 0, v -> {
            if (shown == null || shownGeneration != generation) {
                toast(catalog ? "Sebentar, katalog sedang digambar" : "Sebentar, kolase sedang digambar");
                return;
            }
            if (catalog) {
                CardShare.sharePng(this, shown, "katalog_kurasi.png", caption, "Bagikan katalog");
                return;
            }
            if (hidden) toast("Angka rupiah disembunyikan, mengikuti tombol mata");
            CardShare.sharePng(this, shown, "kolase_kurasi.png", title, "Bagikan kolase");
        }), Ui.fullWidth(this, 58, 16));
        if (catalog) {
            content.addView(Ui.button(this, "Salin teks daftar harga", 1, v -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Katalog", caption));
                toast("Teks daftar harga disalin");
            }), Ui.fullWidth(this, 54, 10));
        }

        // kartu digambar di thread latar; hasil lama dibuang kalau pilihan sudah berganti
        int ticket = ++generation;
        if (catalog) {
            List<SaleList.Entry> entries = new ArrayList<>();
            for (Item it : items) {
                entries.add(new SaleList.Entry(it.name, it.condition, hidden ? 0 : Math.max(0, it.value)));
            }
            caption = SaleList.text(title, entries, nego);
            boolean withNego = nego;
            new Thread(() -> {
                List<Bitmap> photos = new ArrayList<>();
                for (Item it : items) photos.add(it.photo.isEmpty() ? null : ImageStore.load(it.photo, 320));
                Bitmap bmp = SaleCatalog.build(this, entries, photos, title, withNego);
                runOnUiThread(() -> {
                    if (ticket != generation || isFinishing() || isDestroyed()) return;
                    shown = bmp;
                    shownGeneration = ticket;
                    preview.setImageBitmap(bmp);
                });
            }).start();
            return;
        }
        new Thread(() -> {
            List<CardRenderer.Data> cards = new ArrayList<>();
            for (Item brief : items) {
                Item it = repo.item(brief.id);
                if (it == null) continue;
                CardRenderer.Data d = CardRenderer.Data.from(this, it, repo.collection(it.collectionId));
                if (hidden) d.hideMoney();
                cards.add(d);
            }
            Bitmap bmp = CollageCard.build(this, cards, title, subtitle);
            runOnUiThread(() -> {
                if (ticket != generation || isFinishing() || isDestroyed()) return;
                shown = bmp;
                shownGeneration = ticket;
                preview.setImageBitmap(bmp);
            });
        }).start();
    }

    private List<Item> pick(Repo repo, long[] ids, int max) {
        List<Item> out = new ArrayList<>();
        if (source == 0) {
            for (long id : ids) {
                Item it = repo.item(id);
                if (it != null) out.add(it);
                if (out.size() == max) break;
            }
            return out;
        }
        int sort = source == 1 ? Repo.SORT_SCORE : source == 4 ? Repo.SORT_OLDEST : Repo.SORT_NEWEST;
        for (Item it : repo.items(collection, Models.S_OWNED, null, sort)) {
            if (source == 2 && !it.favorite) continue;
            out.add(it);
            if (out.size() == max) break;
        }
        if (source == 2 && out.isEmpty()) return Collections.emptyList();
        return out;
    }
}
