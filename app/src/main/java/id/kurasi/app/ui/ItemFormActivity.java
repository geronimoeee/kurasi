package id.kurasi.app.ui;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import id.kurasi.app.R;
import id.kurasi.app.data.ItemCopy;
import id.kurasi.app.data.ItemPhotos;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.SetDef;
import id.kurasi.app.data.Repo;
import id.kurasi.app.data.SoldDate;
import id.kurasi.app.data.TrashRule;
import id.kurasi.app.notify.Notifier;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.ui.view.PhotoFit;
import id.kurasi.app.util.Budget;
import id.kurasi.app.util.Capacity;
import id.kurasi.app.util.Extras;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.NoBuy;
import id.kurasi.app.util.PhotoLabels;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;
import id.kurasi.app.util.SimilarPhotos;
import id.kurasi.app.util.Tags;
import id.kurasi.app.util.Vision;
import id.kurasi.app.util.WishWait;
import id.kurasi.app.widget.KurasiWidget;

/** Form tambah/ubah item. Kartu di atas ikut berubah secara langsung saat diisi. */
public class ItemFormActivity extends BaseActivity {
    private Repo repo;
    private List<Collection> cols;
    private Item item = new Item();
    private boolean editing;

    private LinearLayout form, tierBar;
    private CardView preview;
    private TextView tierCaption;
    private EditText etName, etPrice, etTarget, etNote, etSold, etLocation, etTradeWith, etTradeFrom, etBarcode,
            etGiftFrom, etGiftNote, etTags, etDeposit, etHeir, etHeirNote;
    /** Isi item di database saat layar dibuka; null untuk item baru. */
    private Item savedItem;
    /** Sisa batas belanja bulan ini, ikut berubah saat harga diketik. */
    private TextView budgetHint;
    private long budgetUsed;
    /** Sudah memilih Tetap simpan walau melewati batas belanja. */
    private boolean budgetConfirmed;
    /** Sudah memilih Tetap simpan walau koleksinya sudah penuh. */
    private boolean capacityConfirmed, waitConfirmed;
    /** Peringatan bahwa barang ini memutus tantangan tidak belanja. */
    private TextView streakHint;
    /** {hari sejak belanja terakhir, target}; dihitung sekali saat form dibangun. */
    private int[] noBuy;
    /** Tempat chip kelengkapan, dibangun ulang sendiri tanpa membangun seluruh form. */
    private LinearLayout extrasBox;
    /** Foto sampul terakhir yang sudah dicek kemiripannya, supaya tidak ditanyakan dua kali. */
    private String checkedPhoto;
    /** Barang terjual yang dilepas dengan cara ditukar. */
    private boolean trading;
    private ImageView thumb;
    private View removePhoto;
    private final Map<Long, Supplier<String>> getters = new HashMap<>();
    private File pendingCamera;
    private String initialSig;
    private boolean valueFollowsPrice = true;
    /** Status di database saat layar dibuka. */
    private boolean wasWishlist, wasLoaned;
    private String savedStatus;
    /** Kamera sedang mengisi foto tambahan, bukan sampul. */
    private boolean cameraForExtra;
    /** Kamera sedang memotret nota untuk dibaca. */
    private boolean cameraForReceipt;
    /** Foto yang sedang dipotong: -1 sampul, selain itu indeks foto tambahan. */
    private int cropping = -1;
    /** Sampul sebelum latarnya dihapus dan hasilnya, supaya bisa dikembalikan selama form masih terbuka. */
    private String beforeCutout, cutoutResult;
    private boolean busy;
    private static final String STATE_EXTRA = "extra", STATE_RECEIPT = "receiptCam", STATE_CROP = "crop",
            STATE_BEFORE_CUT = "beforeCut", STATE_CUT = "cut";
    private static final String STATE_ITEM = "item", STATE_SIG = "sig", STATE_CAMERA = "camera",
            STATE_TRADING = "trading";
    /** Id item yang disalin menjadi item baru. */
    static final String EXTRA_COPY = "copyFrom";
    /** Item baru langsung dicatat sebagai pesanan yang belum datang. */
    static final String EXTRA_PREORDER = "preorder";

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) importPhoto(uri);
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> pickMore = registerForActivityResult(
            new ActivityResultContracts.PickMultipleVisualMedia(ItemPhotos.MAX), this::importMore);
    private final ActivityResultLauncher<Uri> takePhoto = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (ok && pendingCamera != null) finishCamera();
            });
    private final ActivityResultLauncher<Intent> cropPhoto = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() != RESULT_OK || r.getData() == null) return;
                String path = r.getData().getStringExtra(CropActivity.EXTRA_PATH);
                if (path == null) return;
                syncFromViews();
                if (cropping < 0) item.photo = path;
                else if (cropping < item.morePhotos.size()) item.morePhotos.set(cropping, path);
                buildForm();
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> pickReceipt = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) importReceipt(uri);
            });
    private final ActivityResultLauncher<String> askCamera = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) launchCamera();
                else toast("Izin kamera ditolak. Aktifkan lewat Pengaturan HP untuk memakai kamera, atau pilih foto dari Galeri.");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_item_form);
        repo = Repo.get(this);
        cols = repo.collections();
        if (cols.isEmpty()) {
            toast("Buat koleksi dulu sebelum menambah item");
            startActivity(new Intent().setClassName(this, "id.kurasi.app.ui.CollectionsActivity"));
            finish();
            return;
        }

        form = findViewById(R.id.form);
        tierBar = findViewById(R.id.tierBar);
        preview = findViewById(R.id.preview);
        tierCaption = findViewById(R.id.tierCaption);
        preview.setCompact(false);

        long id = getIntent().getLongExtra("id", 0);
        // aplikasi sempat ditutup Android (misalnya saat kamera terbuka): lanjutkan isian yang tersimpan
        Item restored = savedInstanceState == null ? null : (Item) savedInstanceState.getSerializable(STATE_ITEM);
        if (restored != null) {
            item = restored;
            editing = item.id > 0;
            String camera = savedInstanceState.getString(STATE_CAMERA);
            if (camera != null) pendingCamera = new File(camera);
            cameraForExtra = savedInstanceState.getBoolean(STATE_EXTRA);
            cameraForReceipt = savedInstanceState.getBoolean(STATE_RECEIPT);
            cropping = savedInstanceState.getInt(STATE_CROP, -1);
            beforeCutout = savedInstanceState.getString(STATE_BEFORE_CUT);
            cutoutResult = savedInstanceState.getString(STATE_CUT);
            trading = savedInstanceState.getBoolean(STATE_TRADING);
        } else if (id > 0) {
            Item loaded = repo.item(id);
            if (loaded != null) {
                item = loaded;
                editing = true;
            }
        }
        long copyFrom = getIntent().getLongExtra(EXTRA_COPY, 0);
        Item source = copyFrom > 0 ? repo.item(copyFrom) : null;
        if (restored == null && source != null) {
            item = ItemCopy.of(source, System.currentTimeMillis());
        } else if (restored == null && !editing) {
            item.collectionId = getIntent().getLongExtra("collectionId", 0);
            if (item.collectionId == 0) item.collectionId = cols.get(0).id;
            item.acquiredAt = System.currentTimeMillis();
            if (getIntent().getBooleanExtra("wishlist", false)) {
                item.status = Models.S_WISHLIST;
                item.waitUntil = WishWait.until(System.currentTimeMillis(),
                        Prefs.wishWaitDays(this));
            }
            // misalnya barang hasil tukar yang dicatat dari kartu barang yang ditukar
            String name = getIntent().getStringExtra("name");
            if (name != null) item.name = name;
            String note = getIntent().getStringExtra("note");
            if (note != null) item.note = note;
            // dari scan barcode yang belum ada di koleksi
            String barcode = getIntent().getStringExtra("barcode");
            if (barcode != null) item.barcode = barcode;
            if (getIntent().getBooleanExtra(EXTRA_PREORDER, false) && Models.S_OWNED.equals(item.status)) {
                item.onOrder = true;
            }
        }
        if (restored == null) trading = item.traded();

        ((TextView) findViewById(R.id.title)).setText(editing ? "UBAH ITEM"
                : source != null ? "SALIN ITEM" : "ITEM BARU");
        findViewById(R.id.btnBack).setOnClickListener(v -> closeOrAsk(this::isDirty));
        guardBack(this::isDirty);
        View del = findViewById(R.id.btnDelete);
        if (editing) {
            del.setVisibility(View.VISIBLE);
            del.setOnClickListener(v -> confirmDelete());
        }
        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        valueFollowsPrice = !editing || repo.valueFollowsPrice(item.id);
        Item saved = editing ? repo.item(item.id) : null;
        savedItem = saved;
        wasWishlist = saved != null && Models.S_WISHLIST.equals(saved.status);
        wasLoaned = saved != null && saved.loaned;
        savedStatus = saved == null ? null : saved.status;
        if (item.morePhotos == null) item.morePhotos = new ArrayList<>();
        buildForm();
        initialSig = restored != null ? savedInstanceState.getString(STATE_SIG) : signature();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (form == null) return;
        syncFromViews();
        out.putSerializable(STATE_ITEM, item);
        out.putString(STATE_SIG, initialSig);
        if (pendingCamera != null) out.putString(STATE_CAMERA, pendingCamera.getAbsolutePath());
        out.putBoolean(STATE_EXTRA, cameraForExtra);
        out.putBoolean(STATE_RECEIPT, cameraForReceipt);
        out.putInt(STATE_CROP, cropping);
        if (beforeCutout != null) out.putString(STATE_BEFORE_CUT, beforeCutout);
        if (cutoutResult != null) out.putString(STATE_CUT, cutoutResult);
        out.putBoolean(STATE_TRADING, trading);
    }

    /** Ringkasan isian saat ini, dipakai untuk mengetahui apakah ada perubahan yang belum disimpan. */
    private String signature() {
        syncFromViews();
        return item.name + "|" + item.price + "|" + item.targetPrice + "|" + item.note + "|" + item.condition
                + "|" + item.status + "|" + item.collectionId + "|" + item.setId + "|" + item.photo
                + "|" + item.acquiredAt + "|" + item.soldPrice + "|" + item.tierOverride
                + "|" + new java.util.TreeMap<>(item.values) + "|" + item.soldAt + "|" + item.morePhotos
                + "|" + item.receiptPhoto + "|" + item.store + "|" + item.location + "|" + trading
                + "|" + item.tradeWith + "|" + item.tradeFrom + "|" + item.barcode + "|" + item.expiresAt
                + "|" + item.giftFrom + "|" + item.giftNote + "|" + item.tags + "|" + item.onOrder
                + "|" + item.deposit + "|" + item.payDue + "|" + item.arriveEta + "|" + item.extras
                + "|" + item.waitUntil + "|" + item.heir + "|" + item.heirNote;
    }

    private boolean isDirty() {
        return initialSig != null && !initialSig.equals(signature());
    }

    private void confirmDelete() {
        NeoSheet s = new NeoSheet(this, "Hapus item?");
        TextView warning = new TextView(this, null, 0, R.style.Neo_Body);
        warning.setText((wasLoaned ? "Barang ini masih tercatat dipinjam. " : "")
                + "Item dipindahkan ke tempat sampah beserta riwayatnya, dan bisa dipulihkan selama "
                + TrashRule.KEEP_DAYS + " hari lewat Pengaturan.");
        warning.setTextSize(14);
        s.body().addView(warning);
        s.addButton("Ya, hapus", 2, () -> {
            List<Long> trashed = repo.trashItem(item.id);
            KurasiWidget.refresh(this);
            android.content.Context app = getApplicationContext();
            Undo.offer("Dipindahkan ke tempat sampah", () -> {
                for (long trashId : trashed) Repo.get(app).restoreTrash(trashId);
                KurasiWidget.refresh(app);
            });
            finish();
        })
                .addButton("Batal", 1, null)
                .show();
    }

    private Collection current() {
        for (Collection c : cols) if (c.id == item.collectionId) return c;
        item.collectionId = cols.get(0).id;
        return cols.get(0);
    }

    // ============================================================ FORM

    private void buildForm() {
        syncFromViews();
        form.removeAllViews();
        getters.clear();
        etName = etPrice = etTarget = etNote = etSold = etLocation = etTradeWith = etTradeFrom = etBarcode = null;
        etGiftFrom = etGiftNote = etTags = etDeposit = etHeir = etHeirNote = null;
        budgetHint = null;
        streakHint = null;
        extrasBox = null;
        Collection cur = current();
        boolean wish = Models.S_WISHLIST.equals(item.status);

        // Koleksi
        form.addView(Ui.label(this, "Koleksi"));
        List<String> names = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < cols.size(); i++) {
            names.add(cols.get(i).name);
            if (cols.get(i).id == cur.id) sel = i;
        }
        form.addView(chipGroup(names, sel, false, i -> {
            syncFromViews();
            item.collectionId = cols.get(i).id;
            item.setId = 0;
            buildForm();
        }));

        // Status
        form.addView(Ui.label(this, "Status"));
        String[] st = {Models.S_OWNED, Models.S_WISHLIST, Models.S_SOLD};
        int ss = 0;
        for (int i = 0; i < st.length; i++) if (st[i].equals(item.status)) ss = i;
        List<String> stLabels = new ArrayList<>();
        stLabels.add("Dimiliki");
        stLabels.add("Wishlist");
        stLabels.add("Terjual");
        form.addView(chipGroup(stLabels, ss, false, i -> {
            syncFromViews();
            // incaran yang akhirnya dibeli: usia barang dihitung dari hari ini, bukan dari saat dicatat sebagai incaran
            if (wasWishlist && Models.S_WISHLIST.equals(item.status) && !Models.S_WISHLIST.equals(st[i])) {
                item.acquiredAt = System.currentTimeMillis();
            }
            // barang yang baru dijual: tanggal jualnya diisi hari ini, masih bisa diganti
            if (Models.S_SOLD.equals(st[i]) && !Models.S_SOLD.equals(savedStatus) && item.soldAt == 0) {
                item.soldAt = System.currentTimeMillis();
            }
            // barang yang baru dijadikan incaran mendapat masa tunggu bawaan
            if (Models.S_WISHLIST.equals(st[i]) && !Models.S_WISHLIST.equals(item.status) && item.waitUntil == 0) {
                item.waitUntil = WishWait.until(System.currentTimeMillis(),
                        Prefs.wishWaitDays(this));
            }
            item.status = st[i];
            buildForm();
        }));

        // Foto
        form.addView(Ui.label(this, "Foto"));
        LinearLayout photoRow = new LinearLayout(this);
        photoRow.setOrientation(LinearLayout.HORIZONTAL);
        photoRow.setBaselineAligned(false);
        photoRow.setGravity(Gravity.CENTER_VERTICAL);
        thumb = new ImageView(this);
        thumb.setBackgroundResource(R.drawable.bg_input);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setPadding(dp(3), dp(3), dp(3), dp(3));
        thumb.setClipToOutline(true);
        thumb.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
            }
        });
        photoRow.addView(thumb, new LinearLayout.LayoutParams(dp(76), dp(76)));
        updateThumb();
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, dp(52), 1);
        bl.setMarginStart(dp(12));
        photoRow.addView(Ui.oneLine(Ui.button(this, "Kamera", 1, v -> openCamera())), bl);
        LinearLayout.LayoutParams bl2 = new LinearLayout.LayoutParams(0, dp(52), 1);
        bl2.setMarginStart(dp(12));
        photoRow.addView(Ui.oneLine(Ui.button(this, "Galeri", 1, v -> pickPhoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()))), bl2);
        form.addView(photoRow);
        if (!item.photo.isEmpty()) {
            LinearLayout tools = new LinearLayout(this);
            tools.setBaselineAligned(false);
            boolean cut = beforeCutout != null && item.photo.equals(cutoutResult);
            tools.addView(tool("Putar", v -> rotate(item.photo, path -> item.photo = path)),
                    new LinearLayout.LayoutParams(0, dp(50), 1));
            tools.addView(tool("Potong", v -> crop(-1)), toolParams());
            tools.addView(tool(cut ? "Foto asli" : "Hapus latar", v -> {
                if (cut) {
                    syncFromViews();
                    item.photo = beforeCutout;
                    beforeCutout = null;
                    cutoutResult = null;
                    buildForm();
                } else {
                    cutout();
                }
            }), toolParams());
            form.addView(tools, Ui.fullWidth(this, 50, 10));
            form.addView(Ui.button(this, "Saran koleksi dan tag dari foto", 1, v -> suggestFromPhoto()),
                    Ui.fullWidth(this, 50, 10));
        }
        removePhoto = Ui.button(this, "Hapus foto", 1, v -> {
            ItemPhotos.removeCover(item);
            buildForm();
        });
        form.addView(removePhoto, Ui.fullWidth(this, 50, 10));
        removePhoto.setVisibility(item.photo == null || item.photo.isEmpty() ? View.GONE : View.VISIBLE);
        if (!item.photo.isEmpty()) addMorePhotos();

        // Nama + harga
        form.addView(Ui.label(this, "Nama"));
        etName = input("Nama item", item.name, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        form.addView(Ui.label(this, wish ? "Harga sekarang" : "Harga beli"));
        etPrice = input("Rp 0", item.price == 0 ? "" : String.format(new java.util.Locale("id", "ID"), "%,d", item.price),
                InputType.TYPE_CLASS_NUMBER);
        etPrice.addTextChangedListener(new MoneyWatcher(etPrice, this::updatePreview));
        if (!wish && Prefs.monthlyLimit(this) > 0) {
            budgetUsed = repo.spendThisMonth();
            budgetHint = new TextView(this, null, 0, R.style.Neo_Label);
            budgetHint.setTextSize(10);
            form.addView(budgetHint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        noBuy = null;
        int target = Prefs.noBuyTarget(this);
        if (!wish && target > 0 && (savedItem == null || Models.S_WISHLIST.equals(savedItem.status))) {
            int current = NoBuy.streak(repo.purchaseDates(), System.currentTimeMillis(),
                    java.util.TimeZone.getDefault())[0];
            if (current > 0) {
                noBuy = new int[]{current, target};
                streakHint = new TextView(this, null, 0, R.style.Neo_Label);
                streakHint.setTextSize(10);
                form.addView(streakHint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        if (!wish) {
            boolean hasReceipt = item.receiptPhoto != null && !item.receiptPhoto.isEmpty();
            form.addView(Ui.button(this, hasReceipt ? "Baca ulang foto nota" : "Isi dari foto nota", 1,
                    v -> receiptSource(hasReceipt)), Ui.fullWidth(this, 50, 10));
        }
        if (wish) {
            form.addView(Ui.label(this, "Target harga (kamu diingatkan kalau harganya sudah di bawah ini)"));
            etTarget = input("Rp 0", item.targetPrice == 0 ? ""
                    : String.format(new java.util.Locale("id", "ID"), "%,d", item.targetPrice), InputType.TYPE_CLASS_NUMBER);
            etTarget.addTextChangedListener(new MoneyWatcher(etTarget, null));
            addWait();
        }
        if (Models.S_OWNED.equals(item.status)) addPreOrder();
        if (Models.S_SOLD.equals(item.status)) {
            form.addView(Ui.label(this, "Dilepas dengan cara"));
            List<String> ways = new ArrayList<>();
            ways.add("Dijual");
            ways.add("Ditukar");
            form.addView(chipGroup(ways, trading ? 1 : 0, false, i -> {
                syncFromViews();
                trading = i == 1;
                buildForm();
            }));
            if (trading) {
                form.addView(Ui.label(this, "Ditukar dengan barang apa"));
                etTradeWith = input("Misalnya Nikon FM2", item.tradeWith,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
                form.addView(Ui.label(this, "Teman tukar (opsional)"));
                etTradeFrom = input("Nama teman", item.tradeFrom,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            } else {
                form.addView(Ui.label(this, "Harga jual (opsional, untuk melihat untung rugi)"));
                etSold = input("Rp 0", item.soldPrice == 0 ? ""
                        : String.format(new java.util.Locale("id", "ID"), "%,d", item.soldPrice), InputType.TYPE_CLASS_NUMBER);
                etSold.addTextChangedListener(new MoneyWatcher(etSold, null));
            }
            form.addView(Ui.label(this, trading ? "Tanggal tukar" : "Tanggal jual"));
            form.addView(dateButton(item.soldAt, true, ms -> item.soldAt = ms));
        }

        // Kondisi
        form.addView(Ui.label(this, "Kondisi"));
        List<String> conds = new ArrayList<>();
        int cs = 0;
        for (int i = 0; i < Models.CONDITIONS.length; i++) {
            conds.add(Fmt.cap(Models.CONDITIONS[i]));
            if (Models.CONDITIONS[i].equals(item.condition)) cs = i;
        }
        form.addView(chipGroup(conds, cs, false, i -> {
            item.condition = Models.CONDITIONS[i];
            updatePreview();
        }));

        // Kelengkapan: dus, nota, aksesori. Ikut menambah skor dan tertulis di iklan jual
        if (!wish) {
            form.addView(Ui.label(this, "Kelengkapan (ketuk untuk menandai ada)"));
            extrasBox = new LinearLayout(this);
            extrasBox.setOrientation(LinearLayout.VERTICAL);
            form.addView(extrasBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            buildExtras();
        }

        // Tingkat kelangkaan: otomatis dari skor, atau diatur sendiri
        form.addView(Ui.label(this, "Tingkat kelangkaan"));
        List<String> tiers = new ArrayList<>();
        tiers.add("Otomatis");
        for (Rarity r : Rarity.values()) tiers.add(Fmt.cap(r.label));
        form.addView(chipGroup(tiers, item.tierOverride + 1, false, i -> {
            item.tierOverride = i - 1;
            updatePreview();
        }));

        // Tanggal beli
        if (!wish) {
            form.addView(Ui.label(this, item.onOrder && Models.S_OWNED.equals(item.status) ? "Tanggal pesan"
                    : "Tanggal beli"));
            form.addView(dateButton(item.acquiredAt, true, ms -> {
                item.acquiredAt = ms;
                updatePreview();
            }));

            // Hadiah dari teman atau keluarga, supaya ingat siapa yang memberi dan bisa berterima kasih
            form.addView(Ui.label(this, "Hadiah dari (kosongkan kalau beli sendiri)"));
            etGiftFrom = input("Misalnya Kakak", item.giftFrom,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            form.addView(Ui.label(this, "Acara hadiah (opsional)"));
            etGiftNote = input("Misalnya Ulang tahun ke-22", item.giftNote,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }

        // Set
        List<SetDef> sets = repo.sets();
        if (!wish && !sets.isEmpty()) {
            form.addView(Ui.label(this, "Bagian dari set"));
            List<String> sl = new ArrayList<>();
            sl.add("Tanpa set");
            int si = 0;
            for (int i = 0; i < sets.size(); i++) {
                sl.add(sets.get(i).name);
                if (sets.get(i).id == item.setId) si = i + 1;
            }
            form.addView(chipGroup(sl, si, false, i -> item.setId = i == 0 ? 0 : sets.get(i - 1).id));
        }

        // Lokasi simpan, hanya untuk barang yang ada di tangan
        if (Models.S_OWNED.equals(item.status)) addLocation();

        // Kedaluwarsa untuk barang habis pakai: roll film, baterai, pupuk, tinta
        if (Models.S_OWNED.equals(item.status)) {
            form.addView(Ui.label(this, "Tanggal kedaluwarsa (opsional, untuk barang habis pakai)"));
            form.addView(dateButton(item.expiresAt, false, ms -> {
                syncFromViews();
                item.expiresAt = ms;
                buildForm();
            }));
            if (item.expiresAt > 0) {
                FlowLayout clear = new FlowLayout(this);
                clear.addView(Ui.chip(this, "Hapus tanggal kedaluwarsa", false, v -> {
                    syncFromViews();
                    item.expiresAt = 0;
                    buildForm();
                }));
                form.addView(clear);
            }
        }

        // Field dinamis koleksi
        for (FieldDef f : cur.fields) addDynamicField(f);

        // Barcode kemasan, supaya bisa dicek lewat scan sebelum membeli lagi
        form.addView(Ui.label(this, "Barcode atau ISBN (opsional)"));
        etBarcode = input("Angka di bawah garis barcode", item.barcode,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);

        // Tag bebas, untuk mengelompokkan lintas koleksi
        form.addView(Ui.label(this, "Tag (pisahkan dengan koma)"));
        etTags = input("Misalnya langka, edisi terbatas", item.tags,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        addTagSuggestions();

        // Rencana pewarisan: nanti barang ini untuk siapa
        if (Models.S_OWNED.equals(item.status)) addHeir();

        // Catatan
        form.addView(Ui.label(this, "Catatan"));
        etNote = input("Opsional: tempat beli, cerita di baliknya, dll.", item.note, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etNote.setSingleLine(false);
        etNote.setMinLines(2);
        etNote.setGravity(Gravity.TOP);
        etNote.setPadding(dp(14), dp(12), dp(14), dp(12));

        updatePreview();
    }

    /** Barang yang sudah dibeli tetapi masih dipesan: uang muka, pelunasan, dan perkiraan tiba. */
    private void addPreOrder() {
        form.addView(Ui.label(this, "Barangnya sudah di tangan?"));
        List<String> ways = new ArrayList<>();
        ways.add("Sudah di tangan");
        ways.add("Masih dipesan (PO)");
        form.addView(chipGroup(ways, item.onOrder ? 1 : 0, false, i -> {
            syncFromViews();
            item.onOrder = i == 1;
            buildForm();
        }));
        if (!item.onOrder) return;
        form.addView(Ui.label(this, "Sudah dibayar (uang muka atau cicilan)"));
        etDeposit = input("Rp 0", item.deposit == 0 ? ""
                : String.format(new java.util.Locale("id", "ID"), "%,d", item.deposit), InputType.TYPE_CLASS_NUMBER);
        etDeposit.addTextChangedListener(new MoneyWatcher(etDeposit, null));
        form.addView(Ui.label(this, "Pelunasan paling lambat (opsional)"));
        form.addView(dateButton(item.payDue, false, ms -> {
            syncFromViews();
            item.payDue = ms;
            buildForm();
        }));
        if (item.payDue > 0) form.addView(clearChip("Hapus tanggal pelunasan", () -> item.payDue = 0));
        form.addView(Ui.label(this, "Perkiraan tiba (opsional)"));
        form.addView(dateButton(item.arriveEta, false, ms -> {
            syncFromViews();
            item.arriveEta = ms;
            buildForm();
        }));
        if (item.arriveEta > 0) form.addView(clearChip("Hapus perkiraan tiba", () -> item.arriveEta = 0));
    }

    /** Chip kecil untuk mengosongkan satu tanggal opsional. */
    private View clearChip(String text, Runnable clear) {
        FlowLayout row = new FlowLayout(this);
        row.addView(Ui.chip(this, text, false, v -> {
            syncFromViews();
            clear.run();
            buildForm();
        }));
        return row;
    }

    /** Masa tunggu barang incaran sebelum boleh dibeli. Pilihan terakhir dipakai lagi untuk incaran berikutnya. */
    private void addWait() {
        form.addView(Ui.label(this, "Tunggu dulu sebelum membeli"));
        int[] choices = WishWait.CHOICES;
        List<String> labels = new ArrayList<>();
        int sel = item.waitUntil == 0 ? 0 : -1;
        for (int d : choices) labels.add(WishWait.label(d));
        form.addView(chipGroup(labels, sel, false, i -> {
            syncFromViews();
            item.waitUntil = WishWait.until(System.currentTimeMillis(), choices[i]);
            Prefs.setWishWaitDays(this, choices[i]);
            buildForm();
        }));
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setTextSize(10);
        hint.setText((item.waitUntil > 0 ? "Menunggu sampai " + Fmt.date(item.waitUntil)
                + ". Setelah itu kamu ditanya apakah masih mau."
                : "Tanpa masa tunggu. Pilih supaya tidak membeli karena terbawa suasana.")
                .toUpperCase(java.util.Locale.ROOT));
        form.addView(hint);
    }

    /** Chip kelengkapan barang: terpilih berarti ada. Tekan lama untuk membuang dari daftar. */
    private void buildExtras() {
        if (extrasBox == null) return;
        extrasBox.removeAllViews();
        FlowLayout have = new FlowLayout(this);
        List<Extras.Part> parts = Extras.parse(item.extras);
        for (Extras.Part p : parts) {
            TextView chip = Ui.chip(this, p.name, p.have, null);
            chip.setOnClickListener(v -> {
                item.extras = Extras.set(item.extras, p.name, !p.have);
                // dibangun ulang supaya ringkasan "n dari m ada" ikut berubah
                buildExtras();
                updatePreview();
            });
            chip.setOnLongClickListener(v -> {
                item.extras = Extras.remove(item.extras, p.name);
                buildExtras();
                updatePreview();
                return true;
            });
            chip.setContentDescription(p.name + (p.have ? ", ada" : ", tidak ada")
                    + ". Ketuk untuk mengganti, tekan lama untuk membuang.");
            have.addView(chip);
        }
        if (!parts.isEmpty()) extrasBox.addView(have);
        FlowLayout add = new FlowLayout(this);
        if (parts.size() < Extras.MAX) {
            for (String s : Extras.suggestions(current().template)) {
                boolean known = false;
                for (Extras.Part p : parts) if (p.name.equalsIgnoreCase(s)) known = true;
                if (known) continue;
                add.addView(Ui.chip(this, "+ " + s, false, v -> {
                    item.extras = Extras.add(item.extras, s, true);
                    buildExtras();
                    updatePreview();
                }));
            }
            add.addView(Ui.chip(this, "+ Lainnya", false, v -> addExtraSheet()));
        }
        extrasBox.addView(add);
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setTextSize(10);
        String sum = Extras.summary(item.extras);
        hint.setText((sum.isEmpty() ? "Catat dus, nota, dan aksesori. Barang lengkap mendapat skor lebih tinggi."
                : sum + " · tekan lama untuk membuang").toUpperCase(java.util.Locale.ROOT));
        extrasBox.addView(hint);
    }

    private void addExtraSheet() {
        NeoSheet s = new NeoSheet(this, "Kelengkapan lain");
        EditText name = new EditText(this, null, 0, R.style.Neo_Input);
        name.setHint("Misalnya Strap kulit");
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        s.body().addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.addButton("Tambah, ada", 0, () -> {
            item.extras = Extras.add(item.extras, name.getText().toString(), true);
            buildExtras();
            updatePreview();
        });
        s.addButton("Tambah, tidak ada", 1, () -> {
            item.extras = Extras.add(item.extras, name.getText().toString(), false);
            buildExtras();
            updatePreview();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Nanti barang ini untuk siapa, dengan nama yang pernah dipakai sebagai pilihan cepat. */
    private void addHeir() {
        form.addView(Ui.label(this, "Nanti untuk siapa (rencana pewarisan, opsional)"));
        etHeir = input("Misalnya Adik", item.heir, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        List<String[]> known = repo.heirs();
        if (!known.isEmpty()) {
            FlowLayout chips = new FlowLayout(this);
            for (int i = 0; i < Math.min(6, known.size()); i++) {
                String who = known.get(i)[0];
                chips.addView(Ui.chip(this, who, who.equalsIgnoreCase(item.heir), v -> {
                    if (etHeir == null) return;
                    etHeir.setText(who);
                    etHeir.setSelection(who.length());
                }));
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.topMargin = dp(8);
            form.addView(chips, cl);
        }
        form.addView(Ui.label(this, "Pesan untuk penerimanya (opsional)"));
        etHeirNote = input("Misalnya Rawat baik-baik, ini kamera pertamaku", item.heirNote,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    }

    /**
     * Barang yang dibeli sekarang memutus tantangan tidak belanja. Hadiah, harga kosong, dan tanggal beli sebelum
     * belanja terakhir atau di masa depan tidak memutusnya.
     */
    private void updateStreakHint() {
        if (streakHint == null || noBuy == null) return;
        long now = System.currentTimeMillis();
        int ago = id.kurasi.app.util.CareDue.daysLeft(now, item.acquiredAt, java.util.TimeZone.getDefault());
        boolean counts = item.price > 0 && item.giftFrom.trim().isEmpty() && item.acquiredAt > 0
                && item.acquiredAt <= now && ago < noBuy[0];
        streakHint.setVisibility(counts ? View.VISIBLE : View.GONE);
        streakHint.setText(("Tantangan " + noBuy[0] + " hari tanpa belanja mulai lagi dari nol")
                .toUpperCase(java.util.Locale.ROOT));
    }

    /** Tebak koleksi dan tag dari foto sampul dengan ML Kit, lalu pilih mana yang dipakai. */
    private void suggestFromPhoto() {
        if (busy || item.photo.isEmpty()) return;
        busy = true;
        toast("Mengenali isi foto…");
        Vision.labels(this, item.photo, this::toast,
                new Vision.Done<List<String>>() {
                    @Override
                    public void ok(List<String> labels) {
                        busy = false;
                        if (isFinishing() || isDestroyed()) return;
                        showSuggestion(PhotoLabels.suggest(labels));
                    }

                    @Override
                    public void fail(String message) {
                        busy = false;
                        toast(message);
                    }
                });
    }

    private void showSuggestion(PhotoLabels.Suggestion sug) {
        syncFromViews();
        Collection match = PhotoLabels.collectionFor(sug.template, cols);
        List<String> mine = Tags.list(item.tags);
        List<String> fresh = new ArrayList<>();
        for (String t : sug.tags) if (!mine.contains(t)) fresh.add(t);
        boolean moveTo = match != null && match.id != item.collectionId;
        NeoSheet s = new NeoSheet(this, "Saran dari foto");
        if (!moveTo && fresh.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText(sug.tags.isEmpty() ? "Isi fotonya belum dikenali. Coba foto barangnya lebih dekat dengan latar polos."
                    : "Saran dari foto ini sudah terpasang semua.");
            none.setTextSize(14);
            s.body().addView(none);
            s.addButton("Oke", 0, null).show();
            return;
        }
        boolean[] useCol = {moveTo};
        if (moveTo) {
            s.body().addView(Ui.label(this, "Koleksi"));
            FlowLayout row = new FlowLayout(this);
            TextView chip = Ui.chip(this, "Pindah ke " + match.name, true, null);
            chip.setOnClickListener(v -> {
                useCol[0] = !useCol[0];
                chip.setSelected(useCol[0]);
            });
            row.addView(chip);
            s.body().addView(row);
        }
        List<String> picked = new ArrayList<>(fresh);
        if (!fresh.isEmpty()) {
            s.body().addView(Ui.label(this, "Tag"));
            FlowLayout row = new FlowLayout(this);
            for (String t : fresh) {
                TextView chip = Ui.chip(this, "#" + t, true, null);
                chip.setOnClickListener(v -> {
                    if (picked.remove(t)) chip.setSelected(false);
                    else {
                        picked.add(t);
                        chip.setSelected(true);
                    }
                });
                row.addView(chip);
            }
            s.body().addView(row);
        }
        s.addButton("Pakai yang terpilih", 0, () -> {
            syncFromViews();
            String tags = item.tags;
            for (String t : picked) tags = Tags.add(tags, t);
            item.tags = tags;
            if (useCol[0]) {
                item.collectionId = match.id;
                item.setId = 0;
            }
            buildForm();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Foto sampul baru dibandingkan dengan sampul kartu lain; kalau mirip, tawarkan membuka kartu itu. */
    private void checkSimilar(String path) {
        if (path == null || path.isEmpty() || path.equals(checkedPhoto)) return;
        checkedPhoto = path;
        long self = item.id;
        android.content.Context app = getApplicationContext();
        io.execute(() -> {
            List<Item> found = SimilarPhotos.find(app, path, self, 3);
            if (found.isEmpty()) return;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !path.equals(item.photo)) return;
                similarSheet(found);
            });
        });
    }

    private void similarSheet(List<Item> found) {
        NeoSheet s = new NeoSheet(this, "Sepertinya sudah punya");
        TextView info = new TextView(this, null, 0, R.style.Neo_Body);
        info.setText(found.size() == 1 ? "Foto ini mirip sekali dengan sampul kartu yang sudah ada."
                : "Foto ini mirip sekali dengan sampul " + found.size() + " kartu yang sudah ada.");
        info.setTextSize(14);
        s.body().addView(info);
        for (Item it : found) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBaselineAligned(false);
            row.setBackground(Neo.flat(this, Neo.PAPER, 14));
            row.setPadding(dp(8), dp(8), dp(12), dp(8));
            row.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(52), dp(52)));
            TextView name = new TextView(this, null, 0, R.style.Neo_Body);
            name.setText(it.name + "\n" + it.code + " · " + (Models.S_WISHLIST.equals(it.status) ? "wishlist"
                    : Models.S_SOLD.equals(it.status) ? "terjual" : "dimiliki"));
            name.setTextSize(14);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            nl.setMarginStart(dp(10));
            row.addView(name, nl);
            row.setOnClickListener(v -> {
                s.dismiss();
                startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id));
            });
            row.setContentDescription(it.name + ", ketuk untuk membuka kartunya");
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.topMargin = dp(10);
            s.body().addView(row, rl);
        }
        s.addButton("Lanjut mengisi", 0, null);
        s.show();
    }

    /** Kolom lokasi simpan dengan pilihan cepat dari lokasi yang sudah pernah dipakai. */
    private void addLocation() {
        form.addView(Ui.label(this, "Lokasi simpan (opsional)"));
        etLocation = input("Misalnya Rak buku atas, Kotak sepatu 2", item.location,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        List<String[]> known = repo.locations();
        if (known.isEmpty()) return;
        FlowLayout chips = new FlowLayout(this);
        int shown = 0;
        for (String[] l : known) {
            if (shown == 8) break;
            String place = l[0];
            TextView chip = Ui.chip(this, place, place.equalsIgnoreCase(item.location), v -> {
                if (etLocation == null) return;
                etLocation.setText(place);
                etLocation.setSelection(place.length());
            });
            chips.addView(chip);
            shown++;
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = dp(8);
        form.addView(chips, cl);
    }

    private EditText input(String hint, String value, int type) {
        EditText e = new EditText(this, null, 0, R.style.Neo_Input);
        e.setHint(hint);
        e.setInputType(type);
        // kolom satu baris memakai tombol "Next" di keyboard supaya bisa lanjut ke isian berikutnya
        if ((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0) {
            e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        }
        e.setText(value);
        e.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updatePreview();
            }
        });
        form.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private void addDynamicField(FieldDef f) {
        form.addView(Ui.label(this, f.name));
        String existing = item.values.get(f.id);
        switch (f.type) {
            case Models.T_CHOICE: {
                List<String> opts = f.optionList();
                final String[] holder = {existing == null ? "" : existing};
                int sel = opts.indexOf(holder[0]);
                form.addView(chipGroup(opts, sel, true, i -> {
                    holder[0] = i < 0 ? "" : opts.get(i);
                    updatePreview();
                }));
                getters.put(f.id, () -> holder[0]);
                break;
            }
            case Models.T_DATE: {
                long ms = 0;
                try {
                    ms = existing == null || existing.isEmpty() ? 0 : Long.parseLong(existing);
                } catch (NumberFormatException ignored) {
                }
                final long[] holder = {ms};
                form.addView(dateButton(ms, false, v -> {
                    holder[0] = v;
                    updatePreview();
                }));
                getters.put(f.id, () -> holder[0] > 0 ? String.valueOf(holder[0]) : "");
                break;
            }
            default: {
                int type = Models.T_NUMBER.equals(f.type) ? InputType.TYPE_CLASS_NUMBER
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
                EditText e = input(f.name, existing == null ? "" : existing, type);
                getters.put(f.id, () -> e.getText().toString());
            }
        }
    }

    /** [pastOnly] untuk tanggal yang tidak mungkin di masa depan, seperti tanggal beli. */
    private View dateButton(long ms, boolean pastOnly, Consumer<Long> onPick) {
        TextView t = new TextView(this, null, 0, R.style.Neo_Input);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setText(ms > 0 ? Fmt.date(ms) : "Pilih tanggal");
        final long[] chosen = {ms};
        t.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (chosen[0] > 0) c.setTimeInMillis(chosen[0]);
            DatePickerDialog picker = new DatePickerDialog(this, (dp, y, m, d) -> {
                Calendar x = Calendar.getInstance();
                x.set(y, m, d, 12, 0, 0);
                chosen[0] = x.getTimeInMillis();
                t.setText(Fmt.date(chosen[0]));
                onPick.accept(chosen[0]);
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            if (pastOnly) picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        return t;
    }

    /** Barisan chip, pilih satu. Jika allowClear, klik chip terpilih akan membatalkan pilihan (-1). */
    private View chipGroup(List<String> labels, int selected, boolean allowClear, Consumer<Integer> onPick) {
        FlowLayout row = new FlowLayout(this);
        final List<TextView> chips = new ArrayList<>();
        final int[] cur = {selected};
        for (int i = 0; i < labels.size(); i++) {
            final int idx = i;
            TextView c = Ui.chip(this, labels.get(i), i == selected, null);
            c.setOnClickListener(v -> {
                int next = (allowClear && cur[0] == idx) ? -1 : idx;
                cur[0] = next;
                for (int k = 0; k < chips.size(); k++) chips.get(k).setSelected(k == next);
                onPick.accept(next);
            });
            chips.add(c);
            row.addView(c);
        }
        return row;
    }

    // ============================================================ DATA

    /** Salin isi kolom ke objek item. */
    private void syncFromViews() {
        if (etName != null) item.name = etName.getText().toString().trim();
        if (etPrice != null) item.price = Fmt.parseMoney(etPrice.getText());
        if (etTarget != null) item.targetPrice = Fmt.parseMoney(etTarget.getText());
        if (etNote != null) item.note = etNote.getText().toString().trim();
        if (etSold != null) item.soldPrice = Fmt.parseMoney(etSold.getText());
        if (etLocation != null) item.location = etLocation.getText().toString().trim();
        if (etTradeWith != null) item.tradeWith = etTradeWith.getText().toString().trim();
        if (etTradeFrom != null) item.tradeFrom = etTradeFrom.getText().toString().trim();
        if (etBarcode != null) item.barcode = etBarcode.getText().toString().trim();
        if (etGiftFrom != null) item.giftFrom = etGiftFrom.getText().toString().trim();
        if (etGiftNote != null) item.giftNote = etGiftNote.getText().toString().trim();
        if (etTags != null) item.tags = etTags.getText().toString().trim();
        if (etDeposit != null) item.deposit = Fmt.parseMoney(etDeposit.getText());
        if (etHeir != null) item.heir = etHeir.getText().toString().trim();
        if (etHeirNote != null) item.heirNote = etHeirNote.getText().toString().trim();
        // dijual biasa: catatan tukarnya dikosongkan. Harga jual yang sudah diketik tetap disimpan di sini
        // supaya kembali saat pilihan diganti lagi ke Dijual; Repo yang membuangnya untuk barang ditukar.
        if (!trading) {
            item.tradeWith = "";
            item.tradeFrom = "";
        }
        for (Map.Entry<Long, Supplier<String>> e : getters.entrySet()) item.values.put(e.getKey(), e.getValue().get());
    }

    private void updatePreview() {
        if (preview == null || form == null || etName == null) return;
        syncFromViews();
        Collection cur = current();
        long value = Models.S_WISHLIST.equals(item.status) || valueFollowsPrice || item.value <= 0
                ? item.price : item.value;
        item.score = Rarity.withOverride(Rarity.score(value, item.condition, item.acquiredAt,
                Extras.bonus(item.extras)), item.tierOverride);
        String codeBackup = item.code;
        if (item.code.isEmpty()) item.code = cur.prefix + "-NEW";
        CardRenderer.Data d = CardRenderer.Data.from(this, item, cur);
        item.code = codeBackup;
        preview.setData(d);
        updateBudgetHint();
        updateStreakHint();

        Rarity tier = Rarity.of(item.score);
        tierBar.removeAllViews();
        Rarity[] all = Rarity.values();
        for (int i = 0; i < all.length; i++) {
            View seg = new View(this);
            seg.setBackground(Neo.flat(this, i <= tier.ordinal() ? all[i].color : Neo.PAPER, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i > 0) lp.setMarginStart(dp(6));
            tierBar.addView(seg, lp);
        }
        tierCaption.setText("SKOR " + item.score + " · " + tier.label
                + "  |  LEGENDARY MULAI SKOR " + Rarity.LEGENDARY.minScore
                + (item.tierOverride >= 0
                ? "\nTIER DIATUR MANUAL. PILIH OTOMATIS UNTUK MENGHITUNG DARI HARGA"
                : item.price <= 0
                ? "\nHARGA BELUM DIISI, JADI SKOR MASIH RENDAH"
                : "\nSKOR NAIK DARI HARGA, KONDISI, DAN USIA BARANG"));
    }

    private void save() {
        syncFromViews();
        if (item.name.isEmpty()) {
            etName.setError("Nama itemnya belum diisi");
            etName.requestFocus();
            return;
        }
        Collection cur = current();
        item.collectionId = cur.id;
        Map<Long, String> keep = new HashMap<>();
        for (FieldDef f : cur.fields) if (item.values.containsKey(f.id)) keep.put(f.id, item.values.get(f.id));
        item.values = keep;
        if (Models.S_WISHLIST.equals(item.status)) item.setId = 0;
        if (Models.S_SOLD.equals(item.status) && SoldDate.beforePurchase(item.soldAt, item.acquiredAt)) {
            toast(trading ? "Tanggal tukar lebih awal dari tanggal beli" : "Tanggal jual lebih awal dari tanggal beli");
            return;
        }
        if (!item.barcode.isEmpty() && id.kurasi.app.util.Barcodes.normalize(item.barcode).isEmpty()) {
            if (etBarcode != null) {
                etBarcode.setError("Barcode berisi 6 sampai 14 angka");
                etBarcode.requestFocus();
            }
            return;
        }
        if (Models.S_SOLD.equals(item.status) && trading && item.tradeWith.isEmpty()) {
            if (etTradeWith != null) {
                etTradeWith.setError("Isi barang yang kamu dapat dari tukar");
                etTradeWith.requestFocus();
            }
            return;
        }

        // incaran yang masa tunggunya belum selesai dibeli sekarang: ingatkan sekali
        if (!waitConfirmed && savedItem != null && Models.S_WISHLIST.equals(savedItem.status)
                && Models.S_OWNED.equals(item.status)
                && WishWait.waiting(savedItem.waitUntil, System.currentTimeMillis(), java.util.TimeZone.getDefault())) {
            TextView info = new TextView(this, null, 0, R.style.Neo_Body);
            info.setText("Kamu memasang masa tunggu sampai " + Fmt.date(savedItem.waitUntil) + " ("
                    + WishWait.text(savedItem.waitUntil, System.currentTimeMillis(), java.util.TimeZone.getDefault())
                    + "). Masih yakin membelinya sekarang?");
            info.setTextSize(14);
            NeoSheet sheet = new NeoSheet(this, "Masa tunggu belum selesai");
            sheet.body().addView(info);
            sheet.addButton("Ya, sudah yakin", 0, () -> {
                waitConfirmed = true;
                save();
            }).addButton("Tunggu dulu", 1, null).show();
            return;
        }

        // belanja bulan ini melewati batas: tanyakan sekali, lalu lanjut ke pemeriksaan berikutnya
        if (!budgetConfirmed && budgetOver() != null) {
            long[] b = budgetOver();
            boolean hidden = Prefs.hideValue(this);
            TextView info = new TextView(this, null, 0, R.style.Neo_Body);
            info.setText(hidden ? "Barang ini membuat belanja bulan ini melewati batas yang kamu atur."
                    : "Belanja bulan ini jadi " + Fmt.rp(b[0] + b[2]) + ", melewati batas " + Fmt.rp(b[1])
                    + " sebesar " + Fmt.rp(b[0] + b[2] - b[1]) + ".");
            info.setTextSize(14);
            NeoSheet sheet = new NeoSheet(this, "Melewati batas bulan ini");
            sheet.body().addView(info);
            sheet.addButton("Tetap simpan", 0, () -> {
                budgetConfirmed = true;
                save();
            }).addButton("Kembali mengisi", 1, null).show();
            return;
        }

        // koleksi yang diberi batas isi sudah penuh: tawarkan barang yang paling jarang dipakai untuk dilepas
        if (!capacityConfirmed && entersCollection()) {
            Collection target = current();
            int count = repo.ownedIn(target.id, item.id);
            if (Capacity.over(count, target.maxItems, 1)) {
                capacitySheet(target, count);
                return;
            }
        }

        // salinan memang bernama sama, jadi tidak perlu ditanyakan
        Item twin = !editing && !getIntent().hasExtra(EXTRA_COPY) ? repo.sameName(item.collectionId, item.name) : null;
        if (twin != null) {
            TextView info = new TextView(this, null, 0, R.style.Neo_Body);
            info.setText("Sudah ada " + twin.name + " (" + twin.code + ") di koleksi ini.");
            info.setTextSize(14);
            NeoSheet sheet = new NeoSheet(this, "Nama kembar");
            sheet.body().addView(info);
            sheet.addButton("Tetap simpan", 0, this::store)
                    .addButton("Lihat yang sudah ada", 1, () ->
                            startActivity(new Intent(this, CardActivity.class).putExtra("id", twin.id)))
                    .addButton("Kembali mengisi", 1, null)
                    .show();
            return;
        }
        store();
    }

    /** Barang ini baru masuk ke koleksinya sebagai barang dimiliki: baru, baru dibeli dari wishlist, atau dipindah. */
    private boolean entersCollection() {
        if (!Models.S_OWNED.equals(item.status)) return false;
        return savedItem == null || !Models.S_OWNED.equals(savedItem.status)
                || savedItem.collectionId != item.collectionId;
    }

    private void capacitySheet(Collection target, int count) {
        List<Item> owned = new ArrayList<>();
        for (Item it : repo.items(target.id, Models.S_OWNED, null)) if (it.id != item.id && !it.onOrder) owned.add(it);
        List<Item> least = Capacity.leastUsed(owned, repo.usageSummary(), 3);
        NeoSheet sheet = new NeoSheet(this, "Koleksi sudah penuh");
        TextView info = new TextView(this, null, 0, R.style.Neo_Body);
        StringBuilder sb = new StringBuilder(target.name + " sudah berisi " + count + " dari batas "
                + target.maxItems + " barang.");
        if (!least.isEmpty()) {
            sb.append(" Yang paling jarang dipakai:");
            for (Item it : least) sb.append("\n• ").append(it.name);
            sb.append("\n\nSatu masuk, satu keluar? Lepas salah satunya dari kartunya.");
        }
        info.setText(sb);
        info.setTextSize(14);
        sheet.body().addView(info);
        sheet.addButton("Tetap simpan", 0, () -> {
            capacityConfirmed = true;
            save();
        });
        if (!least.isEmpty()) {
            sheet.addButton("Lihat " + least.get(0).name, 1, () ->
                    startActivity(new Intent(this, CardActivity.class).putExtra("id", least.get(0).id)));
        }
        sheet.addButton("Kembali mengisi", 1, null).show();
    }

    /** {belanja bulan ini, batas, tambahan dari barang ini} kalau menyimpan membuatnya melewati batas; selain itu null. */
    private long[] budgetOver() {
        long limit = Prefs.monthlyLimit(this);
        if (limit <= 0) return null;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long added = Budget.added(savedItem, item, now, tz);
        long used = repo.spendThisMonth();
        return Budget.over(used, limit, added) ? new long[]{used, limit, added} : null;
    }

    private void updateBudgetHint() {
        if (budgetHint == null) return;
        long limit = Prefs.monthlyLimit(this);
        long added = Budget.added(savedItem, item, System.currentTimeMillis(), java.util.TimeZone.getDefault());
        long left = limit - budgetUsed - added;
        if (Prefs.hideValue(this)) {
            budgetHint.setText(left >= 0 ? "MASIH DI DALAM BATAS BELANJA BULAN INI" : "MELEWATI BATAS BELANJA BULAN INI");
        } else if (left >= 0) {
            budgetHint.setText(("Sisa batas bulan ini " + Fmt.rpJt(left) + (added > 0 ? " setelah barang ini" : ""))
                    .toUpperCase(java.util.Locale.ROOT));
        } else {
            budgetHint.setText(("Melewati batas bulan ini " + Fmt.rpJt(-left)).toUpperCase(java.util.Locale.ROOT));
        }
        budgetHint.setTextColor(left >= 0 ? Neo.MUTED : Neo.INK);
    }

    /** Tag yang pernah dipakai di barang lain, tinggal diketuk untuk ditambahkan. */
    private void addTagSuggestions() {
        List<String> all = repo.allTags();
        List<String> mine = Tags.list(item.tags);
        FlowLayout row = new FlowLayout(this);
        int shown = 0;
        for (String t : all) {
            if (mine.contains(t) || shown >= 15) continue;
            TextView chip = Ui.chip(this, "#" + t, false, null);
            chip.setOnClickListener(v -> {
                if (etTags == null) return;
                String next = Tags.add(etTags.getText().toString(), t);
                etTags.setText(next);
                etTags.setSelection(next.length());
                row.removeView(chip);
            });
            row.addView(chip);
            shown++;
        }
        if (shown > 0) form.addView(row);
    }

    private void store() {
        // ketukan ganda pada Simpan tidak boleh membuat dua item
        if (isFinishing()) return;
        repo.saveItem(item);
        if (Models.S_WISHLIST.equals(item.status) && item.targetPrice > 0 && item.price > 0
                && item.price <= item.targetPrice) {
            Notifier.wishlistHit(this, item);
        }
        toast(!editing ? "Kartu dibuat: " + item.code
                : wasLoaned && !Models.S_OWNED.equals(item.status) ? "Disimpan. Catatan pinjamannya ditutup."
                : "Perubahan disimpan");
        // kartu baru langsung dibuka dengan animasi
        if (!editing && !Models.S_WISHLIST.equals(item.status)) {
            startActivity(new Intent(this, CardActivity.class).putExtra("id", item.id)
                    .putExtra(CardActivity.EXTRA_REVEAL, true));
        }
        finish();
    }

    // ============================================================ FOTO

    private void updateThumb() {
        Bitmap b = ImageStore.load(item.photo, 300);
        if (b != null) {
            thumb.setScaleType(ImageView.ScaleType.FIT_XY);
            thumb.setImageTintList(null);
            thumb.setImageDrawable(PhotoFit.drawable(b, dp(11)));
        } else {
            thumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            thumb.setImageResource(R.drawable.ic_image);
            thumb.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.INK));
        }
        if (removePhoto != null) removePhoto.setVisibility(b != null ? View.VISIBLE : View.GONE);
    }

    /** Deretan foto tambahan dan kotak untuk menambah. */
    private void addMorePhotos() {
        int room = ItemPhotos.room(item);
        form.addView(Ui.label(this, room > 0 ? "Foto lain · bisa tambah " + room + " lagi" : "Foto lain · sudah penuh"));
        FlowLayout strip = new FlowLayout(this);
        for (int i = 0; i < item.morePhotos.size(); i++) {
            final int index = i;
            ImageView photo = Ui.thumb(this, item.morePhotos.get(i));
            photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            photo.setContentDescription("Foto tambahan " + (i + 1) + ", ketuk untuk mengatur");
            photo.setOnClickListener(v -> new NeoSheet(this, "Foto tambahan " + (index + 1))
                    .addButton("Jadikan sampul", 0, () -> {
                        syncFromViews();
                        ItemPhotos.makeCover(item, index);
                        buildForm();
                    })
                    .addButton("Putar foto ini", 1, () -> rotate(item.morePhotos.get(index), path -> {
                        if (index < item.morePhotos.size()) item.morePhotos.set(index, path);
                    }))
                    .addButton("Potong foto ini", 1, () -> crop(index))
                    .addButton("Hapus foto ini", 2, () -> {
                        syncFromViews();
                        item.morePhotos.remove(index);
                        buildForm();
                    })
                    .show());
            strip.addView(photo, photoCell());
        }
        if (room > 0) {
            ImageView add = new ImageView(this);
            add.setBackground(Neo.flat(this, Neo.PAPER, 12));
            add.setImageResource(R.drawable.ic_plus);
            add.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.INK));
            add.setScaleType(ImageView.ScaleType.CENTER);
            add.setContentDescription("Tambah foto");
            add.setOnClickListener(v -> new NeoSheet(this, "Tambah foto")
                    .addButton("Kamera", 0, () -> {
                        cameraForExtra = true;
                        cameraForReceipt = false;
                        askForCamera();
                    })
                    .addButton("Galeri", 1, () -> pickMore.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()))
                    .show());
            strip.addView(add, photoCell());
        }
        form.addView(strip);
    }

    private void rotate(String path, Consumer<String> apply) {
        io.execute(() -> {
            try {
                String turned = ImageStore.rotated(this, path);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    syncFromViews();
                    apply.accept(turned);
                    buildForm();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal memutar foto"));
            }
        });
    }

    /** Tombol kecil di bawah foto sampul; tulisannya mengecil kalau layar sempit. */
    private TextView tool(String text, View.OnClickListener click) {
        return Ui.oneLine(Ui.button(this, text, 1, click));
    }

    private LinearLayout.LayoutParams toolParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(50), 1);
        lp.setMarginStart(dp(8));
        return lp;
    }

    private void crop(int index) {
        String path = index < 0 ? item.photo : index < item.morePhotos.size() ? item.morePhotos.get(index) : null;
        if (path == null || path.isEmpty()) return;
        syncFromViews();
        cropping = index;
        cropPhoto.launch(CropActivity.open(this, path));
    }

    /** Pisahkan barang dari latarnya dengan ML Kit. Foto asal disimpan untuk dikembalikan. */
    private void cutout() {
        if (busy) return;
        busy = true;
        toast("Memisahkan barang dari latarnya…");
        String source = item.photo;
        Vision.cutout(this, source, this::toast, new Vision.Done<String>() {
            @Override
            public void ok(String path) {
                busy = false;
                if (isFinishing() || isDestroyed()) return;
                syncFromViews();
                beforeCutout = source;
                cutoutResult = path;
                item.photo = path;
                buildForm();
                toast("Latar dihapus. Ketuk Foto asli untuk membatalkan.");
            }

            @Override
            public void fail(String message) {
                busy = false;
                toast(message);
            }
        });
    }

    /** Ambil foto nota dari kamera atau galeri, atau baca ulang nota yang sudah ada. */
    private void receiptSource(boolean hasReceipt) {
        NeoSheet s = new NeoSheet(this, "Isi dari foto nota");
        TextView info = new TextView(this, null, 0, R.style.Neo_Body);
        info.setText("Total, tanggal, dan nama toko dibaca dari foto nota. Fotonya ikut disimpan sebagai nota barang ini.");
        info.setTextSize(14);
        s.body().addView(info);
        if (hasReceipt) s.addButton("Baca nota yang tersimpan", 0, () -> readReceipt(item.receiptPhoto));
        s.addButton("Foto nota", hasReceipt ? 1 : 0, () -> {
            cameraForExtra = false;
            cameraForReceipt = true;
            askForCamera();
        });
        s.addButton("Pilih dari galeri", 1, () -> pickReceipt.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        s.show();
    }

    private void importReceipt(Uri uri) {
        io.execute(() -> {
            try {
                String path = ImageStore.importUri(this, uri);
                runOnUiThread(() -> readReceipt(path));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuka foto"));
            }
        });
    }

    private void readReceipt(String path) {
        if (isFinishing() || isDestroyed()) return;
        ReceiptFill.read(this, path, (r, total, date, store) -> {
            syncFromViews();
            // foto nota baru dipasang setelah isinya dipakai, bukan saat dibatalkan atau gagal terbaca
            item.receiptPhoto = path;
            if (total && etPrice != null) {
                etPrice.setText(String.format(new java.util.Locale("id", "ID"), "%,d", r.total));
            }
            if (date) item.acquiredAt = r.date;
            if (store) item.store = r.store;
            buildForm();
            toast("Diisi dari nota");
        });
    }

    private ViewGroup.MarginLayoutParams photoCell() {
        ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(dp(68), dp(68));
        lp.setMargins(0, 0, dp(10), dp(10));
        return lp;
    }

    private void importMore(List<Uri> uris) {
        if (uris.isEmpty()) return;
        int room = ItemPhotos.room(item);
        if (uris.size() > room) toast("Hanya " + room + " foto yang muat, sisanya dilewati");
        for (Uri uri : uris.subList(0, Math.min(room, uris.size()))) {
            io.execute(() -> {
                try {
                    String path = ImageStore.importUri(this, uri);
                    runOnUiThread(() -> addPhoto(path));
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Gagal membuka foto"));
                }
            });
        }
    }

    private void addPhoto(String path) {
        if (isFinishing() || isDestroyed()) return;
        syncFromViews();
        ItemPhotos.add(item, path);
        buildForm();
    }

    // Membaca, memperkecil, dan menyimpan foto itu berat, jadi dikerjakan di thread terpisah.
    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();

    private void importPhoto(Uri uri) {
        io.execute(() -> {
            try {
                String path = ImageStore.importUri(this, uri);
                runOnUiThread(() -> applyPhoto(path));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuka foto"));
            }
        });
    }

    private void applyPhoto(String path) {
        if (isFinishing() || isDestroyed()) return;
        syncFromViews();
        item.photo = path;
        // dibangun ulang karena deretan foto lain baru muncul setelah ada sampul
        buildForm();
        checkSimilar(path);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private void openCamera() {
        cameraForExtra = false;
        cameraForReceipt = false;
        askForCamera();
    }

    private void askForCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else {
            askCamera.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCamera() {
        pendingCamera = ImageStore.newPhotoFile(this);
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", pendingCamera);
        takePhoto.launch(uri);
    }

    private void finishCamera() {
        final File f = pendingCamera;
        io.execute(() -> {
            try {
                ImageStore.normalizeInPlace(f);
                runOnUiThread(() -> {
                    if (cameraForReceipt) readReceipt(f.getAbsolutePath());
                    else if (cameraForExtra) addPhoto(f.getAbsolutePath());
                    else applyPhoto(f.getAbsolutePath());
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal menyimpan foto"));
            }
        });
    }
}
