package id.kurasi.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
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

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.AppBarLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.FieldMap;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.SampleData;
import id.kurasi.app.data.TrashRule;
import id.kurasi.app.ui.view.GlassDock;
import id.kurasi.app.util.Attention;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ItemFilter;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;
import id.kurasi.app.util.SmartFilter;
import id.kurasi.app.widget.KurasiWidget;

/** Layar utama: ringkasan koleksi di panel atas, lalu grid kartu yang bisa disaring, dicari, dan diurutkan. */
public class BinderFragment extends ScreenFragment implements Refreshable {
    // urutannya mengikuti Repo.SORT_*
    private static final String[] SORT_LABELS = {"Terbaru", "Skor tertinggi", "Harga tertinggi", "Nama A-Z",
            "Paling lama dimiliki"};
    private static final String[] STATUS_LABELS = {"Semua", "Dimiliki", "Dipinjam", "Terjual", "Favorit"};

    private Repo repo;
    private CardAdapter adapter;

    private long filterCollection = 0;
    private int filterTier = 0;   // 0 = semua, selain itu urutan Rarity + 1
    private int filterStatus = 0; // indeks STATUS_LABELS
    private String query = "";
    private final ItemFilter advanced = new ItemFilter();
    private int sort = Repo.SORT_NEWEST;

    private Dropdown dropCollection;
    private TextView subtitle, value, delta, bellBadge;
    private LinearLayout tiers;
    private ImageView btnEye, btnFilter;
    private View heroStats, filterRow, searchRow, empty, noResult, dock;
    private AppBarLayout appbar;
    private EditText etSearch;
    private RecyclerView grid;
    private LinearLayout selectLayout;
    private SelectionBar selectBar;
    /** Kartu yang tampil sekarang. */
    private List<Item> shown = new ArrayList<>();
    /** Id kartu terpilih, atau null kalau tidak sedang memilih banyak. */
    private LinkedHashSet<Long> picked;
    private final OnBackPressedCallback leaveSelection = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            endSelection();
        }
    };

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

        adapter = new CardAdapter(item -> {
            if (picked != null) toggle(item.id);
            else startActivity(new Intent(ctx(), CardActivity.class).putExtra("id", item.id));
        }, item -> {
            if (picked == null) startSelection(item.id);
            else toggle(item.id);
        });
        selectLayout = root.findViewById(R.id.selectBar);
        selectBar = new SelectionBar(selectLayout, selectionActions());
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
            updateDock();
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
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), leaveSelection);
    }

    /** Dock disembunyikan saat mengetik (supaya tidak menutupi hasil) dan saat memilih banyak. */
    private void updateDock() {
        dock.setVisibility(picked != null || etSearch.hasFocus() ? View.GONE : View.VISIBLE);
    }

    // ------------------------------------------------------------ pilih banyak

    private void startSelection(long id) {
        hideKeyboard();
        picked = new LinkedHashSet<>();
        picked.add(id);
        applySelection();
    }

    private void toggle(long id) {
        if (!picked.remove(id)) picked.add(id);
        applySelection();
    }

    private void endSelection() {
        picked = null;
        applySelection();
    }

    /** Samakan tampilan dengan keadaan pilihan: tanda di kartu, bilah aksi, dock, dan geser halaman. */
    private void applySelection() {
        boolean on = picked != null;
        leaveSelection.setEnabled(on);
        adapter.setPicked(picked);
        selectLayout.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) selectBar.show(picked.size());
        grid.setPadding(grid.getPaddingLeft(), grid.getPaddingTop(), grid.getPaddingRight(), dp(on ? 170 : 110));
        ((ViewPager2) requireActivity().findViewById(R.id.pager)).setUserInputEnabled(!on);
        updateDock();
    }

    private List<Item> pickedItems() {
        List<Item> out = new ArrayList<>();
        for (Item it : shown) if (picked.contains(it.id)) out.add(it);
        return out;
    }

    private SelectionBar.Actions selectionActions() {
        return new SelectionBar.Actions() {
            @Override
            public void close() {
                endSelection();
            }

            @Override
            public void selectAll() {
                for (Item it : shown) picked.add(it.id);
                applySelection();
            }

            @Override
            public void collage() {
                List<Item> items = pickedItems();
                long[] ids = new long[items.size()];
                for (int i = 0; i < ids.length; i++) ids[i] = items.get(i).id;
                startActivity(CollageActivity.open(ctx(), ids));
                endSelection();
            }

            @Override
            public void labels() {
                printLabels();
            }

            @Override
            public void lend() {
                lendPicked();
            }

            @Override
            public void move() {
                chooseTarget();
            }

            @Override
            public void sold() {
                confirmSold();
            }

            @Override
            public void trash() {
                confirmTrash();
            }
        };
    }

    private void printLabels() {
        List<Item> items = pickedItems();
        long[] ids = new long[items.size()];
        int n = 0;
        for (Item it : items) if (Models.S_OWNED.equals(it.status)) ids[n++] = it.id;
        if (n == 0) {
            toast("Label hanya untuk barang yang dimiliki");
            return;
        }
        if (n < items.size()) toast("Barang terjual dilewati");
        startActivity(new Intent(ctx(), LabelActivity.class)
                .putExtra(LabelActivity.EXTRA_IDS, Arrays.copyOf(ids, n)));
        endSelection();
    }

    private void lendPicked() {
        List<Long> ids = new ArrayList<>();
        for (Item it : pickedItems()) if (Models.S_OWNED.equals(it.status) && !it.loaned) ids.add(it.id);
        if (ids.isEmpty()) {
            toast("Tidak ada barang di rak yang dipilih");
            return;
        }
        LoanSheet.showMany(requireActivity(), ids, count -> finishBulk(count + " barang dipinjamkan"));
    }

    private void chooseTarget() {
        NeoSheet s = new NeoSheet(ctx(), "Pindah ke koleksi");
        for (Collection col : repo.collections()) s.addButton(col.name, 1, () -> confirmMove(col));
        s.show();
    }

    private void confirmMove(Collection to) {
        List<Long> ids = new ArrayList<>();
        int lost = 0;
        for (Item brief : pickedItems()) {
            Item it = repo.item(brief.id);
            if (it == null || it.collectionId == to.id) continue;
            Collection from = repo.collection(it.collectionId);
            if (from != null) lost += FieldMap.lost(it.values, from.fields, to.fields);
            ids.add(it.id);
        }
        if (ids.isEmpty()) {
            toast("Semuanya sudah ada di " + to.name);
            return;
        }
        confirm("Pindahkan?", ids.size() + " item dipindah ke " + to.name + ". Kodenya tidak berubah."
                        + (lost > 0 ? " " + lost + " isian detail yang tidak ada di koleksi tujuan akan hilang." : ""),
                "Ya, pindahkan", lost > 0 ? 2 : 0, () -> {
                    int moved = repo.moveItems(ids, to.id);
                    finishBulk(moved + " item dipindahkan");
                });
    }

    private void confirmSold() {
        List<Long> ids = new ArrayList<>();
        int loaned = 0;
        for (Item it : pickedItems()) {
            if (!Models.S_OWNED.equals(it.status)) continue;
            ids.add(it.id);
            if (it.loaned) loaned++;
        }
        if (ids.isEmpty()) {
            toast("Tidak ada barang dimiliki yang dipilih");
            return;
        }
        confirm("Tandai terjual?", ids.size() + " barang ditandai terjual hari ini."
                        + (loaned > 0 ? " " + loaned + " sedang dipinjam, catatan pinjamannya ditutup." : "")
                        + " Harga jual dan tanggalnya bisa diubah lewat Ubah item.",
                "Ya, tandai terjual", 0, () -> {
                    long now = System.currentTimeMillis();
                    int sold = repo.markSold(ids, now);
                    Context app = ctx().getApplicationContext();
                    Undo.offer(sold + " barang ditandai terjual", () -> {
                        Repo.get(app).undoSold(ids, now);
                        KurasiWidget.refresh(app);
                    });
                    finishBulk(null);
                });
    }

    private void confirmTrash() {
        List<Long> ids = new ArrayList<>(picked);
        confirm("Hapus " + ids.size() + " item?", "Dipindahkan ke tempat sampah dan bisa dipulihkan selama "
                + TrashRule.KEEP_DAYS + " hari lewat Pengaturan.", "Ya, hapus", 2, () -> {
            List<Long> trashed = repo.trashItems(ids);
            Context app = ctx().getApplicationContext();
            Undo.offer(trashed.size() + " item dipindahkan ke tempat sampah", () -> {
                for (long id : trashed) Repo.get(app).restoreTrash(id);
                KurasiWidget.refresh(app);
            });
            finishBulk(null);
        });
    }

    private void confirm(String title, String message, String yes, int style, Runnable action) {
        NeoSheet s = new NeoSheet(ctx(), title);
        TextView text = new TextView(ctx(), null, 0, R.style.Neo_Body);
        text.setText(message);
        text.setTextSize(14);
        s.body().addView(text);
        s.addButton(yes, style, action).addButton("Batal", 1, null).show();
    }

    /** [message] null berarti pesannya sudah disampaikan lewat tawaran urungkan. */
    private void finishBulk(String message) {
        if (message != null) toast(message);
        endSelection();
        refreshAll();
        KurasiWidget.refresh(ctx());
        Undo.show((BaseActivity) requireActivity());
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

    @Override
    public void refresh() {
        if (getView() != null) refreshAll();
    }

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
        // koleksi pintar ikut di daftar yang sama, di bawah koleksi biasa
        List<Models.Smart> smarts = repo.smartFilters();
        SmartFilter now = currentFilter();
        for (int i = 0; i < smarts.size(); i++) {
            names.add("Pintar: " + smarts.get(i).name);
            if (SmartFilter.decode(smarts.get(i).spec).sameAs(now)) {
                picked = cols.size() + 1 + i;
                label = smarts.get(i).name + ", " + shown + " kartu";
            }
        }
        dropCollection.set(names, picked, label, i -> {
            if (i > cols.size()) {
                applySmart(SmartFilter.decode(smarts.get(i - cols.size() - 1).spec));
                return;
            }
            filterCollection = i == 0 ? 0 : cols.get(i - 1).id;
            refreshAll();
        });
    }

    // ------------------------------------------------------------ koleksi pintar

    /** Saringan yang sedang dipakai, dalam bentuk koleksi pintar. */
    private SmartFilter currentFilter() {
        SmartFilter f = new SmartFilter();
        f.collection = filterCollection;
        f.tier = filterTier;
        f.status = filterStatus;
        f.sort = sort;
        f.query = query;
        f.advanced.condition = advanced.condition;
        f.advanced.minPrice = advanced.minPrice;
        f.advanced.maxPrice = advanced.maxPrice;
        f.advanced.withPhoto = advanced.withPhoto;
        f.advanced.underWarranty = advanced.underWarranty;
        return f;
    }

    private void applySmart(SmartFilter f) {
        filterCollection = f.collection;
        filterTier = f.tier;
        filterStatus = f.status;
        sort = f.sort;
        advanced.condition = f.advanced.condition;
        advanced.minPrice = f.advanced.minPrice;
        advanced.maxPrice = f.advanced.maxPrice;
        advanced.withPhoto = f.advanced.withPhoto;
        advanced.underWarranty = f.advanced.underWarranty;
        if (!f.query.equals(query)) etSearch.setText(f.query);
        showSearchRow(!f.query.isEmpty());
        refreshAll();
    }

    /** Koleksi pintar yang sama persis dengan saringan sekarang, atau null. */
    private Models.Smart activeSmart() {
        SmartFilter now = currentFilter();
        for (Models.Smart s : repo.smartFilters()) if (SmartFilter.decode(s.spec).sameAs(now)) return s;
        return null;
    }

    /** Daftar koleksi pintar di atas lembar saringan. Ketuk untuk memakai, tekan lama untuk mengatur. */
    private void addSmart(NeoSheet s) {
        List<Models.Smart> smarts = repo.smartFilters();
        s.body().addView(Ui.label(ctx(), "Koleksi pintar"));
        if (smarts.isEmpty()) {
            TextView info = new TextView(ctx(), null, 0, R.style.Neo_Body);
            info.setText("Atur saringan di bawah, lalu simpan sebagai koleksi pintar supaya bisa dipakai lagi dengan sekali ketuk.");
            info.setTextSize(13);
            s.body().addView(info);
            return;
        }
        SmartFilter now = currentFilter();
        id.kurasi.app.ui.view.FlowLayout row = new id.kurasi.app.ui.view.FlowLayout(ctx());
        for (Models.Smart sm : smarts) {
            SmartFilter f = SmartFilter.decode(sm.spec);
            TextView chip = Ui.chip(ctx(), sm.name, f.sameAs(now), v -> {
                s.dismiss();
                applySmart(f);
            });
            chip.setOnLongClickListener(v -> {
                s.dismiss();
                manageSmart(sm);
                return true;
            });
            row.addView(chip);
        }
        s.body().addView(row);
        TextView hint = new TextView(ctx(), null, 0, R.style.Neo_Label);
        hint.setText("TEKAN LAMA UNTUK MENGGANTI NAMA ATAU MENGHAPUS");
        s.body().addView(hint);
    }

    private void saveSmart() {
        SmartFilter f = currentFilter();
        if (f.isEmpty()) {
            toast("Belum ada yang disaring. Pilih koleksi, tier, status, atau saringan lain dulu.");
            return;
        }
        Models.Smart same = activeSmart();
        if (same != null) {
            toast("Saringan ini sudah tersimpan sebagai " + same.name);
            return;
        }
        nameSheet("Simpan koleksi pintar", describe(f), null, name -> {
            repo.addSmartFilter(name, f.encode());
            toast("Koleksi pintar " + name + " tersimpan");
            refreshAll();
        });
    }

    private void manageSmart(Models.Smart sm) {
        nameSheet(sm.name, sm.name, sm, name -> {
            repo.renameSmartFilter(sm.id, name);
            refreshAll();
        });
    }

    /** Lembar berisi kolom nama. Untuk koleksi pintar yang sudah ada [existing], ada juga tombol hapusnya. */
    private void nameSheet(String title, String suggestion, Models.Smart existing,
                           java.util.function.Consumer<String> save) {
        NeoSheet s = new NeoSheet(ctx(), title);
        s.body().addView(Ui.label(ctx(), "Nama"));
        EditText name = new EditText(ctx(), null, 0, R.style.Neo_Input);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(suggestion);
        name.setSelectAllOnFocus(true);
        s.body().addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        s.addButton("Simpan", 0, () -> {
            String n = name.getText().toString().trim();
            save.accept(n.isEmpty() ? suggestion : n);
        });
        if (existing != null) {
            s.addButton("Hapus koleksi pintar ini", 2, () -> {
                repo.deleteSmartFilter(existing.id);
                toast("Koleksi pintar dihapus");
                refreshAll();
            });
        }
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Nama usulan dari isi saringan, misalnya "Kamera · Legendary · punya foto". */
    private String describe(SmartFilter f) {
        List<String> parts = new ArrayList<>();
        Collection col = f.collection > 0 ? repo.collection(f.collection) : null;
        if (col != null) parts.add(col.name);
        if (f.tier > 0) parts.add(Fmt.cap(Rarity.values()[f.tier - 1].label));
        if (f.status > 0) parts.add(STATUS_LABELS[f.status]);
        if (!f.advanced.condition.isEmpty()) parts.add(Fmt.cap(f.advanced.condition));
        if (f.advanced.maxPrice > 0) parts.add("di bawah " + Fmt.rpJt(f.advanced.maxPrice));
        else if (f.advanced.minPrice > 0) parts.add("di atas " + Fmt.rpJt(f.advanced.minPrice));
        if (f.advanced.withPhoto) parts.add("punya foto");
        if (f.advanced.underWarranty) parts.add("bergaransi");
        if (!f.query.isEmpty()) parts.add("\"" + f.query + "\"");
        String name = String.join(" · ", parts);
        if (name.isEmpty()) name = "Saringanku";
        return name.length() > 40 ? name.substring(0, 40).trim() : name;
    }

    /** Saring tier dan status dari hasil pencarian. */
    private List<Item> applyFilters(List<Item> items) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) {
            if (filterTier > 0 && Rarity.of(it.score).ordinal() != filterTier - 1) continue;
            if (filterStatus == 1 && !"OWNED".equals(it.status)) continue;
            if (filterStatus == 2 && !it.loaned) continue;
            if (filterStatus == 3 && !"SOLD".equals(it.status)) continue;
            if (filterStatus == 4 && !it.favorite) continue;
            if (!advanced.matches(it, System.currentTimeMillis())) continue;
            out.add(it);
        }
        // favorit naik ke atas; urutan pilihan tetap berlaku di dalam tiap kelompok
        Collections.sort(out, (a, b) -> Boolean.compare(b.favorite, a.favorite));
        return out;
    }

    private void refreshGrid() {
        // koleksi yang sudah dihapus dikembalikan ke "semua" sebelum daftar dibaca
        if (filterCollection != 0 && repo.collection(filterCollection) == null) filterCollection = 0;
        List<Item> items = applyFilters(repo.items(filterCollection, "NOT_WISHLIST", query, sort));
        shown = items;
        adapter.submit(items);
        if (picked != null) {
            // kartu yang tersaring keluar tidak boleh ikut kena aksi tanpa terlihat
            List<Long> visible = new ArrayList<>();
            for (Item it : items) visible.add(it.id);
            picked.retainAll(visible);
            selectBar.show(picked.size());
        }
        refreshDropdown(items.size());
        btnFilter.setSelected(filterStatus != 0 || sort != Repo.SORT_NEWEST || advanced.active());
        boolean noData = repo.ownedCount() == 0;
        boolean showEmpty = noData && filterCollection == 0 && query.isEmpty();
        empty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        // dua pesan kosong tidak boleh tampil bersamaan
        noResult.setVisibility(items.isEmpty() && !showEmpty ? View.VISIBLE : View.GONE);
    }

    // ------------------------------------------------------------ lembar bawah

    private void showFilter() {
        NeoSheet s = new NeoSheet(ctx(), "Status dan urutan");
        addSmart(s);
        s.body().addView(Ui.label(ctx(), "Status"));
        s.body().addView(chips(STATUS_LABELS, 2, filterStatus, i -> {
            filterStatus = i;
            refreshGrid();
        }));
        addAdvanced(s);
        s.body().addView(Ui.label(ctx(), "Urutkan"));
        s.body().addView(chips(SORT_LABELS, 2, sort, i -> {
            sort = i;
            refreshGrid();
        }));
        s.addButton("Selesai", 0, null);
        s.addButton("Simpan sebagai koleksi pintar", 1, this::saveSmart);
        s.addButton("Atur ulang", 1, () -> {
            filterStatus = 0;
            filterTier = 0;
            sort = Repo.SORT_NEWEST;
            advanced.clear();
            refreshAll();
        });
        s.show();
    }

    /** Kondisi, rentang harga, dan dua syarat tambahan. Daftar di belakang sheet langsung mengikuti. */
    private void addAdvanced(NeoSheet s) {
        s.body().addView(Ui.label(ctx(), "Kondisi"));
        String[] conditions = new String[Models.CONDITIONS.length + 1];
        conditions[0] = "Semua";
        int selected = 0;
        for (int i = 0; i < Models.CONDITIONS.length; i++) {
            conditions[i + 1] = Fmt.cap(Models.CONDITIONS[i]);
            if (Models.CONDITIONS[i].equals(advanced.condition)) selected = i + 1;
        }
        s.body().addView(chips(conditions, 3, selected, i -> {
            advanced.condition = i == 0 ? "" : Models.CONDITIONS[i - 1];
            refreshGrid();
        }));

        s.body().addView(Ui.label(ctx(), "Harga beli"));
        LinearLayout range = new LinearLayout(ctx());
        range.addView(priceInput("Paling murah", advanced.minPrice, v -> advanced.minPrice = v),
                new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(48), 1);
        second.setMarginStart(dp(8));
        range.addView(priceInput("Paling mahal", advanced.maxPrice, v -> advanced.maxPrice = v), second);
        s.body().addView(range);

        s.body().addView(Ui.label(ctx(), "Hanya yang"));
        LinearLayout extra = new LinearLayout(ctx());
        extra.setBaselineAligned(false);
        TextView photo = Ui.chip(ctx(), "Punya foto", advanced.withPhoto, null);
        photo.setOnClickListener(v -> {
            advanced.withPhoto = !advanced.withPhoto;
            photo.setSelected(advanced.withPhoto);
            refreshGrid();
        });
        TextView warranty = Ui.chip(ctx(), "Masih garansi", advanced.underWarranty, null);
        warranty.setOnClickListener(v -> {
            advanced.underWarranty = !advanced.underWarranty;
            warranty.setSelected(advanced.underWarranty);
            refreshGrid();
        });
        extra.addView(photo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        wl.setMarginStart(dp(8));
        extra.addView(warranty, wl);
        s.body().addView(extra);

        // tag hanya ditampilkan kalau sudah pernah dipakai; tag yang terpilih tetap muncul walau sudah tidak dipakai
        List<String> tags = repo.allTags();
        if (!advanced.tag.isEmpty() && !tags.contains(advanced.tag)) tags.add(0, advanced.tag);
        if (tags.isEmpty()) return;
        s.body().addView(Ui.label(ctx(), "Tag"));
        id.kurasi.app.ui.view.FlowLayout row = new id.kurasi.app.ui.view.FlowLayout(ctx());
        List<TextView> chips = new ArrayList<>();
        for (String t : tags) {
            TextView chip = Ui.chip(ctx(), "#" + t, t.equals(advanced.tag), null);
            chip.setOnClickListener(v -> {
                advanced.tag = t.equals(advanced.tag) ? "" : t;
                for (TextView c : chips) c.setSelected(c == chip && !advanced.tag.isEmpty());
                refreshGrid();
            });
            chips.add(chip);
            row.addView(chip);
        }
        s.body().addView(row);
    }

    private EditText priceInput(String hint, long value, java.util.function.LongConsumer apply) {
        EditText e = new EditText(ctx(), null, 0, R.style.Neo_Input);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.addTextChangedListener(new MoneyWatcher(e, () -> {
            apply.accept(Fmt.parseMoney(e.getText()));
            refreshGrid();
        }));
        if (value > 0) e.setText(String.valueOf(value));
        return e;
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
            t.setText("Semua aman. Tidak ada pinjaman jatuh tempo, barang yang hampir kedaluwarsa, garansi yang "
                    + "hampir habis, atau harga wishlist yang turun.");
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
                        : Attention.BORROWED.equals(note.screen) ? new Intent(ctx(), BorrowedActivity.class)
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
        int trashed = repo.trashCount();
        menuRow(s,
                menuTile(s, "Garansi", "Masa berlaku", R.drawable.ic_receipt, Neo.SKY, WarrantyActivity.class),
                menuTile(s, "Tempat sampah", trashed > 0 ? trashed + " item" : "Kosong",
                        R.drawable.ic_trash, Neo.ORANGE, TrashActivity.class));
        menuRow(s,
                menuTile(s, "Adu kartu", "Main berdua", R.drawable.ic_flash, Neo.PINK, DuelActivity.class),
                menuTile(s, "Kolase", "Gambar kartu-kartu", R.drawable.ic_image, Neo.SKY, CollageActivity.class));
        menuRow(s,
                menuTile(s, "Tebak harga", "Seberapa kenal?", R.drawable.ic_eye, Neo.ACCENT, GuessActivity.class),
                menuTile(s, "Pilih acak", "Kocok kartu", R.drawable.ic_shuffle, Neo.LAVENDER, RandomActivity.class));
        int careDue = 0;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        for (Models.Care t : repo.allCare()) if (id.kurasi.app.util.CareDue.isDue(t, now, tz)) careDue++;
        int places = repo.locations().size();
        menuRow(s,
                menuTile(s, "Perawatan", careDue > 0 ? careDue + " sudah waktunya" : "Jadwal rawat",
                        R.drawable.ic_bell, careDue > 0 ? Neo.ORANGE : Neo.MINT, CareActivity.class),
                menuTile(s, "Lokasi simpan", places > 0 ? places + " lokasi" : "Barang di mana",
                        R.drawable.ic_pin, Neo.CYAN, LocationsActivity.class));
        int tradeable = 0;
        for (Item it : repo.items(0, Models.S_OWNED, null)) if (it.tradeable) tradeable++;
        menuRow(s,
                menuTile(s, "Kalender", "Kejadian sebulan", R.drawable.ic_calendar, Neo.SKY, CalendarActivity.class),
                menuTile(s, "Pemakaian", "Jarang dipakai?", R.drawable.ic_usage, Neo.MINT, UsageActivity.class));
        menuRow(s,
                menuTile(s, "Siap tukar", tradeable > 0 ? tradeable + " barang" : "Daftar untuk teman",
                        R.drawable.ic_trade, Neo.PINK, TradeListActivity.class),
                menuTile(s, "Kelola koleksi", "Jenis dan isian", R.drawable.ic_grid, Neo.LAVENDER,
                        CollectionsActivity.class));
        int borrowed = repo.borrowed(true).size();
        menuRow(s,
                menuTile(s, "Pinjam dari teman", borrowed > 0 ? borrowed + " barang teman" : "Jangan lupa kembalikan",
                        R.drawable.ic_borrow, Neo.ACCENT, BorrowedActivity.class),
                menuTile(s, "Belanja", "Per tahun dan bulan", R.drawable.ic_chart, Neo.ORANGE, SpendingActivity.class));
        int ordered = repo.onOrder().size();
        int heirs = repo.heirs().size();
        menuRow(s,
                menuTile(s, "Pesanan", ordered > 0 ? ordered + " belum datang" : "Pre-order dan cicilan",
                        R.drawable.ic_receipt, Neo.SKY, OrdersActivity.class),
                menuTile(s, "Pewarisan", heirs > 0 ? heirs + " penerima" : "Nanti untuk siapa",
                        R.drawable.ic_heart, Neo.LAVENDER, HeirsActivity.class));
        menuRow(s,
                menuTile(s, "Tambah banyak", "Banyak foto sekaligus", R.drawable.ic_stack, Neo.CYAN,
                        BatchAddActivity.class),
                menuTile(s, "Pengaturan", "PIN, cadangan, dan pengingat", R.drawable.ic_tune, Neo.COMMON,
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
