package id.kurasi.app.ui;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.SmartFilter;

/** Kocok kartu: bingung mau pakai, main, atau pajang barang yang mana hari ini? Biar Kurasi yang pilih. */
public class RandomActivity extends ScrollScreenActivity {
    private static final int SPINS = 14;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    /** -1 = semua koleksi, 0.. = indeks koleksi, 1000+ = indeks koleksi pintar. */
    private int source = -1;
    private boolean onShelf = true;
    private Item chosen;
    private boolean spinning;
    private int spinTicket;

    @Override
    protected String screenTitle() {
        return "Pilih acak";
    }

    @Override
    protected void onPause() {
        super.onPause();
        // putaran yang belum selesai langsung berhenti di pilihannya
        spinTicket++;
        spinning = false;
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Models.Collection> cols = repo.collections();
        List<Models.Smart> smarts = repo.smartFilters();
        if (source >= 1000 && source - 1000 >= smarts.size() || source >= 0 && source < 1000 && source >= cols.size()) {
            source = -1;
        }

        TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
        intro.setText("Bingung mau pakai, main, atau pajang yang mana? Kocok kartunya.");
        intro.setTextSize(14);
        content.addView(intro, wrapTop(12));

        content.addView(Ui.label(this, "Kocok dari"));
        FlowLayout chips = new FlowLayout(this);
        chips.addView(Ui.chip(this, "Semua", source == -1, v -> pickSource(-1)));
        for (int i = 0; i < cols.size(); i++) {
            final int index = i;
            chips.addView(Ui.chip(this, cols.get(i).name, source == i, v -> pickSource(index)));
        }
        for (int i = 0; i < smarts.size(); i++) {
            final int index = 1000 + i;
            chips.addView(Ui.chip(this, smarts.get(i).name, source == index, v -> pickSource(index)));
        }
        content.addView(chips);
        TextView shelf = Ui.chip(this, "Hanya yang ada di rak", onShelf, v -> {
            onShelf = !onShelf;
            chosen = null;
            rebuild();
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(10);
        content.addView(shelf, sl);

        List<Item> pool = pool(repo, cols, smarts);
        TextView count = new TextView(this, null, 0, R.style.Neo_Label);
        count.setText((pool.size() + " kartu ikut dikocok").toUpperCase(Locale.ROOT));
        content.addView(count, wrapTop(12));

        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER_HORIZONTAL);
        stage.setBackgroundResource(R.drawable.bg_stage);
        stage.setPadding(dp(16), dp(18), dp(16), dp(18));
        CardView card = new CardView(this);
        card.setCompact(false);
        stage.addView(card, new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView caption = new TextView(this, null, 0, R.style.Neo_Label);
        caption.setTextColor(Neo.STAGE_MUTED);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = dp(12);
        stage.addView(caption, cl);
        content.addView(stage, wrapTop(10));

        if (pool.isEmpty()) {
            card.setVisibility(android.view.View.GONE);
            caption.setText("TIDAK ADA KARTU UNTUK PILIHAN INI");
            return;
        }
        if (chosen != null && !contains(pool, chosen.id)) chosen = null;
        if (chosen == null) {
            // kartu tertutup tetap butuh isi supaya bentuk dan ukurannya tergambar
            card.setData(data(repo, pool.get(0)));
            card.setMystery("ACAK", "Kocok dulu", "Kartu tertutup, ketuk Kocok untuk memilih");
            caption.setText("KARTU MASIH TERTUTUP");
        } else {
            show(card, caption, repo, chosen);
        }

        TextView shuffle = Ui.button(this, chosen == null ? "Kocok" : "Kocok lagi", 0, null);
        shuffle.setOnClickListener(v -> spin(card, caption, repo, pool));
        content.addView(shuffle, Ui.fullWidth(this, 58, 16));
        if (chosen != null) {
            long id = chosen.id;
            content.addView(Ui.button(this, "Buka kartu ini", 1, v -> {
                if (!spinning) startActivity(new Intent(this, CardActivity.class).putExtra("id", id));
            }), Ui.fullWidth(this, 54, 10));
        }
    }

    private void pickSource(int index) {
        if (spinning) return;
        source = index;
        chosen = null;
        rebuild();
    }

    private List<Item> pool(Repo repo, List<Models.Collection> cols, List<Models.Smart> smarts) {
        List<Item> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        List<Item> base;
        SmartFilter f = null;
        if (source >= 1000) {
            f = SmartFilter.decode(smarts.get(source - 1000).spec);
            base = repo.items(f.collection, "NOT_WISHLIST", f.query, f.sort);
        } else {
            base = repo.items(source >= 0 ? cols.get(source).id : 0, "NOT_WISHLIST", null);
        }
        for (Item it : base) {
            if (f != null && !f.matches(it, now)) continue;
            if (onShelf && (!Models.S_OWNED.equals(it.status) || it.loaned)) continue;
            out.add(it);
        }
        return out;
    }

    private static boolean contains(List<Item> items, long id) {
        for (Item it : items) if (it.id == id) return true;
        return false;
    }

    private void spin(CardView card, TextView caption, Repo repo, List<Item> pool) {
        if (spinning) return;
        spinning = true;
        int ticket = ++spinTicket;
        Item finalPick = pool.size() == 1 ? pool.get(0) : pickOther(pool);
        caption.setText("MENGOCOK...");
        spinStep(card, caption, repo, pool, finalPick, ticket, 0);
    }

    /** Kartu lain selain yang sedang tampil, supaya Kocok lagi selalu terasa berganti. */
    private Item pickOther(List<Item> pool) {
        Item next;
        do {
            next = pool.get(random.nextInt(pool.size()));
        } while (chosen != null && next.id == chosen.id);
        return next;
    }

    private void spinStep(CardView card, TextView caption, Repo repo, List<Item> pool, Item finalPick, int ticket, int step) {
        if (ticket != spinTicket || isFinishing() || isDestroyed()) {
            if (ticket != spinTicket && !isFinishing()) {
                // layar sempat ditinggal: langsung tampilkan pilihan akhirnya
                chosen = finalPick;
            }
            return;
        }
        if (step >= SPINS || pool.size() == 1) {
            chosen = finalPick;
            spinning = false;
            rebuild();
            return;
        }
        Item flash = pool.get(random.nextInt(pool.size()));
        card.setData(data(repo, flash));
        if (card.isSealed()) card.setSealed(false);
        card.animate().cancel();
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        card.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
        // makin lama makin pelan, seperti kartu yang berhenti dikocok
        long delay = 55 + step * step * 3L;
        main.postDelayed(() -> spinStep(card, caption, repo, pool, finalPick, ticket, step + 1), delay);
    }

    private void show(CardView card, TextView caption, Repo repo, Item it) {
        card.setData(data(repo, it));
        String where = !Models.S_OWNED.equals(it.status) ? Fmt.cap(it.status.equals(Models.S_SOLD) ? "terjual" : it.status)
                : it.loaned ? "Sedang dipinjam"
                : it.location.isEmpty() ? "Ada di rak" : "Di " + it.location;
        caption.setText((it.name + " · " + where).toUpperCase(Locale.ROOT));
    }

    private CardRenderer.Data data(Repo repo, Item brief) {
        Item it = repo.item(brief.id);
        if (it == null) it = brief;
        CardRenderer.Data d = CardRenderer.Data.from(this, it, repo.collection(it.collectionId));
        if (Prefs.hideValue(this)) d.hideMoney();
        return d;
    }
}
