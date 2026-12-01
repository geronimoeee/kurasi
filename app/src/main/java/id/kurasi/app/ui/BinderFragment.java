package id.kurasi.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.AppBarLayout;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.SampleData;
import id.kurasi.app.ui.view.GlassDock;
import id.kurasi.app.util.Attention;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;

/** Layar utama: ringkasan koleksi di panel atas, lalu grid kartu yang bisa disaring, dicari, dan diurutkan. */
public class BinderFragment extends ScreenFragment {
    // urutannya mengikuti Repo.SORT_*
    private static final String[] SORT_LABELS = {"Terbaru", "Skor tertinggi", "Harga tertinggi", "Nama A-Z",
            "Paling lama dimiliki"};
    private static final String[] STATUS_LABELS = {"Semua", "Dimiliki", "Dipinjam", "Terjual"};

    private Repo repo;
    private CardAdapter adapter;

    private long filterCollection = 0;
    private int filterTier = 0;   // 0 = semua, selain itu urutan Rarity + 1
    private int filterStatus = 0; // indeks STATUS_LABELS
    private String query = "";
    private int sort = Repo.SORT_NEWEST;

    private Dropdown dropCollection;
    private TextView subtitle, value, delta, bellBadge;
    private LinearLayout tiers;
    private ImageView btnEye, btnFilter;
    private View heroStats, filterRow, searchRow, empty, noResult, dock;
    private AppBarLayout appbar;
    private EditText etSearch;
    private RecyclerView grid;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_binder, container, false);
        repo = Repo.get(ctx());
        SampleData.ensureDefaults(ctx());

        appbar = root.findViewById(R.id.appbar);
        subtitle = root.findViewById(R.id.subtitle);
        value = root.findViewById(R.id.value);
        delta = root.findViewById(R.id.delta);
        bellBadge = root.findViewById(R.id.bellBadge);
        tiers = root.findViewById(R.id.tiers);
        btnEye = root.findViewById(R.id.btnEye);
        btnFilter = root.findViewById(R.id.btnFilter);
        heroStats = root.findViewById(R.id.heroStats);
        filterRow = root.findViewById(R.id.filterRow);
        searchRow = root.findViewById(R.id.searchRow);
        empty = root.findViewById(R.id.empty);
        noResult = root.findViewById(R.id.noResult);
        dock = requireActivity().findViewById(R.id.dock);
        etSearch = root.findViewById(R.id.etSearch);
        grid = root.findViewById(R.id.grid);

        dropCollection = new Dropdown(ctx(), "Koleksi");
        ((ViewGroup) root.findViewById(R.id.dropHolder)).addView(dropCollection,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        adapter = new CardAdapter(item -> startActivity(
                new Intent(ctx(), CardActivity.class).putExtra("id", item.id)));
        grid.setLayoutManager(new GridLayoutManager(ctx(), 2));
        grid.setAdapter(adapter);
        int gap = dp(7);
        grid.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(android.graphics.Rect out, View v, RecyclerView p, RecyclerView.State s) {
                out.set(gap, gap, gap, gap);
            }
        });

        root.findViewById(R.id.btnMenu).setOnClickListener(v -> showMenu());
        root.findViewById(R.id.btnBell).setOnClickListener(v -> showAttention());
        btnEye.setOnClickListener(v -> {
            Prefs.setHideValue(ctx(), !Prefs.hideValue(ctx()));
            refreshAll();
            id.kurasi.app.widget.KurasiWidget.refresh(ctx());
        });
        btnFilter.setOnClickListener(v -> showFilter());
        root.findViewById(R.id.btnSearch).setOnClickListener(v -> openSearch());
        root.findViewById(R.id.btnCloseSearch).setOnClickListener(v -> closeSearch());
        root.findViewById(R.id.btnSample).setOnClickListener(v -> {
            boolean added = SampleData.load(ctx());
            refreshAll();
            toast(added ? "Data contoh dimuat" : "Data contoh sudah ada di binder");
        });

        // pencarian: daftar diperbarui setiap kali teks berubah
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                refreshGrid();
            }
        });
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard();
                return true;
            }
            return false;
        });
        // dock disembunyikan saat mengetik supaya tidak menutupi hasil
        etSearch.setOnFocusChangeListener((v, focused) -> {
            dock.setVisibility(focused ? View.GONE : View.VISIBLE);
            if (!focused && query.isEmpty()) showSearchRow(false);
        });
        // keyboard ditutup (misalnya dengan tombol kembali) berarti selesai mencari: lepas fokus supaya dock muncul lagi
        final boolean[] keyboardShown = {false};
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
            boolean shown = insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
            if (keyboardShown[0] && !shown && etSearch.hasFocus()) etSearch.clearFocus();
            keyboardShown[0] = shown;
        });

        // blur dock di belakang daftar kartu dihitung ulang saat daftar atau panel atas bergeser
        if (dock instanceof GlassDock) {
            ((GlassDock) dock).watch(grid);
            appbar.addOnOffsetChangedListener((bar, offset) -> dock.invalidate());
        }
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshAll();
        id.kurasi.app.widget.KurasiWidget.refresh(ctx());
    }

    @Override
    public void onPause() {
        super.onPause();
        // pindah halaman atau layar: pencarian tidak boleh terus menahan dock tersembunyi
        etSearch.clearFocus();
    }

    // ------------------------------------------------------------ pencarian

    private void showSearchRow(boolean show) {
        searchRow.setVisibility(show ? View.VISIBLE : View.GONE);
        filterRow.setVisibility(show ? View.INVISIBLE : View.VISIBLE);
    }

    private void openSearch() {
        showSearchRow(true);
        appbar.setExpanded(false, true); // beri ruang untuk hasil pencarian
        etSearch.requestFocus();
        InputMethodManager imm = keyboard();
        if (imm != null) imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT);
    }

    private void closeSearch() {
        etSearch.setText("");
        hideKeyboard();
        showSearchRow(false);
        appbar.setExpanded(true, true);
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) ctx().getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = keyboard();
        if (imm != null) imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        etSearch.clearFocus();
    }

    // ------------------------------------------------------------ isi layar

    private void refreshAll() {
        refreshHero();
        refreshGrid();
    }

    /** Panel atas: jumlah kartu, nilai koleksi, tier, dan lonceng. */
    private void refreshHero() {
        int owned = repo.ownedCount();
        subtitle.setText(owned + " kartu · " + repo.collections().size() + " koleksi");
        heroStats.setVisibility(owned == 0 ? View.GONE : View.VISIBLE);

        boolean hidden = Prefs.hideValue(ctx());
        long now = repo.totalValue();
        value.setText(hidden ? "Rp ••••" : now >= 1_000_000 ? "Rp " + Fmt.juta(now) + " jt" : Fmt.rpJt(now));
        btnEye.setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
        btnEye.setContentDescription(hidden ? "Tampilkan nilai koleksi" : "Sembunyikan nilai koleksi");
        // perubahan dibandingkan dengan modal barang yang masih dimiliki
        long spent = repo.ownedSpend();
        int pct = spent > 0 ? Math.round((now - spent) * 100f / spent) : 0;
        delta.setVisibility(hidden || pct == 0 ? View.GONE : View.VISIBLE);
        delta.setText((pct > 0 ? "+" : "") + pct + "%");
        delta.setBackground(Neo.flatOnFill(ctx(), pct > 0 ? Neo.MINT : Neo.PINK, 99));

        refreshTiers(repo.tierCounts());

        int notes = Attention.list(ctx()).size();
        bellBadge.setVisibility(notes > 0 ? View.VISIBLE : View.GONE);
        bellBadge.setText(String.valueOf(notes));
        requireView(bellBadge, notes);
    }

    private void requireView(TextView badge, int notes) {
        View bell = ((ViewGroup) badge.getParent()).findViewById(R.id.btnBell);
        bell.setContentDescription(notes > 0 ? "Perlu perhatian, " + notes + " hal" : "Perlu perhatian, tidak ada");
    }

    /** Empat tombol tier sama lebar, dari yang paling langka. Ketuk untuk menyaring, ketuk lagi untuk membatalkan. */
    private void refreshTiers(int[] counts) {
        tiers.removeAllViews();
        Rarity[] all = Rarity.values();
        for (int i = all.length - 1; i >= 0; i--) {
            final Rarity r = all[i];
            boolean picked = filterTier == r.ordinal() + 1;
            LinearLayout cell = new LinearLayout(ctx());
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(r.color);
            bg.setCornerRadius(dp(14));
            if (picked) bg.setStroke(dp(3), Neo.STAGE_TEXT);
            cell.setBackground(bg);
            cell.setAlpha(filterTier == 0 || picked ? 1f : 0.4f);

            TextView n = new TextView(ctx(), null, 0, R.style.Neo_Display);
            n.setText(String.valueOf(counts[r.ordinal()]));
            n.setTextSize(24);
            n.setTextColor(Neo.ON_FILL);
            n.setGravity(Gravity.CENTER);
            TextView l = new TextView(ctx(), null, 0, R.style.Neo_Mono);
            l.setText(r.label);
            l.setTextColor(Neo.ON_FILL);
            l.setLetterSpacing(0f);
            l.setGravity(Gravity.CENTER);
            l.setSingleLine(true);
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    l, 6, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            cell.addView(n);
            cell.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));

            cell.setClickable(true);
            cell.setSelected(picked);
            cell.setContentDescription("Saring " + r.label + ", " + counts[r.ordinal()] + " kartu"
                    + (picked ? ", dipilih" : ""));
            cell.setOnClickListener(v -> {
                filterTier = picked ? 0 : r.ordinal() + 1;
                refreshAll();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (tiers.getChildCount() > 0) lp.setMarginStart(dp(5));
            tiers.addView(cell, lp);
        }
    }

    private void refreshDropdown(int shown) {
        List<Collection> cols = repo.collections();
        List<String> names = new ArrayList<>();
        names.add("Semua koleksi");
        int picked = 0;
        for (int i = 0; i < cols.size(); i++) {
            names.add(cols.get(i).name);
            if (cols.get(i).id == filterCollection) picked = i + 1;
        }
        if (picked == 0) filterCollection = 0; // koleksi yang tadinya dipilih sudah dihapus
        String label = names.get(picked) + ", " + shown + " kartu";
        if (filterTier > 0) label += " · " + Fmt.cap(Rarity.values()[filterTier - 1].label);
        dropCollection.set(names, picked, label, i -> {
            filterCollection = i == 0 ? 0 : cols.get(i - 1).id;
            refreshAll();
        });
    }

    /** Saring tier dan status dari hasil pencarian. */
    private List<Item> applyFilters(List<Item> items) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) {
            if (filterTier > 0 && Rarity.of(it.score).ordinal() != filterTier - 1) continue;
            if (filterStatus == 1 && !"OWNED".equals(it.status)) continue;
            if (filterStatus == 2 && !it.loaned) continue;
            if (filterStatus == 3 && !"SOLD".equals(it.status)) continue;
            out.add(it);
        }
        return out;
    }

    private void refreshGrid() {
        // koleksi yang sudah dihapus dikembalikan ke "semua" sebelum daftar dibaca
        if (filterCollection != 0 && repo.collection(filterCollection) == null) filterCollection = 0;
        List<Item> items = applyFilters(repo.items(filterCollection, "NOT_WISHLIST", query, sort));
        adapter.submit(items);
        refreshDropdown(items.size());
        btnFilter.setSelected(filterStatus != 0 || sort != Repo.SORT_NEWEST);
        boolean noData = repo.ownedCount() == 0;
        boolean showEmpty = noData && filterCollection == 0 && query.isEmpty();
        empty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        // dua pesan kosong tidak boleh tampil bersamaan
        noResult.setVisibility(items.isEmpty() && !showEmpty ? View.VISIBLE : View.GONE);
    }

    // ------------------------------------------------------------ lembar bawah

    private void showFilter() {
        NeoSheet s = new NeoSheet(ctx(), "Status dan urutan");
        s.body().addView(Ui.label(ctx(), "Status"));
        s.body().addView(chips(STATUS_LABELS, 2, filterStatus, i -> {
            filterStatus = i;
            refreshGrid();
        }));
        s.body().addView(Ui.label(ctx(), "Urutkan"));
        s.body().addView(chips(SORT_LABELS, 2, sort, i -> {
            sort = i;
            refreshGrid();
        }));
        s.addButton("Selesai", 0, null);
        s.addButton("Atur ulang", 1, () -> {
            filterStatus = 0;
            filterTier = 0;
            sort = Repo.SORT_NEWEST;
            refreshAll();
        });
        s.show();
    }

    private interface Pick {
        void on(int index);
    }

    /** Pilihan sama lebar, [perRow] per baris. */
    private View chips(String[] labels, int perRow, int selected, Pick pick) {
        LinearLayout rows = new LinearLayout(ctx());
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        List<TextView> all = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            if (i % perRow == 0) {
                row = new LinearLayout(ctx());
                row.setBaselineAligned(false);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rp.topMargin = dp(8);
                rows.addView(row, rp);
            }
            TextView chip = Ui.chip(ctx(), labels[i], i == selected, null);
            chip.setOnClickListener(v -> {
                for (int k = 0; k < all.size(); k++) all.get(k).setSelected(k == index);
                pick.on(index);
            });
            all.add(chip);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i % perRow > 0) cp.setMarginStart(dp(8));
            row.addView(chip, cp);
        }
        return rows;
    }

    private void showAttention() {
        NeoSheet s = new NeoSheet(ctx(), "Perlu perhatian");
        List<Attention.Note> notes = Attention.list(ctx());
        if (notes.isEmpty()) {
            TextView t = new TextView(ctx(), null, 0, R.style.Neo_Body);
            t.setText("Semua aman. Tidak ada pinjaman jatuh tempo, garansi yang hampir habis, atau harga wishlist yang turun.");
            s.body().addView(t);
        }
        for (Attention.Note note : notes) {
            LinearLayout box = new LinearLayout(ctx());
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Neo.flat(ctx(), Neo.PAPER, 14));
            box.setPadding(dp(14), dp(10), dp(14), dp(12));
            TextView title = new TextView(ctx(), null, 0, R.style.Neo_Mono);
            title.setText(note.title.toUpperCase(java.util.Locale.ROOT));
            TextView detail = new TextView(ctx(), null, 0, R.style.Neo_Body);
            detail.setText(note.detail);
            detail.setTextSize(14);
            box.addView(title);
            box.addView(detail);
            box.setOnClickListener(v -> {
                s.dismiss();
                startActivity(note.itemId > 0
                        ? new Intent(ctx(), CardActivity.class).putExtra("id", note.itemId)
                        : new Intent(ctx(), SettingsActivity.class));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(10);
            s.body().addView(box, lp);
        }
        s.show();
    }

    private void showMenu() {
        NeoSheet s = new NeoSheet(ctx(), "Menu");
        int loans = repo.activeLoans().size();
        boolean checking = AuditActivity.current(ctx()) != null;
        menuBanner(s);
        menuRow(s,
                menuTile(s, "Peminjaman", loans > 0 ? loans + " dipinjam" : "Semua di rak",
                        R.drawable.ic_swap, Neo.CYAN, LoansActivity.class),
                menuTile(s, "Cek koleksi", checking ? "Sedang berjalan" : "Scan isi rak",
                        R.drawable.ic_check, Neo.MINT, AuditActivity.class));
        menuRow(s,
                menuTile(s, "Wishlist", "Barang incaran", R.drawable.ic_heart, Neo.PINK, WishlistActivity.class),
                menuTile(s, "Pencapaian", "Lencana dan set", R.drawable.ic_star, Neo.ACCENT,
                        AchievementsActivity.class));
        menuRow(s,
                menuTile(s, "Kelola koleksi", "Jenis dan isian", R.drawable.ic_grid, Neo.LAVENDER,
                        CollectionsActivity.class),
                menuTile(s, "Pengaturan", "PIN dan cadangan", R.drawable.ic_tune, Neo.COMMON,
                        SettingsActivity.class));
        s.show();
    }

    /** Pintu ke layar Pajang: satu kotak gelap selebar menu. */
    private void menuBanner(NeoSheet s) {
        LinearLayout box = new LinearLayout(ctx());
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackgroundResource(R.drawable.bg_stage);
        box.setPadding(dp(16), dp(12), dp(10), dp(12));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> {
            s.dismiss();
            startActivity(new Intent(ctx(), ShowcaseActivity.class));
        });
        LinearLayout texts = new LinearLayout(ctx());
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(ctx(), null, 0, R.style.Neo_Display);
        name.setText("PAJANG KOLEKSI");
        name.setTextSize(22);
        name.setTextColor(Neo.STAGE_TEXT);
        texts.addView(name);
        TextView info = new TextView(ctx(), null, 0, R.style.Neo_Label);
        info.setText("Kartumu layar penuh, bisa diputar otomatis");
        info.setTextColor(Neo.STAGE_MUTED);
        texts.addView(info);
        box.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView mark = new ImageView(ctx());
        mark.setImageResource(R.drawable.ic_launcher_foreground);
        mark.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(mark, new LinearLayout.LayoutParams(dp(62), dp(50)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        s.body().addView(box, lp);
    }

    private void menuRow(NeoSheet s, View left, View right) {
        LinearLayout row = new LinearLayout(ctx());
        row.setBaselineAligned(false);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        rp.setMarginStart(dp(12));
        row.addView(right, rp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        s.body().addView(row, lp);
    }

    /** Satu kotak menu berwarna: ikon, nama halaman, dan keterangan singkat. */
    private View menuTile(NeoSheet s, String title, String detail, int icon, int color, Class<?> target) {
        LinearLayout box = new LinearLayout(ctx());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.card(ctx(), color, 18, 4));
        box.setPadding(dp(14), dp(12), dp(14), dp(16));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> {
            s.dismiss();
            startActivity(new Intent(ctx(), target));
        });
        ImageView image = new ImageView(ctx());
        image.setImageResource(icon);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.ON_FILL));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(image, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView name = new TextView(ctx(), null, 0, R.style.Neo_Display);
        name.setText(title.toUpperCase(java.util.Locale.ROOT));
        name.setTextSize(19);
        name.setTextColor(Neo.ON_FILL);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = dp(8);
        box.addView(name, nl);
        TextView info = new TextView(ctx(), null, 0, R.style.Neo_Label);
        info.setText(detail);
        info.setTextColor(Neo.ON_FILL);
        box.addView(info);
        return box;
    }
}
