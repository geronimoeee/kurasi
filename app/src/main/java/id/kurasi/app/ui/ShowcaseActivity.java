package id.kurasi.app.ui;

import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;

/**
 * Pajang koleksi: kartu ditampilkan satu per satu di layar penuh, dari skor tertinggi. Bisa digeser,
 * diputar otomatis, disaring per tier, dan dibalik dengan ketukan. Mengikuti tombol mata untuk angka rupiah.
 */
public class ShowcaseActivity extends BaseActivity {
    private static final long STEP_MS = 3500;
    private static final int PHOTO_SIDE = 700;

    private Repo repo;
    private final List<Item> all = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private final List<TextView> chips = new ArrayList<>();
    private final List<Integer> chipTiers = new ArrayList<>();

    private ViewPager2 pager;
    private TextView counter, caption, play, share;
    private boolean playing;
    /** -1 = semua tier. */
    private int tier = -1;
    private boolean hidden;
    private TiltSensor tilt;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable next = new Runnable() {
        @Override
        public void run() {
            if (!playing || shown.size() < 2) return;
            int to = (pager.getCurrentItem() + 1) % shown.size();
            // dari kartu terakhir langsung kembali ke awal tanpa melewati semuanya
            pager.setCurrentItem(to, to != 0);
            handler.postDelayed(this, STEP_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repo = Repo.get(this);
        hidden = Prefs.hideValue(this);
        all.addAll(repo.items(0, Models.S_OWNED, null, Repo.SORT_SCORE));
        int start = 0;
        if (savedInstanceState != null) {
            tier = savedInstanceState.getInt("tier", -1);
            start = savedInstanceState.getInt("page", 0);
        }

        // panggung gelap sampai ke status bar dan navigasi
        getWindow().setBackgroundDrawable(new ColorDrawable(Neo.STAGE));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        setContentView(root);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        root.addView(buildTop());
        root.addView(buildFilter());

        pager = new ViewPager2(this);
        pager.setOffscreenPageLimit(1);
        pager.setPageTransformer((page, position) -> {
            float away = Math.min(1f, Math.abs(position));
            page.setScaleX(1f - 0.12f * away);
            page.setScaleY(1f - 0.12f * away);
            page.setAlpha(1f - 0.55f * away);
        });
        // kartu tetangga mengintip di kiri dan kanan
        RecyclerView inner = (RecyclerView) pager.getChildAt(0);
        inner.setPadding(dp(36), 0, dp(36), 0);
        inner.setClipToPadding(false);
        inner.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                refreshCaption(position);
            }

            @Override
            public void onPageScrollStateChanged(int state) {
                // digeser sendiri berarti ingin mengatur sendiri
                if (state == ViewPager2.SCROLL_STATE_DRAGGING && playing) setPlaying(false);
            }
        });
        root.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        caption = text("", R.style.Neo_Mono, Neo.STAGE_MUTED);
        caption.setGravity(Gravity.CENTER);
        caption.setPadding(dp(20), dp(8), dp(20), 0);
        root.addView(caption);

        LinearLayout actions = new LinearLayout(this);
        actions.setBaselineAligned(false);
        actions.setPadding(dp(20), dp(12), dp(20), dp(16));
        play = Ui.oneLine(Ui.button(this, "Putar otomatis", 1, v -> setPlaying(!playing)));
        share = Ui.oneLine(Ui.button(this, "Bagikan", 0, v -> shareCurrent()));
        actions.addView(play, new LinearLayout.LayoutParams(0, dp(56), 3));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, dp(56), 2);
        sl.setMarginStart(dp(12));
        actions.addView(share, sl);
        root.addView(actions);

        applyTier(start);
        tilt = new TiltSensor(this, (x, y) -> {
            RecyclerView pages = (RecyclerView) pager.getChildAt(0);
            for (int i = 0; i < pages.getChildCount(); i++) ((Stage) pages.getChildAt(i)).card.setTilt(x, y);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        tilt.start();
    }

    private View buildTop() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(20), dp(12), dp(20), dp(8));
        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.STAGE_TEXT));
        close.setBackgroundResource(R.drawable.bg_stage_button);
        close.setPadding(dp(12), dp(12), dp(12), dp(12));
        close.setContentDescription("Tutup");
        close.setOnClickListener(v -> finish());
        top.addView(close, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView title = text("PAJANG", R.style.Neo_Display, Neo.STAGE_TEXT);
        title.setTextSize(30);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tl.setMarginStart(dp(12));
        top.addView(title, tl);
        counter = text("", R.style.Neo_Mono, Neo.STAGE_MUTED);
        top.addView(counter);
        return top;
    }

    /** Pilihan tier yang memang punya kartu, semuanya muat dalam satu baris. */
    private View buildFilter() {
        LinearLayout row = new LinearLayout(this);
        // tanpa perataan baseline: ukuran huruf tiap tombol bisa berbeda dan membuatnya naik turun
        row.setBaselineAligned(false);
        row.setPadding(dp(20), dp(4), dp(20), dp(8));
        addChip(row, "Semua", -1);
        Rarity[] tiers = Rarity.values();
        for (int i = tiers.length - 1; i >= 0; i--) {
            for (Item it : all) {
                if (Rarity.of(it.score) == tiers[i]) {
                    addChip(row, tiers[i].label, i);
                    break;
                }
            }
        }
        row.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        return row;
    }

    private void addChip(LinearLayout row, String label, int value) {
        TextView chip = Ui.chip(this, label, false, v -> {
            tier = value;
            setPlaying(false);
            applyTier(0);
        });
        chips.add(chip);
        chipTiers.add(value);
        chip.setMaxLines(1);
        chip.setPadding(dp(2), 0, dp(2), dp(3));
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                chip, 7, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        // lebar dibagi menurut panjang label supaya yang panjang tidak tercekik
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), label.length() + 3);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(6));
        row.addView(chip, lp);
    }

    private void applyTier(int page) {
        shown.clear();
        for (Item it : all) if (tier < 0 || Rarity.of(it.score).ordinal() == tier) shown.add(it);
        if (shown.isEmpty() && tier >= 0) {
            tier = -1;
            shown.addAll(all);
        }
        for (int i = 0; i < chips.size(); i++) chips.get(i).setSelected(chipTiers.get(i) == tier);
        pager.setAdapter(new Cards());
        int start = Math.max(0, Math.min(page, shown.size() - 1));
        pager.setCurrentItem(start, false);
        refreshCaption(start);
        play.setVisibility(shown.size() > 1 ? View.VISIBLE : View.GONE);
        share.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void refreshCaption(int position) {
        if (shown.isEmpty()) {
            counter.setText("");
            caption.setText("Belum ada kartu untuk dipajang. Tambahkan item dulu di Binder.");
            return;
        }
        Item it = shown.get(Math.min(position, shown.size() - 1));
        counter.setText((position + 1) + " / " + shown.size());
        caption.setText((it.collectionName + " · ketuk kartu untuk membalik").toUpperCase(Locale.ROOT));
    }

    private void setPlaying(boolean on) {
        playing = on;
        handler.removeCallbacks(next);
        play.setText(on ? "BERHENTI" : "PUTAR OTOMATIS");
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            handler.postDelayed(next, STEP_MS);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** Data kartu tanpa foto; angka rupiah disamarkan kalau tombol mata aktif. */
    private CardRenderer.Data cardData(Item listed) {
        Item it = repo.item(listed.id);
        if (it == null) it = listed;
        CardRenderer.Data d = CardRenderer.Data.withoutPhoto(it, repo.collection(it.collectionId));
        if (hidden) d.hideMoney();
        return d;
    }

    private void shareCurrent() {
        if (shown.isEmpty()) return;
        setPlaying(false);
        Item it = shown.get(Math.min(pager.getCurrentItem(), shown.size() - 1));
        CardRenderer.Data d = cardData(it);
        d.photo = ImageStore.load(it.photo, PHOTO_SIDE);
        CardShare.share(this, d, it.name + " · " + it.code + " · skor " + it.score);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tier", tier);
        out.putInt("page", pager.getCurrentItem());
    }

    @Override
    protected void onPause() {
        super.onPause();
        tilt.stop();
        setPlaying(false);
    }

    private TextView text(String value, int style, int color) {
        TextView t = new TextView(this, null, 0, style);
        t.setText(value);
        t.setTextColor(color);
        return t;
    }

    /** Menempatkan kartu di tengah dengan ukuran terbesar yang muat, lebar maupun tinggi. */
    private final class Stage extends FrameLayout {
        final CardView card;

        Stage() {
            super(ShowcaseActivity.this);
            card = new CardView(ShowcaseActivity.this);
            addView(card, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
            int fit = (int) Math.min(w - dp(8), (h - dp(8)) / CardRenderer.RATIO_FULL);
            card.getLayoutParams().width = Math.max(dp(120), fit);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private final class Holder extends RecyclerView.ViewHolder {
        final Stage stage;
        volatile CardRenderer.Data wanted;

        Holder(Stage stage) {
            super(stage);
            this.stage = stage;
        }
    }

    private final class Cards extends RecyclerView.Adapter<Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(new Stage());
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Item it = shown.get(position);
            CardRenderer.Data d = cardData(it);
            h.wanted = d;
            d.photo = ImageStore.cached(it.photo, PHOTO_SIDE);
            d.photoLoading = d.photo == null && !it.photo.isEmpty();
            CardView card = h.stage.card;
            card.showFront();
            card.setData(d);
            card.setOnClickListener(v -> {
                setPlaying(false);
                card.flip();
            });
            if (d.photoLoading) {
                ImageStore.loadAsync(it.photo, PHOTO_SIDE, () -> h.wanted == d, bitmap -> {
                    if (h.wanted != d) return;
                    d.photo = bitmap;
                    d.photoLoading = false;
                    card.invalidate();
                });
            }
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }
}
