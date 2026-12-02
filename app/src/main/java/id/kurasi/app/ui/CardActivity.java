package id.kurasi.app.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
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
import id.kurasi.app.util.CertificatePdf;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.LoanMessage;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_card);
        repo = Repo.get(this);
        itemId = getIntent().getLongExtra("id", 0);
        card = findViewById(R.id.card);
        panels = findViewById(R.id.panels);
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

    /** Kartu membesar sambil sedikit berputar, lalu kilau menyapu untuk tier Epic ke atas. */
    private void startReveal() {
        card.setScaleX(0.3f);
        card.setScaleY(0.3f);
        card.setAlpha(0f);
        card.setRotation(-14f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setStartDelay(150).setDuration(620)
                .setInterpolator(new OvershootInterpolator(1.4f))
                .withEndAction(() -> {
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
                });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (reveal != null) reveal.cancel();
        tilt.stop();
    }

    @Override
    protected void onUndone() {
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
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
        loanButton.setVisibility(item.loaned || Models.S_OWNED.equals(item.status) ? View.VISIBLE : View.GONE);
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
                if (item.soldPrice > 0 && hidden) {
                    status += " Rp ••••";
                } else if (item.soldPrice > 0) {
                    status += " " + Fmt.rp(item.soldPrice);
                    if (item.price > 0) {
                        long diff = item.soldPrice - item.price;
                        status += (diff >= 0 ? " (untung " : " (rugi ") + Fmt.rp(Math.abs(diff)) + ")";
                    }
                }
                status += when;
                break;
            default: status = "Dimiliki · di rak";
        }
        if (loan != null) {
            status = "Dipinjam " + loan.borrower + " · kembali " + Fmt.date(loan.dueAt);
        }
        panels.addView(row("Status", status, loan != null && loan.dueAt < System.currentTimeMillis() ? Neo.ORANGE : Neo.PAPER));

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
            if (!item.note.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("Catatan: ").append(item.note);
            }
            if (sb.length() > 0) {
                panels.addView(row("Rincian", sb.toString(), Neo.PAPER));
            }
        }

        if (!Models.S_WISHLIST.equals(item.status)) {
            panels.addView(Ui.button(this, "Linimasa", 1, v -> TimelineSheet.show(this, item)),
                    Ui.fullWidth(this, 54, 14));
        }
        if (Models.S_OWNED.equals(item.status)) {
            panels.addView(Ui.button(this, "Sertifikat PDF", 1, v -> certificateSheet()),
                    Ui.fullWidth(this, 54, 10));
        }
        panels.addView(Ui.button(this, "Duplikat item", 1, v ->
                startActivity(new Intent(this, ItemFormActivity.class).putExtra(ItemFormActivity.EXTRA_COPY, itemId))),
                Ui.fullWidth(this, 54, 10));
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
