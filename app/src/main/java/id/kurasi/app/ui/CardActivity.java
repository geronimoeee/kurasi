package id.kurasi.app.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

import androidx.lifecycle.Lifecycle;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.ItemPhotos;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Models.SetDef;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.ui.view.RevealBurst;
import id.kurasi.app.util.Anniversary;
import id.kurasi.app.util.AnniversaryCard;
import id.kurasi.app.util.CertificatePdf;
import id.kurasi.app.util.Costs;
import id.kurasi.app.util.Extras;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.LoanMessage;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.PreOrder;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;
import id.kurasi.app.util.WishWait;

/** Halaman satu kartu: kartu besar, aksi cepat, dan ringkasan status. */
public class CardActivity extends BaseActivity {
    private Repo repo;
    private Item item;
    private Collection col;
    private CardView card;
    private LinearLayout panels;
    private long itemId;
    private TiltSensor tilt;
    /** Datang dari form item baru: kartunya muncul dengan animasi. */
    static final String EXTRA_REVEAL = "reveal";
    private ValueAnimator reveal;
    /** Denyut kartu tertutup selama menunggu diketuk. */
    private ValueAnimator pulse;
    private TextView hint;
    /** Biaya perawatan barang ini, dibaca sekali tiap load() dan dipakai beberapa panel. */
    private List<Models.Cost> costList = java.util.Collections.emptyList();
    private static final String HINT = "KETUK KARTU UNTUK MELIHAT QR DAN RINCIAN";
    /** Pemutar cerita barang; dilepas saat layar ditinggal. */
    private android.media.MediaPlayer storyPlayer;
    private TextView storyButton;
    /** Penerima foto bukti kerusakan yang sedang ditunggu; null kalau sheet-nya sudah tidak ada. */
    private java.util.function.Consumer<String> damagePhoto;
    private final androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest>
            pickDamage = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(), uri -> {
                java.util.function.Consumer<String> done = damagePhoto;
                if (uri == null || done == null) return;
                new Thread(() -> {
                    try {
                        String path = id.kurasi.app.util.ImageStore.importUri(this, uri);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) new File(path).delete();
                            else done.accept(path);
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("Gagal membuka foto"));
                    }
                }).start();
            });
    /** Pemilih dokumen (PDF atau foto) untuk dilampirkan ke barang ini. */
    private final androidx.activity.result.ActivityResultLauncher<String[]> pickDoc = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null && item != null) DocSheet.importUri(this, item, uri, this::load);
            });
    private final androidx.activity.result.ActivityResultLauncher<String> askMic = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
                if (granted && item != null) StorySheet.show(this, item, this::load);
                else if (!granted) toast("Izin mikrofon ditolak. Aktifkan lewat Pengaturan HP untuk merekam cerita.");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_card);
        repo = Repo.get(this);
        itemId = getIntent().getLongExtra("id", 0);
        card = findViewById(R.id.card);
        panels = findViewById(R.id.panels);
        hint = findViewById(R.id.cardHint);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnEdit).setOnClickListener(v ->
                startActivity(new Intent(this, ItemFormActivity.class).putExtra("id", itemId)));
        card.setOnClickListener(v -> card.flip());
        findViewById(R.id.btnShare).setOnClickListener(v -> shareCard());
        findViewById(R.id.btnLabel).setOnClickListener(v ->
                startActivity(new Intent().setClassName(this, "id.kurasi.app.ui.LabelActivity").putExtra("id", itemId)));
        findViewById(R.id.btnLoan).setOnClickListener(v -> LoanSheet.show(this, item, this::load));
        findViewById(R.id.btnFav).setOnClickListener(v -> {
            repo.setFavorite(itemId, !item.favorite);
            load();
            toast(item.favorite ? "Masuk favorit, tampil paling atas di Binder" : "Dikeluarkan dari favorit");
        });
        tilt = new TiltSensor(this, card::setTilt);
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_REVEAL, false)) startReveal();
    }

    /**
     * Kartu baru muncul tertutup dan melayang, lambangnya berdenyut sewarna tiernya. Diketuk, kartu terbuka
     * dengan serpihan warna; Epic ke atas ditambah sinar, getar, dan kilau yang menyapu.
     * Kalau animasi sistem dimatikan, kartu langsung tampil terbuka.
     */
    private void startReveal() {
        if (android.provider.Settings.Global.getFloat(getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
        card.setSealed(true);
        hint.setText("KARTU BARU! KETUK UNTUK MEMBUKANYA");
        card.setOnClickListener(v -> openSealed());
        card.setScaleX(0.3f);
        card.setScaleY(0.3f);
        card.setAlpha(0f);
        card.setRotation(-14f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setStartDelay(150).setDuration(620)
                .setInterpolator(new OvershootInterpolator(1.4f))
                .withEndAction(() -> {
                    if (!card.isSealed()) return;
                    pulse = ValueAnimator.ofFloat(0f, 1f);
                    pulse.setDuration(900);
                    pulse.setRepeatMode(ValueAnimator.REVERSE);
                    pulse.setRepeatCount(ValueAnimator.INFINITE);
                    pulse.addUpdateListener(a -> {
                        float v = (float) a.getAnimatedValue();
                        card.setGlow(v);
                        card.setTranslationY(-dp(6) * v);
                    });
                    pulse.start();
                });
    }

    private void openSealed() {
        if (pulse != null) {
            pulse.cancel();
            pulse = null;
        }
        card.animate().cancel();
        card.setScaleX(1f);
        card.setScaleY(1f);
        card.setAlpha(1f);
        card.setRotation(0f);
        card.setTranslationY(0f);
        card.unseal(() -> {
            card.setOnClickListener(v -> card.flip());
            celebrate();
        });
    }

    private void celebrate() {
        if (item == null) return;
        Rarity tier = Rarity.of(item.score);
        hint.setText(("KARTU " + tier.label + " · SKOR " + item.score).toUpperCase(java.util.Locale.ROOT));
        hint.postDelayed(() -> hint.setText(HINT), 4500);
        boolean rare = tier.ordinal() >= Rarity.EPIC.ordinal();
        card.performHapticFeedback(rare && android.os.Build.VERSION.SDK_INT >= 30
                ? android.view.HapticFeedbackConstants.CONFIRM
                : rare ? android.view.HapticFeedbackConstants.LONG_PRESS : android.view.HapticFeedbackConstants.KEYBOARD_TAP);

        ViewGroup root = findViewById(android.R.id.content);
        int[] at = new int[2], base = new int[2];
        card.getLocationInWindow(at);
        root.getLocationInWindow(base);
        float left = at[0] - base[0], top = at[1] - base[1];
        RevealBurst burst = new RevealBurst(new RectF(left, top, left + card.getWidth(), top + card.getHeight()),
                tier, dp(1));
        burst.setBounds(0, 0, root.getWidth(), root.getHeight());
        root.getOverlay().add(burst);
        ValueAnimator party = ValueAnimator.ofFloat(0f, 1f);
        party.setDuration(tier == Rarity.LEGENDARY ? 1900 : 1300);
        party.addUpdateListener(a -> burst.setProgress((float) a.getAnimatedValue()));
        party.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                root.getOverlay().remove(burst);
            }
        });
        party.start();

        if (!rare) {
            if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) tilt.start();
            return;
        }
        // kilau menyapu kartu dari kiri ke kanan
        reveal = ValueAnimator.ofFloat(-1f, 1f);
        reveal.setDuration(1100);
        reveal.addUpdateListener(a -> card.setTilt((float) a.getAnimatedValue(), -0.4f));
        reveal.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                card.setTilt(0, 0);
                reveal = null;
                if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) tilt.start();
            }
        });
        reveal.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (reveal != null) reveal.cancel();
        if (pulse != null) pulse.pause();
        tilt.stop();
        stopStory();
    }

    @Override
    protected void onUndone() {
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        if (pulse != null) pulse.resume();
        // selama animasi muncul berjalan, sensor tidak boleh menimpa sapuan kilaunya
        if (reveal == null && !getIntent().getBooleanExtra(EXTRA_REVEAL, false)) tilt.start();
        getIntent().removeExtra(EXTRA_REVEAL);
    }

    private void load() {
        item = repo.item(itemId);
        if (item == null) {
            finish();
            return;
        }
        col = repo.collection(item.collectionId);
        costList = repo.costsOf(item.id);
        ((TextView) findViewById(R.id.codePill)).setText(item.code);
        ImageView fav = findViewById(R.id.btnFav);
        fav.setImageResource(item.favorite ? R.drawable.ic_star_filled : R.drawable.ic_star);
        // bintang terisi punya warnanya sendiri, yang kosong mengikuti warna tema
        fav.setImageTintList(item.favorite ? null : android.content.res.ColorStateList.valueOf(Neo.INK));
        fav.setContentDescription(item.favorite ? "Hapus dari favorit" : "Jadikan favorit");
        card.setCompact(false);
        card.setData(cardData());
        Ui.bindEye(findViewById(R.id.btnEye), this::load);
        TextView loanButton = findViewById(R.id.btnLoan);
        loanButton.setText(item.loaned ? "KEMBALIKAN" : "PINJAMKAN");
        // barang terjual atau wishlist tidak ada di tangan, jadi tidak bisa dipinjamkan
        loanButton.setVisibility(item.loaned || (Models.S_OWNED.equals(item.status) && !item.onOrder)
                ? View.VISIBLE : View.GONE);
        buildPanels();
    }

    /** Isi kartu untuk ditampilkan dan dibagikan; angka rupiahnya mengikuti tombol mata. */
    private CardRenderer.Data cardData() {
        CardRenderer.Data d = CardRenderer.Data.from(this, item, col);
        if (Prefs.hideValue(this)) d.hideMoney();
        return d;
    }

    private void buildPanels() {
        panels.removeAllViews();
        boolean hidden = Prefs.hideValue(this);

        Loan loan = repo.activeLoan(item.id);
        String status;
        switch (item.status) {
            case "WISHLIST":
                status = "Wishlist" + (item.targetPrice > 0
                        ? " · target " + (hidden ? "••••" : Fmt.jt(item.targetPrice)) : "");
                break;
            case "SOLD":
                status = "Terjual";
                String when = item.soldAt > 0 ? " · " + Fmt.date(item.soldAt) : "";
                if (item.traded()) {
                    status = "Ditukar dengan " + item.tradeWith
                            + (item.tradeFrom.isEmpty() ? "" : " dari " + item.tradeFrom);
                } else if (item.soldPrice > 0 && hidden) {
                    status += " Rp ••••";
                } else if (item.soldPrice > 0) {
                    status += " " + Fmt.rp(item.soldPrice);
                    long spent = Costs.total(costList);
                    if (item.price > 0 || spent > 0) {
                        long diff = Costs.profit(item.soldPrice, item.price, spent);
                        status += (diff >= 0 ? " (untung " : " (rugi ") + Fmt.rp(Math.abs(diff))
                                + (spent > 0 ? " setelah biaya perawatan" : "") + ")";
                    }
                }
                status += when;
                break;
            default: status = item.location.isEmpty() ? "Dimiliki · di rak" : "Dimiliki · di " + item.location;
                if (item.tradeable) status += " · siap tukar";
                if (item.onOrder) status = "Dipesan, belum datang";
        }
        if (loan != null) {
            status = "Dipinjam " + loan.borrower + " · kembali " + Fmt.date(loan.dueAt);
        }
        panels.addView(row("Status", status, loan != null && loan.dueAt < System.currentTimeMillis() ? Neo.ORANGE : Neo.PAPER));
        buildAnniversary();
        if (item.traded()) {
            panels.addView(Ui.button(this, "Catat barang hasil tukar", 1, v -> startActivity(
                    new Intent(this, ItemFormActivity.class)
                            .putExtra("collectionId", item.collectionId)
                            .putExtra("name", item.tradeWith)
                            .putExtra("note", "Hasil tukar " + item.name
                                    + (item.tradeFrom.isEmpty() ? "" : " dengan " + item.tradeFrom)))),
                    Ui.fullWidth(this, 54, 14));
        }
        buildOrder();
        buildWait();
        buildExpiry();
        buildExtras();
        buildGift();
        buildCare();
        buildUsage();
        buildDamage();
        buildCosts();
        buildOffers();
        buildPrices();
        buildDocs();
        buildLinks();
        buildStory();

        if (loan != null) {
            panels.addView(Ui.button(this, "Ingatkan peminjam", 1, v -> remind(loan)), Ui.fullWidth(this, 54, 14));
            panels.addView(Ui.button(this, "Masukkan ke kalender", 1,
                    v -> LoanCalendar.add(this, loan, item.name)), Ui.fullWidth(this, 54, 10));
        }

        // Nilai
        if (!"WISHLIST".equals(item.status)) {
            String delta = "";
            if (item.price > 0 && item.value != item.price) {
                int pct = Math.round((item.value - item.price) * 100f / item.price);
                delta = " (" + (pct >= 0 ? "+" : "") + pct + "%)";
            }
            // item yang sudah dijual tidak punya "nilai sekarang"; hasil jualnya sudah tampil di Status
            if (!"SOLD".equals(item.status)) {
                // saat disamarkan, warna untung rugi juga tidak ditampilkan
                panels.addView(hidden ? row("Nilai sekarang", "Rp ••••", Neo.PAPER)
                        : row("Nilai sekarang", Fmt.rp(item.value) + delta,
                        item.value >= item.price ? Neo.MINT : Neo.PINK));
            }
            LinearLayout.LayoutParams lp = Ui.fullWidth(this, 54, "SOLD".equals(item.status) ? 10 : 14);
            panels.addView(Ui.button(this, "Nilai, nota, dan garansi", 1,
                    v -> startActivity(new Intent().setClassName(this, "id.kurasi.app.ui.ValueActivity").putExtra("id", itemId))), lp);
        }

        buildPhotos();

        // Riwayat peminjaman (maksimal 5 terbaru)
        List<Loan> history = repo.loanHistory(item.id);
        if (!history.isEmpty()) {
            panels.addView(Ui.label(this, "Riwayat pinjam · " + history.size()));
            long now = System.currentTimeMillis();
            for (int i = 0; i < Math.min(5, history.size()); i++) {
                panels.addView(loanRow(history.get(i), now), i == 0 ? wrapTopParams(0) : wrapTopParams(8));
            }
        }

        // Rincian field dinamis
        if (col != null) {
            StringBuilder sb = new StringBuilder();
            for (FieldDef f : col.fields) {
                String v = item.values.get(f.id);
                if (v == null || v.isEmpty()) continue;
                if ("DATE".equals(f.type)) {
                    try {
                        v = Fmt.date(Long.parseLong(v));
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (sb.length() > 0) sb.append("\n");
                sb.append(f.name).append(": ").append(v);
            }
            if (item.setId > 0) {
                List<SetDef> sets = repo.sets();
                for (SetDef s : sets) {
                    if (s.id == item.setId) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append("Set: ").append(s.name).append(" (").append(s.count).append("/").append(s.targetCount).append(")");
                    }
                }
            }
            if (!item.barcode.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Barcode: ").append(item.barcode);
            }
            if (!item.heir.isEmpty() && Models.S_OWNED.equals(item.status)) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Nanti untuk: ").append(item.heir);
                if (!item.heirNote.isEmpty()) sb.append(" (").append(item.heirNote).append(")");
            }
            if (!item.tags.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Tag: ").append(id.kurasi.app.util.Tags.display(item.tags));
            }
            if (!item.note.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Catatan: ").append(item.note);
            }
            if (sb.length() > 0) {
                panels.addView(row("Rincian", sb.toString(), Neo.PAPER));
            }
        }

        boolean owned = Models.S_OWNED.equals(item.status);
        List<View> extras = new java.util.ArrayList<>();
        if (!Models.S_WISHLIST.equals(item.status)) {
            extras.add(Ui.button(this, "Linimasa", 1, v -> TimelineSheet.show(this, item)));
        }
        if (owned) {
            extras.add(Ui.button(this, "Sertifikat PDF", 1, v -> certificateSheet()));
            extras.add(Ui.button(this, item.signature.isEmpty() ? "Tanda tangan" : "Ubah tanda tangan", 1,
                    v -> SignatureSheet.show(this, item, this::load)));
            extras.add(Ui.button(this, "Adu kartu", 1, v -> startActivity(new Intent(this, DuelActivity.class)
                    .putExtra(DuelActivity.EXTRA_FIRST, itemId))));
            extras.add(Ui.button(this, "Iklan jual", 1, v -> SaleAdSheet.show(this, item, col)));
            extras.add(Ui.button(this, "Perawatan", 1, v -> CareSheet.show(this, item,
                    col == null ? "" : col.name, this::load)));
            extras.add(Ui.button(this, "Foto perkembangan", 1, v -> startActivity(
                    new Intent(this, ProgressActivity.class).putExtra(ProgressActivity.EXTRA_ID, itemId))));
            // barang pesanan belum di tangan, jadi belum bisa dipakai atau ditawarkan untuk ditukar
            if (!item.onOrder) {
                extras.add(Ui.button(this, "Dipakai hari ini", 1, v -> markUsed()));
                extras.add(Ui.button(this, item.tradeable ? "Batal siap tukar" : "Siap ditukar", 1, v -> {
                    repo.setTradeable(itemId, !item.tradeable);
                    toast(item.tradeable ? "Dihapus dari daftar siap tukar" : "Masuk daftar siap tukar");
                    load();
                }));
            }
            extras.add(Ui.button(this, "Catat tawaran", 1, v -> OfferSheet.add(this, item, this::load)));
            extras.add(Ui.button(this, "Catat biaya", 1,
                    v -> CostSheet.add(this, item, templateKey(), this::load)));
            extras.add(Ui.button(this, "Catat kerusakan", 1, v -> DamageSheet.add(this, item, done -> {
                damagePhoto = done;
                pickDamage.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                        .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
                                .ImageOnly.INSTANCE).build());
            }, () -> {
                damagePhoto = null;
                load();
            })));
        }
        if (!Models.S_WISHLIST.equals(item.status)) {
            extras.add(Ui.button(this, item.storyAudio.isEmpty() ? "Rekam cerita" : "Ganti cerita", 1,
                    v -> recordStory()));
        }
        if (!item.giftFrom.isEmpty() && !item.giftThanked) {
            extras.add(Ui.button(this, "Kirim terima kasih", 1, v -> thankSheet()));
        }
        if (Models.S_WISHLIST.equals(item.status)) {
            extras.add(Ui.button(this, "Catat harga", 1, v -> PriceSheet.add(this, item, this::load)));
        }
        extras.add(Ui.button(this, "Lampirkan dokumen", 1, v -> DocSheet.list(this, item,
                () -> pickDoc.launch(DocSheet.MIME_TYPES), this::load)));
        extras.add(Ui.button(this, "Hubungkan barang", 1, v -> LinkSheet.pick(this, item, this::load)));
        extras.add(Ui.button(this, "Kirim lewat QR", 1, v -> CardQrSheet.show(this, item, col)));
        extras.add(Ui.button(this, "Duplikat item", 1, v ->
                startActivity(new Intent(this, ItemFormActivity.class).putExtra(ItemFormActivity.EXTRA_COPY, itemId))));
        // dua tombol per baris supaya halaman tidak terlalu panjang
        for (View b : extras) Ui.oneLine((TextView) b);
        for (int i = 0; i < extras.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            row.addView(extras.get(i), new LinearLayout.LayoutParams(0, dp(54), 1));
            if (i + 1 < extras.size()) {
                LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(54), 1);
                second.setMarginStart(dp(10));
                row.addView(extras.get(i + 1), second);
            }
            panels.addView(row, wrapTopParams(i == 0 ? 14 : 10));
        }
    }

    /** Pesanan yang belum datang: sisa bayar, pelunasan, dan perkiraan tiba. Ketuk untuk mencatat. */
    private void buildOrder() {
        if (!item.onOrder || !Models.S_OWNED.equals(item.status)) return;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        boolean hidden = Prefs.hideValue(this);
        StringBuilder sb = new StringBuilder();
        boolean paid = PreOrder.paid(item.price, item.deposit);
        if (item.price > 0) {
            sb.append(paid ? "Sudah lunas" : hidden ? "Dibayar Rp •••• · sisa Rp ••••"
                    : "Dibayar " + Fmt.rp(item.deposit) + " · sisa " + Fmt.rp(PreOrder.remaining(item.price, item.deposit)));
        } else if (item.deposit > 0) {
            sb.append("Dibayar ").append(hidden ? "Rp ••••" : Fmt.rp(item.deposit));
        }
        int urgent = Integer.MAX_VALUE;
        if (item.payDue > 0 && !paid) {
            int left = PreOrder.daysLeft(item.payDue, now, tz);
            urgent = Math.min(urgent, left);
            if (sb.length() > 0) sb.append('\n');
            sb.append("Pelunasan ").append(Fmt.date(item.payDue)).append(" · ").append(PreOrder.payText(left));
        }
        if (item.arriveEta > 0) {
            int left = PreOrder.daysLeft(item.arriveEta, now, tz);
            if (sb.length() > 0) sb.append('\n');
            sb.append("Tiba ").append(Fmt.date(item.arriveEta)).append(" · ").append(PreOrder.arriveText(left));
        }
        if (sb.length() == 0) sb.append("Ketuk saat barangnya sudah datang");
        View r = row("Pesanan", sb.toString(), urgent <= PreOrder.PAY_WARN_DAYS ? Neo.ORANGE : Neo.SKY);
        r.setOnClickListener(v -> orderSheet());
        r.setContentDescription("Pesanan: " + sb + ". Ketuk untuk mencatat pembayaran atau kedatangan.");
        panels.addView(r);
    }

    private void orderSheet() {
        NeoSheet s = new NeoSheet(this, "Pesanan");
        s.addButton("Sudah datang", 0, () -> {
            long deposit = item.deposit, payDue = item.payDue, eta = item.arriveEta;
            repo.markArrived(itemId);
            Undo.offer(item.name + " ditandai sudah datang", () ->
                    Repo.get(getApplicationContext()).restoreOrder(itemId, deposit, payDue, eta));
            load();
            Undo.show(this);
        });
        if (!PreOrder.paid(item.price, item.deposit)) {
            s.addButton("Catat pembayaran", 1, this::paymentSheet);
        }
        s.addButton("Ubah pesanan", 1, () ->
                startActivity(new Intent(this, ItemFormActivity.class).putExtra("id", itemId)));
        s.addButton("Tutup", 1, null);
        s.show();
    }

    private void paymentSheet() {
        NeoSheet s = new NeoSheet(this, "Catat pembayaran");
        long left = PreOrder.remaining(item.price, item.deposit);
        if (item.price > 0 && !Prefs.hideValue(this)) {
            TextView info = new TextView(this, null, 0, R.style.Neo_Body);
            info.setText("Sisa yang belum dibayar " + Fmt.rp(left) + ".");
            info.setTextSize(14);
            s.body().addView(info);
        }
        s.body().addView(Ui.label(this, "Dibayar sekarang"));
        android.widget.EditText amount = new android.widget.EditText(this, null, 0, R.style.Neo_Input);
        amount.setHint("Rp 0");
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        amount.addTextChangedListener(new MoneyWatcher(amount, null));
        s.body().addView(amount, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        if (item.price > 0) {
            FlowLayout chips = new FlowLayout(this);
            chips.addView(Ui.chip(this, "Lunasi sisanya", false, v -> {
                amount.setText(String.format(new java.util.Locale("id", "ID"), "%,d", left));
                amount.setSelection(amount.getText().length());
            }));
            s.body().addView(chips);
        }
        s.addButton("Simpan pembayaran", 0, () -> {
            long paid = Fmt.parseMoney(amount.getText());
            if (paid <= 0) return;
            long before = item.deposit;
            long now = repo.addPayment(itemId, paid);
            toast(PreOrder.paid(item.price, now) ? "Pesanan lunas" : "Pembayaran dicatat");
            Undo.offer("Pembayaran dicatat", () -> Repo.get(getApplicationContext()).setDeposit(itemId, before));
            load();
            Undo.show(this);
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Masa tunggu barang incaran; setelah selesai, putuskan masih mau atau tidak. */
    private void buildWait() {
        if (item.waitUntil <= 0 || !Models.S_WISHLIST.equals(item.status)) return;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        boolean done = WishWait.done(item.waitUntil, now, tz);
        panels.addView(row("Masa tunggu", done ? "Sudah menunggu sampai " + Fmt.date(item.waitUntil)
                + ". Masih mau barang ini?" : "Sampai " + Fmt.date(item.waitUntil) + " · "
                + WishWait.text(item.waitUntil, now, tz), done ? Neo.ACCENT : Neo.PAPER));
        if (!done) return;
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        TextView keep = Ui.oneLine(Ui.button(this, "Masih mau", 0, v -> {
            repo.setWaitUntil(itemId, 0);
            toast("Tetap di wishlist, tanpa masa tunggu");
            load();
        }));
        row.addView(keep, new LinearLayout.LayoutParams(0, dp(54), 1));
        TextView drop = Ui.oneLine(Ui.button(this, "Nggak jadi", 1, v -> {
            List<Long> trashed = repo.trashItem(itemId);
            android.content.Context app = getApplicationContext();
            Undo.offer(item.name + " dikeluarkan dari wishlist", () -> {
                for (long t : trashed) Repo.get(app).restoreTrash(t);
            });
            id.kurasi.app.widget.KurasiWidget.refresh(this);
            finish();
        }));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, dp(54), 1);
        dl.setMarginStart(dp(10));
        row.addView(drop, dl);
        panels.addView(row, wrapTopParams(10));
    }

    /** Kelengkapan barang; ketuk untuk menandai yang ada. */
    private void buildExtras() {
        if (Models.S_WISHLIST.equals(item.status)) return;
        List<Extras.Part> parts = Extras.parse(item.extras);
        if (parts.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (Extras.Part p : parts) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(p.have ? "✓ " : "✗ ").append(p.name);
        }
        View r = row("Kelengkapan · " + Extras.summary(item.extras).toLowerCase(java.util.Locale.ROOT),
                sb.toString(), Neo.PAPER);
        r.setOnClickListener(v -> extrasSheet());
        r.setContentDescription("Kelengkapan: " + Extras.adText(item.extras) + ". Ketuk untuk mengubah.");
        panels.addView(r);
    }

    private void extrasSheet() {
        NeoSheet s = new NeoSheet(this, "Kelengkapan");
        String[] text = {item.extras};
        FlowLayout chips = new FlowLayout(this);
        for (Extras.Part p : Extras.parse(item.extras)) {
            TextView chip = Ui.chip(this, p.name, p.have, null);
            chip.setOnClickListener(v -> {
                chip.setSelected(!chip.isSelected());
                text[0] = Extras.set(text[0], p.name, chip.isSelected());
            });
            chips.addView(chip);
        }
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setText("TERPILIH BERARTI ADA. UBAH DAFTARNYA LEWAT TOMBOL UBAH.");
        s.body().addView(chips);
        s.body().addView(hint);
        s.addButton("Simpan", 0, () -> {
            repo.setExtras(itemId, text[0]);
            load();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Tanggal kedaluwarsa barang habis pakai; berwarna kalau sudah dekat atau lewat. */
    private void buildExpiry() {
        if (item.expiresAt <= 0 || !Models.S_OWNED.equals(item.status)) return;
        int left = id.kurasi.app.util.Expiry.daysLeft(item.expiresAt, System.currentTimeMillis(),
                java.util.TimeZone.getDefault());
        panels.addView(row("Kedaluwarsa", Fmt.date(item.expiresAt) + " · " + id.kurasi.app.util.Expiry.text(left),
                left < 0 ? Neo.PINK : left <= 30 ? Neo.ORANGE : Neo.PAPER));
    }

    /** Asal hadiah; ketuk untuk mengirim atau menandai ucapan terima kasih. */
    private void buildGift() {
        if (item.giftFrom.isEmpty() || Models.S_WISHLIST.equals(item.status)) return;
        String text = "Dari " + item.giftFrom + (item.giftNote.isEmpty() ? "" : " · " + item.giftNote) + "\n"
                + (item.giftThanked ? "Sudah bilang terima kasih" : "Belum bilang terima kasih");
        View r = row("Hadiah", text, item.giftThanked ? Neo.PAPER : Neo.LAVENDER);
        r.setOnClickListener(v -> thankSheet());
        r.setContentDescription("Hadiah: " + text + ". Ketuk untuk ucapan terima kasih.");
        panels.addView(r);
    }

    /** Pesan terima kasih siap kirim ke pemberi hadiah, atau sekadar ditandai sudah. */
    private void thankSheet() {
        NeoSheet s = new NeoSheet(this, "Terima kasih");
        s.body().addView(Ui.label(this, "Pesan untuk " + item.giftFrom));
        android.widget.EditText msg = new android.widget.EditText(this, null, 0, R.style.Neo_Input);
        msg.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        msg.setSingleLine(false);
        msg.setMinLines(3);
        msg.setGravity(android.view.Gravity.TOP);
        msg.setPadding(dp(14), dp(12), dp(14), dp(12));
        msg.setText(id.kurasi.app.util.GiftText.thanks(item.giftFrom, item.name, item.giftNote));
        s.body().addView(msg);
        s.addButton("Kirim pesan", 0, () -> {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, msg.getText().toString()), "Kirim terima kasih"));
            repo.setGiftThanked(itemId, true);
            load();
        });
        if (item.giftThanked) {
            s.addButton("Tandai belum", 1, () -> {
                repo.setGiftThanked(itemId, false);
                load();
            });
        } else {
            s.addButton("Sudah, tandai saja", 1, () -> {
                repo.setGiftThanked(itemId, true);
                toast("Ditandai sudah berterima kasih");
                load();
            });
        }
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Barang yang dihubungkan; ketuk untuk melihat semuanya. */
    private void buildLinks() {
        List<Item> linked = repo.linked(item.id);
        if (linked.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, linked.size()); i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(linked.get(i).name);
        }
        if (linked.size() > 3) sb.append("\n+").append(linked.size() - 3).append(" barang lain");
        View r = row("Barang terkait · " + linked.size(), sb.toString(), Neo.PAPER);
        r.setOnClickListener(v -> LinkSheet.list(this, item, this::load));
        r.setContentDescription("Barang terkait: " + sb + ". Ketuk untuk melihat semuanya.");
        panels.addView(r);
    }

    /** Jadwal perawatan terdekat; ketuk untuk membuka semua jadwal barang ini. */
    private void buildCare() {
        if (!Models.S_OWNED.equals(item.status)) return;
        List<Models.Care> tasks = id.kurasi.app.util.CareDue.byDue(repo.careOf(item.id));
        if (tasks.isEmpty()) return;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        StringBuilder sb = new StringBuilder();
        boolean due = false;
        for (int i = 0; i < Math.min(3, tasks.size()); i++) {
            Models.Care t = tasks.get(i);
            int left = id.kurasi.app.util.CareDue.daysLeft(id.kurasi.app.util.CareDue.dueAt(t), now, tz);
            if (left <= 0) due = true;
            if (sb.length() > 0) sb.append('\n');
            sb.append(t.name).append(" · ").append(id.kurasi.app.util.CareDue.when(left));
        }
        if (tasks.size() > 3) sb.append("\n+").append(tasks.size() - 3).append(" jadwal lain");
        View r = row("Perawatan", sb.toString(), due ? Neo.ORANGE : Neo.PAPER);
        r.setOnClickListener(v -> CareSheet.show(this, item, col == null ? "" : col.name, this::load));
        r.setContentDescription("Perawatan: " + sb + ". Ketuk untuk mengatur.");
        panels.addView(r);
    }

    /** Catat barang dipakai hari ini; sekali sehari, bisa dibatalkan lewat Undo. */
    private void markUsed() {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long now = System.currentTimeMillis();
        List<long[]> uses = repo.usageOf(itemId);
        if (!uses.isEmpty() && id.kurasi.app.util.Usage.usedToday(uses.get(0)[1], now, tz)) {
            toast("Sudah dicatat dipakai hari ini");
            return;
        }
        long id = repo.markUsed(itemId, now);
        Undo.offer(item.name + " dicatat dipakai", () -> Repo.get(getApplicationContext()).deleteUsage(id));
        load();
        Undo.show(this);
    }

    /** Berapa kali dipakai, kapan terakhir, dan biaya per pakainya. */
    private void buildUsage() {
        if (!Models.S_OWNED.equals(item.status)) return;
        List<long[]> uses = repo.usageOf(item.id);
        if (uses.isEmpty()) return;
        long now = System.currentTimeMillis();
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        int idle = id.kurasi.app.util.Usage.idleDays(uses.get(0)[1], now, tz);
        String text = "Dipakai " + uses.size() + " kali · terakhir " + id.kurasi.app.util.Usage.idleText(idle);
        long per = id.kurasi.app.util.Usage.costPerUse(item.price, uses.size());
        if (per > 0) text += "\n" + (Prefs.hideValue(this) ? "Rp ••••" : Fmt.rp(per)) + " per pakai";
        panels.addView(row("Pemakaian", text, Neo.PAPER));
    }

    /** Catatan kerusakan terbaru; ketuk untuk melihat semuanya. */
    private void buildDamage() {
        List<Models.Damage> notes = repo.damageOf(item.id);
        if (notes.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(2, notes.size()); i++) {
            Models.Damage d = notes.get(i);
            if (sb.length() > 0) sb.append('\n');
            sb.append(Fmt.date(d.at)).append(" · ").append(d.note);
        }
        if (notes.size() > 2) sb.append("\n+").append(notes.size() - 2).append(" catatan lain");
        View r = row("Kerusakan · " + notes.size(), sb.toString(), Neo.PAPER);
        r.setOnClickListener(v -> DamageSheet.list(this, item, this::load));
        r.setContentDescription("Kerusakan: " + sb + ". Ketuk untuk melihat semuanya.");
        panels.addView(r);
    }

    /** Biaya perawatan dan servis yang sudah dikeluarkan, beserta modal totalnya. */
    private void buildCosts() {
        List<Models.Cost> costs = costList;
        if (costs.isEmpty()) return;
        long total = Costs.total(costs);
        String text = Prefs.hideValue(this) ? "Rp ••••"
                : Fmt.rp(total) + (Models.S_WISHLIST.equals(item.status) ? ""
                : "\nModal total " + Fmt.rp(item.price + total) + " (harga beli + biaya)");
        View r = row("Biaya perawatan · " + costs.size(), text, Neo.PAPER);
        r.setOnClickListener(v -> CostSheet.list(this, item, templateKey(), this::load));
        r.setContentDescription("Biaya perawatan: " + text + ". Ketuk untuk melihat semuanya.");
        panels.addView(r);
    }

    /** Tawaran pembeli untuk barang yang dimiliki, dengan yang tertinggi di depan. */
    private void buildOffers() {
        if (!Models.S_OWNED.equals(item.status)) return;
        List<Models.Offer> offers = repo.offersOf(item.id);
        Models.Offer top = id.kurasi.app.util.Offers.top(offers);
        if (top == null) return;
        String text = Prefs.hideValue(this) ? "Rp ••••"
                : "Tertinggi " + Fmt.rp(top.amount) + " dari " + top.buyer + "\n"
                + OfferSheet.gainText(top.amount, item.price, Costs.total(costList));
        View r = row("Tawaran · " + offers.size(), text, Neo.MINT);
        Neo.onFill(r);
        r.setOnClickListener(v -> OfferSheet.list(this, item, this::load));
        r.setContentDescription("Tawaran: " + text.replace('\n', ',') + ". Ketuk untuk melihat semuanya.");
        panels.addView(r);
    }

    /** Riwayat harga barang incaran. */
    private void buildPrices() {
        if (!Models.S_WISHLIST.equals(item.status)) return;
        List<Models.PricePoint> log = repo.pricesOf(item.id);
        if (log.isEmpty()) return;
        String text = PriceSheet.summary(log, Prefs.hideValue(this));
        View r = row("Riwayat harga · " + log.size(), text, Neo.PAPER);
        r.setOnClickListener(v -> PriceSheet.list(this, item, this::load));
        r.setContentDescription("Riwayat harga: " + text + ". Ketuk untuk melihat grafik dan semua catatan.");
        panels.addView(r);
    }

    /** Dokumen terlampir, disebut namanya supaya tahu apa saja yang ada. */
    private void buildDocs() {
        List<Models.Doc> docs = repo.docsOf(item.id);
        if (docs.isEmpty()) return;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < docs.size() && i < 3; i++) {
            if (i > 0) names.append("\n");
            names.append(docs.get(i).name);
        }
        if (docs.size() > 3) names.append("\ndan ").append(docs.size() - 3).append(" lainnya");
        View r = row("Dokumen · " + docs.size(), names.toString(), Neo.PAPER);
        r.setOnClickListener(v -> DocSheet.list(this, item, () -> pickDoc.launch(DocSheet.MIME_TYPES), this::load));
        r.setContentDescription("Dokumen: " + names.toString().replace('\n', ',') + ". Ketuk untuk membuka daftarnya.");
        panels.addView(r);
    }

    private String templateKey() {
        return col == null || col.template == null ? "" : col.template;
    }

    /** Tombol putar cerita barang kalau sudah direkam. */
    private void buildStory() {
        storyButton = null;
        if (item.storyAudio.isEmpty() || !new File(item.storyAudio).exists()) return;
        storyButton = Ui.button(this, storyPlayer != null ? "Hentikan cerita" : "Putar cerita barang", 0,
                v -> toggleStory());
        panels.addView(storyButton, Ui.fullWidth(this, 54, 14));
    }

    private void toggleStory() {
        if (storyPlayer != null) {
            stopStory();
            return;
        }
        try {
            android.media.MediaPlayer p = new android.media.MediaPlayer();
            p.setDataSource(item.storyAudio);
            p.setOnCompletionListener(mp -> stopStory());
            p.prepare();
            p.start();
            storyPlayer = p;
            if (storyButton != null) storyButton.setText("HENTIKAN CERITA");
        } catch (Exception e) {
            toast("Cerita tidak bisa diputar");
        }
    }

    private void stopStory() {
        if (storyPlayer == null) return;
        storyPlayer.release();
        storyPlayer = null;
        if (storyButton != null) storyButton.setText("PUTAR CERITA BARANG");
    }

    private void recordStory() {
        stopStory();
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            StorySheet.show(this, item, this::load);
        } else {
            askMic.launch(android.Manifest.permission.RECORD_AUDIO);
        }
    }

    /** Hari jadi barang dalam seminggu terakhir: catatan kecil dan gambar untuk dibagikan. */
    private void buildAnniversary() {
        if (!Models.S_OWNED.equals(item.status)) return;
        int[] recent = Anniversary.recent(item.acquiredAt, System.currentTimeMillis(), 7,
                java.util.TimeZone.getDefault());
        if (recent == null) return;
        String when = recent[1] == 0 ? "hari ini" : recent[1] == 1 ? "kemarin" : recent[1] + " hari lalu";
        panels.addView(row("Hari jadi", Anniversary.label(recent[0]) + " bersama barang ini, " + when + ".",
                Neo.ACCENT));
        panels.addView(Ui.button(this, "Bagikan kartu hari jadi", 0, v -> {
            if (Prefs.hideValue(this)) toast("Angka rupiah disembunyikan, mengikuti tombol mata");
            CardShare.sharePng(this, AnniversaryCard.build(this, cardData(), recent[0], item.acquiredAt),
                    "hari_jadi_" + item.code + ".png", Anniversary.label(recent[0]) + " bersama " + item.name,
                    "Bagikan kartu hari jadi");
        }), Ui.fullWidth(this, 54, 10));
    }

    private void certificateSheet() {
        // pilihan yang disorot mengikuti tombol mata
        boolean hidden = Prefs.hideValue(this);
        new NeoSheet(this, "Sertifikat PDF")
                .addButton("Dengan harga dan nilai", hidden ? 1 : 0, () -> shareCertificate(true))
                .addButton("Tanpa angka rupiah", hidden ? 0 : 1, () -> shareCertificate(false))
                .show();
    }

    private void shareCertificate(boolean withMoney) {
        Item subject = item;
        Collection collection = col;
        toast("Menyiapkan PDF…");
        new Thread(() -> {
            try {
                File dir = new File(getCacheDir(), "share");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, "catatan_" + subject.code + ".pdf");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    CertificatePdf.write(this, subject, collection, out, withMoney);
                }
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        CardShare.shareFile(this, f, "application/pdf", subject.name, "Bagikan catatan kepemilikan");
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuat PDF"));
            }
        }).start();
    }

    /** Deretan semua foto, muncul kalau item punya foto selain sampul. Ketuk untuk melihat penuh. */
    private void buildPhotos() {
        List<String> photos = ItemPhotos.all(item);
        if (photos.size() < 2) return;
        panels.addView(Ui.label(this, "Foto · " + photos.size()));
        FlowLayout strip = new FlowLayout(this);
        for (int i = 0; i < photos.size(); i++) {
            final int index = i;
            ImageView photo = Ui.thumb(this, photos.get(i));
            photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            photo.setContentDescription("Foto " + (i + 1) + " dari " + photos.size() + ", ketuk untuk memperbesar");
            photo.setOnClickListener(v -> startActivity(new Intent(this, PhotoViewerActivity.class)
                    .putExtra(PhotoViewerActivity.EXTRA_ITEM, itemId)
                    .putExtra(PhotoViewerActivity.EXTRA_INDEX, index)));
            ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(dp(68), dp(68));
            lp.setMargins(0, 0, dp(10), dp(10));
            strip.addView(photo, lp);
        }
        panels.addView(strip, wrapTopParams(0));
    }

    private LinearLayout.LayoutParams wrapTopParams(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }

    /** Satu baris riwayat: nama peminjam, tanggal, dan status (dipinjam, terlambat, atau kembali). */
    private View loanRow(Loan l, long now) {
        boolean returned = l.returnedAt > 0;
        boolean late = !returned && l.dueAt < now;
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.flat(this, Neo.PAPER, 14));
        box.setPadding(dp(14), dp(10), dp(12), dp(10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(l.borrower);
        TextView when = new TextView(this, null, 0, R.style.Neo_Label);
        when.setText(("DIPINJAM " + Fmt.date(l.loanedAt) + (returned ? " · KEMBALI " + Fmt.date(l.returnedAt)
                : " · TEMPO " + Fmt.date(l.dueAt))).toUpperCase(java.util.Locale.ROOT));
        col.addView(name);
        col.addView(when);
        box.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setTextSize(10);
        tag.setText(returned ? "KEMBALI" : late ? "TERLAMBAT" : "DIPINJAM");
        tag.setBackground(Neo.flat(this, returned ? Neo.MINT : late ? Neo.PINK : Neo.ORANGE, 99));
        tag.setTextColor(Neo.ON_FILL);
        tag.setPadding(dp(8), dp(1), dp(8), dp(1));
        box.addView(tag);
        return box;
    }

    private View row(String label, String value, int fill) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.flat(this, fill, 16));
        box.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView l = new TextView(this, null, 0, R.style.Neo_Label);
        l.setText(label.toUpperCase(java.util.Locale.ROOT));
        TextView v = new TextView(this, null, 0, R.style.Neo_Body);
        v.setText(value);
        v.setGravity(Gravity.START);
        if (fill != Neo.PAPER) {
            l.setTextColor(Neo.MUTED_ON_FILL);
            v.setTextColor(Neo.ON_FILL);
        }
        box.addView(l);
        box.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        box.setLayoutParams(lp);
        return box;
    }

    /** Buka menu bagikan berisi pesan pengingat, untuk dikirim lewat WhatsApp atau aplikasi pesan lain. */
    private void remind(Loan l) {
        String text = LoanMessage.text(l.borrower, item.name, item.code, Fmt.date(l.loanedAt), Fmt.date(l.dueAt),
                l.dueAt < System.currentTimeMillis());
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "Kirim pengingat"));
    }

    private void shareCard() {
        if (Prefs.hideValue(this)) toast("Angka rupiah disembunyikan, mengikuti tombol mata");
        CardShare.share(this, cardData(), item.name + " · " + item.code + " · skor " + item.score);
    }
}
