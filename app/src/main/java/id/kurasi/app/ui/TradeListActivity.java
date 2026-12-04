package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.TradeText;

/** Barang yang boleh ditukar, dikirim ke teman bersama wishlist supaya mudah mencari yang cocok. */
public class TradeListActivity extends ScrollScreenActivity {
    /** Batas pilihan di sheet, supaya koleksi besar tidak membuat sheet terlalu panjang. */
    private static final int PICK_MAX = 60;

    @Override
    protected String screenTitle() {
        return "Siap tukar";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Item> owned = repo.items(0, Models.S_OWNED, null);
        List<Item> offer = new ArrayList<>();
        for (Item it : owned) if (it.tradeable) offer.add(it);
        List<Item> wanted = repo.items(0, Models.S_WISHLIST, null);

        TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
        intro.setText(offer.isEmpty()
                ? "Belum ada barang yang ditandai siap tukar. Pilih barang dobel atau yang sudah jarang dipakai, "
                + "lalu kirim daftarnya ke teman bersama wishlist-mu."
                : offer.size() + " barang siap ditukar, " + wanted.size() + " barang di wishlist.");
        intro.setTextSize(14);
        content.addView(intro, wrapTop(16));

        for (Item it : offer) content.addView(row(repo, it), wrapTop(10));

        content.addView(Ui.button(this, "Pilih barang", offer.isEmpty() ? 0 : 1, v -> pick(owned)),
                Ui.fullWidth(this, 56, 18));
        if (!offer.isEmpty()) {
            content.addView(Ui.button(this, "Kirim daftar ke teman", 0, v -> {
                boolean hidden = Prefs.hideValue(this);
                if (hidden) toast("Angka rupiah disembunyikan, mengikuti tombol mata");
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, TradeText.build(offer, wanted, !hidden));
                startActivity(Intent.createChooser(send, "Kirim daftar tukar"));
            }), Ui.fullWidth(this, 56, 10));
        }
    }

    private LinearLayout row(Repo repo, Item it) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, Neo.PAPER, 14));
        row.setPadding(dp(6), dp(6), dp(10), dp(6));
        row.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this, null, 0, R.style.Neo_Body);
        n.setText(it.name);
        n.setTextSize(14);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText((it.collectionName + " · " + it.condition + (it.loaned ? " · sedang dipinjam" : ""))
                .toUpperCase(Locale.ROOT));
        meta.setTextSize(10);
        info.addView(n);
        info.addView(meta);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(10));
        row.addView(info, il);
        TextView drop = Ui.chip(this, "Lepas", false, v -> {
            repo.setTradeable(it.id, false);
            Undo.offer(it.name + " dilepas dari daftar", () ->
                    Repo.get(getApplicationContext()).setTradeable(it.id, true));
            rebuild();
            Undo.show(this);
        });
        drop.setContentDescription("Hapus " + it.name + " dari daftar siap tukar");
        row.addView(drop);
        row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
        return row;
    }

    /** Tandai beberapa barang sekaligus. */
    private void pick(List<Item> owned) {
        NeoSheet s = new NeoSheet(this, "Pilih barang siap tukar");
        if (owned.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada barang di binder.");
            s.body().addView(none);
        }
        FlowLayout chips = new FlowLayout(this);
        List<Item> shown = owned.subList(0, Math.min(PICK_MAX, owned.size()));
        boolean[] on = new boolean[shown.size()];
        for (int i = 0; i < shown.size(); i++) {
            Item it = shown.get(i);
            int k = i;
            on[k] = it.tradeable;
            TextView chip = Ui.chip(this, it.name, it.tradeable, null);
            chip.setOnClickListener(v -> {
                on[k] = !on[k];
                chip.setSelected(on[k]);
            });
            chips.addView(chip);
        }
        s.body().addView(chips);
        if (owned.size() > PICK_MAX) {
            TextView more = new TextView(this, null, 0, R.style.Neo_Label);
            more.setText(("+" + (owned.size() - PICK_MAX) + " barang lain bisa ditandai dari kartunya")
                    .toUpperCase(Locale.ROOT));
            s.body().addView(more, wrapTop(8));
        }
        s.addButton("Simpan", 0, () -> {
            Repo repo = Repo.get(this);
            for (int i = 0; i < shown.size(); i++) {
                if (on[i] != shown.get(i).tradeable) repo.setTradeable(shown.get(i).id, on[i]);
            }
            rebuild();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }
}
