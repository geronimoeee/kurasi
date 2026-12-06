package id.kurasi.app.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Capacity;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.WishWait;
import id.kurasi.app.util.WishlistText;

/** Barang incaran dengan target harga. Notifikasi dikirim saat harga di bawah target. */
public class WishlistActivity extends ScrollScreenActivity {

    @Override
    protected String screenTitle() {
        return "Wishlist";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    /** Angka rupiah ringkas, disamarkan kalau tombol mata aktif. */
    private String money(long amount) {
        return Prefs.hideValue(this) ? "••••" : Fmt.jt(amount).toUpperCase(java.util.Locale.ROOT);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Item> items = repo.items(0, Models.S_WISHLIST, null);

        LinearLayout sum = new LinearLayout(this);
        sum.setOrientation(LinearLayout.VERTICAL);
        sum.setBackground(Neo.card(this, Neo.PINK, 22, 5));
        sum.setPadding(dp(16), dp(12), dp(21), dp(19));
        TextView l = new TextView(this, null, 0, R.style.Neo_Mono);
        l.setText("TOTAL TARGET · " + items.size() + " ITEM");
        sum.addView(l);
        LinearLayout big = new LinearLayout(this);
        big.setGravity(Gravity.BOTTOM);
        TextView n = new TextView(this, null, 0, R.style.Neo_Display);
        n.setText(Prefs.hideValue(this) ? "••••" : Fmt.juta(repo.wishlistTarget()));
        n.setTextSize(68);
        big.addView(n);
        TextView u = new TextView(this, null, 0, R.style.Neo_Display);
        u.setText(" JUTA RP");
        u.setTextSize(28);
        u.setPadding(dp(8), 0, 0, dp(6));
        big.addView(u);
        sum.addView(big);
        int hit = 0;
        for (Item it : items) if (it.targetPrice > 0 && it.price <= it.targetPrice) hit++;
        TextView sub = new TextView(this, null, 0, R.style.Neo_Mono);
        long saved = 0;
        for (Item it : items) saved += it.saved;
        sub.setText(hit + " ITEM SUDAH DI BAWAH TARGET" + (saved > 0 ? " · TABUNGAN " + money(saved) : ""));
        sum.addView(sub);
        Neo.onFill(sum);
        content.addView(sum, wrapTop(18));

        if (items.isEmpty()) {
            TextView e = new TextView(this, null, 0, R.style.Neo_Body);
            e.setText("Wishlist kosong. Tambahkan barang incaran beserta target harganya.");
            content.addView(e, wrapTop(20));
        }

        for (Item it : items) content.addView(row(it), wrapTop(16));

        content.addView(Ui.button(this, "+ Barang incaran", 0, v ->
                startActivity(new Intent(this, ItemFormActivity.class).putExtra("wishlist", true))), Ui.fullWidth(this, 58, 24));
        if (!items.isEmpty()) {
            content.addView(Ui.button(this, "Bagikan wishlist", 1, v -> share(items)), Ui.fullWidth(this, 54, 12));
        }
    }

    private void share(List<Item> items) {
        boolean hidden = Prefs.hideValue(this);
        if (hidden) toast("Angka rupiah disembunyikan, mengikuti tombol mata");
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, WishlistText.build(items, !hidden));
        startActivity(Intent.createChooser(send, "Bagikan wishlist"));
    }

    private LinearLayout row(Item it) {
        boolean below = it.targetPrice > 0 && it.price <= it.targetPrice;
        LinearLayout box = new LinearLayout(this);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(10), dp(10), dp(14), dp(14));
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setOnClickListener(v -> actions(it));

        ImageView img = new ImageView(this);
        img.setBackground(Neo.flat(this, Neo.BG, 12));
        img.setPadding(dp(2), dp(2), dp(2), dp(2));
        Bitmap b = ImageStore.load(it.photo, 300);
        if (b != null) {
            img.setScaleType(ImageView.ScaleType.FIT_XY);
            img.setImageTintList(null);
            img.setImageDrawable(id.kurasi.app.ui.view.PhotoFit.drawable(b, dp(10)));
        } else {
            img.setImageResource(R.drawable.ic_image);
            img.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.INK));
            img.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        }
        box.addView(img, new LinearLayout.LayoutParams(dp(72), dp(72)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Display);
        name.setText(it.name.toUpperCase(java.util.Locale.ROOT));
        name.setTextSize(23);
        name.setMaxLines(2);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setTextSize(10);
        tag.setText(below ? "TERCAPAI" : it.targetPrice > 0 ? "BELUM" : "TANPA TARGET");
        tag.setBackground(Neo.flat(this, below ? Neo.MINT : Neo.COMMON, 99));
        tag.setTextColor(Neo.ON_FILL);
        tag.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout.LayoutParams tg = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tg.setMarginStart(dp(6));
        top.addView(tag, tg);
        info.addView(top);

        TextView price = new TextView(this, null, 0, R.style.Neo_Label);
        price.setText("SEKARANG " + money(it.price)
                + (it.targetPrice > 0 ? " · TARGET " + money(it.targetPrice) : ""));
        info.addView(price);
        if (it.waitUntil > 0) {
            TextView wait = new TextView(this, null, 0, R.style.Neo_Label);
            wait.setText(WishWait.text(it.waitUntil, System.currentTimeMillis(), java.util.TimeZone.getDefault())
                    .toUpperCase(java.util.Locale.ROOT));
            info.addView(wait);
        }

        if (it.targetPrice > 0) {
            int pct = below ? 100 : (int) Math.max(5, it.targetPrice * 100 / Math.max(1, it.price));
            LinearLayout track = new LinearLayout(this);
            track.setBackground(Neo.flat(this, Neo.BG, 6));
            track.setPadding(dp(2), dp(2), dp(2), dp(2));
            android.view.View fill = new android.view.View(this);
            fill.setBackground(Neo.flat(this, below ? Neo.MINT : Neo.ORANGE, 4));
            track.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct));
            track.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - pct));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(12));
            pl.topMargin = dp(6);
            info.addView(track, pl);
        }
        if (it.saved > 0) {
            long goal = id.kurasi.app.util.Savings.goal(it);
            int pct = id.kurasi.app.util.Savings.percent(it.saved, goal);
            TextView s = new TextView(this, null, 0, R.style.Neo_Label);
            s.setText("TABUNGAN " + money(it.saved) + (goal > 0 ? " DARI " + money(goal) + " · " + pct + "%" : ""));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = dp(6);
            info.addView(s, sl);
            LinearLayout track = new LinearLayout(this);
            track.setBackground(Neo.flat(this, Neo.BG, 6));
            track.setPadding(dp(2), dp(2), dp(2), dp(2));
            android.view.View fill = new android.view.View(this);
            fill.setBackground(Neo.flat(this, Neo.CYAN, 4));
            int shown = Math.max(3, pct);
            track.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, shown));
            track.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - shown));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
            tl.topMargin = dp(4);
            info.addView(track, tl);
        }
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(12));
        box.addView(info, il);
        return box;
    }

    private void buy(long id) {
        Repo repo = Repo.get(this);
        Item full = repo.item(id);
        if (full == null) return;
        full.status = Models.S_OWNED;
        full.acquiredAt = System.currentTimeMillis();
        full.value = 0;
        repo.saveItem(full);
        Models.Collection col = repo.collection(full.collectionId);
        int count = col == null ? 0 : repo.ownedIn(col.id, 0);
        toast(col != null && Capacity.over(count, col.maxItems, 0)
                ? "Masuk ke binder: " + full.code + ". " + col.name + " sekarang " + count + " dari batas " + col.maxItems
                : "Masuk ke binder: " + full.code);
        onResume();
    }

    private void actions(Item it) {
        new NeoSheet(this, it.name)
                .addButton("Ubah harga atau target", 1, () ->
                        startActivity(new Intent(this, ItemFormActivity.class).putExtra("id", it.id)))
                .addButton("Catat harga", 1, () -> PriceSheet.add(this, it, this::rebuild))
                .addButton("Riwayat harga", 1, () -> PriceSheet.list(this, it, this::rebuild))
                .addButton(it.saved > 0 ? "Atur tabungan" : "Mulai menabung", 1, () -> saving(it))
                .addButton("Tandai sudah dibeli", 0, () -> {
                    long now = System.currentTimeMillis();
                    if (!WishWait.waiting(it.waitUntil, now, java.util.TimeZone.getDefault())) {
                        buy(it.id);
                        return;
                    }
                    TextView info = new TextView(this, null, 0, R.style.Neo_Body);
                    info.setText("Kamu memasang masa tunggu sampai " + Fmt.date(it.waitUntil) + " ("
                            + WishWait.text(it.waitUntil, now, java.util.TimeZone.getDefault())
                            + "). Masih yakin membelinya sekarang?");
                    info.setTextSize(14);
                    NeoSheet sheet = new NeoSheet(this, "Masa tunggu belum selesai");
                    sheet.body().addView(info);
                    sheet.addButton("Ya, sudah dibeli", 0, () -> buy(it.id))
                            .addButton("Tunggu dulu", 1, null)
                            .show();
                })
                .addButton("Hapus dari wishlist", 2, () -> new NeoSheet(this, "Hapus " + it.name + "?")
                        .addButton("Ya, hapus dari wishlist", 2, () -> {
                            List<Long> trashed = Repo.get(this).trashItem(it.id);
                            android.content.Context app = getApplicationContext();
                            Undo.offer("Dipindahkan ke tempat sampah", () -> {
                                for (long trashId : trashed) Repo.get(app).restoreTrash(trashId);
                            });
                            onResume();
                        })
                        .addButton("Batal", 1, null)
                        .show())
                .show();
    }

    /** Tambah atau ambil tabungan untuk satu barang incaran. */
    private void saving(Item it) {
        long goal = id.kurasi.app.util.Savings.goal(it);
        NeoSheet s = new NeoSheet(this, "Tabungan " + it.name);
        TextView now = new TextView(this, null, 0, R.style.Neo_Body);
        now.setText("Terkumpul " + id.kurasi.app.util.Fmt.rp(it.saved) + (goal > 0 ? " dari " + id.kurasi.app.util.Fmt.rp(goal)
                + ". Kurang " + id.kurasi.app.util.Fmt.rp(id.kurasi.app.util.Savings.remaining(it.saved, goal)) + "." : "."));
        now.setTextSize(14);
        s.body().addView(now);
        s.body().addView(Ui.label(this, "Jumlah"));
        android.widget.EditText amount = new android.widget.EditText(this, null, 0, R.style.Neo_Input);
        amount.setHint("Rp");
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        amount.addTextChangedListener(new MoneyWatcher(amount, null));
        s.body().addView(amount);
        id.kurasi.app.ui.view.FlowLayout quick = new id.kurasi.app.ui.view.FlowLayout(this);
        for (long q : new long[]{20_000, 50_000, 100_000, 500_000}) {
            quick.addView(Ui.chip(this, "+" + id.kurasi.app.util.Fmt.jt(q), false, v -> {
                long cur = id.kurasi.app.util.Fmt.parseMoney(amount.getText());
                amount.setText(String.valueOf(cur + q));
                amount.setSelection(amount.getText().length());
            }));
        }
        s.body().addView(quick);
        s.body().addView(Ui.button(this, "Tambah tabungan", 0, v -> change(s, it, amount, 1)), Ui.fullWidth(this, 56, 14));
        if (it.saved > 0) {
            s.body().addView(Ui.button(this, "Ambil dari tabungan", 1, v -> change(s, it, amount, -1)),
                    Ui.fullWidth(this, 54, 10));
        }
        s.show();
    }

    private void change(NeoSheet s, Item it, android.widget.EditText amount, int sign) {
        long v = id.kurasi.app.util.Fmt.parseMoney(amount.getText());
        if (v <= 0) {
            amount.setError("Isi jumlahnya dulu");
            amount.requestFocus();
            return;
        }
        long saved = Repo.get(this).addSaving(it.id, sign * v);
        long goal = id.kurasi.app.util.Savings.goal(it);
        toast(goal > 0 && saved >= goal ? "Tabungan " + it.name + " sudah cukup"
                : "Tabungan sekarang " + id.kurasi.app.util.Fmt.rp(saved));
        s.dismiss();
        rebuild();
    }
}
