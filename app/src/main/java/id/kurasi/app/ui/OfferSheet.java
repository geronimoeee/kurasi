package id.kurasi.app.ui;

import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Offer;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Costs;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Offers;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.widget.KurasiWidget;

/** Tawaran pembeli untuk barang yang dimiliki: catat, bandingkan, dan jual ke penawar. */
final class OfferSheet {
    private OfferSheet() {}

    /** Catat tawaran baru. */
    static void add(BaseActivity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Catat tawaran");
        LinearLayout body = s.body();

        body.addView(Ui.label(a, "Siapa yang menawar"));
        EditText buyer = new EditText(a, null, 0, R.style.Neo_Input);
        buyer.setHint("Nama atau akun pembeli");
        buyer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        buyer.setSingleLine(true);
        body.addView(buyer);

        body.addView(Ui.label(a, "Tawarannya"));
        EditText amount = new EditText(a, null, 0, R.style.Neo_Input);
        amount.setHint("Rp 0");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER);
        amount.addTextChangedListener(new MoneyWatcher(amount, null));
        body.addView(amount);

        body.addView(Ui.label(a, "Catatan (boleh kosong)"));
        EditText note = new EditText(a, null, 0, R.style.Neo_Input);
        note.setHint("Misalnya: COD Sabtu, minta bonus box");
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setSingleLine(true);
        body.addView(note);

        body.addView(Ui.button(a, "Simpan tawaran", 0, v -> {
            String who = buyer.getText().toString().trim();
            long rp = Fmt.parseMoney(amount.getText());
            if (who.isEmpty()) {
                buyer.setError("Tulis siapa yang menawar");
                buyer.requestFocus();
                return;
            }
            if (rp <= 0) {
                amount.setError("Isi jumlah tawarannya");
                amount.requestFocus();
                return;
            }
            Repo.get(a).addOffer(item.id, who, rp, System.currentTimeMillis(), note.getText().toString());
            Toast.makeText(a, "Tawaran " + Fmt.rp(rp) + " dicatat", Toast.LENGTH_SHORT).show();
            s.dismiss();
        }), Ui.fullWidth(a, 56, 14));
        s.onDismiss(after);
        s.show();
    }

    /** Semua tawaran, tertinggi dulu. Ketuk satu untuk menjual ke penawarnya atau menghapusnya. */
    static void list(BaseActivity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Tawaran");
        fill(a, s, item, after);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(BaseActivity a, NeoSheet s, Item item, Runnable after) {
        LinearLayout body = s.body();
        body.removeAllViews();
        boolean hidden = Prefs.hideValue(a);
        Repo repo = Repo.get(a);
        List<Offer> offers = repo.offersOf(item.id);
        long costs = Costs.total(repo.costsOf(item.id));
        Offer top = Offers.top(offers);

        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText(offers.isEmpty() ? "Belum ada tawaran. Catat tiap tawaran supaya mudah membandingkannya."
                : hidden ? offers.size() + " tawaran. Ketuk satu untuk menjual atau menghapus."
                : offers.size() + " tawaran, tertinggi " + Fmt.rp(top.amount) + " dari " + top.buyer + ". "
                + gainText(top.amount, item.price, costs));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        il.bottomMargin = Neo.dp(a, 10);
        body.addView(info, il);

        for (Offer o : offers) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(a, o == top ? Neo.MINT : Neo.PAPER, 14));
            row.setPadding(Neo.dp(a, 12), Neo.dp(a, 10), Neo.dp(a, 12), Neo.dp(a, 10));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView who = new TextView(a, null, 0, R.style.Neo_Body);
            who.setText(o.buyer);
            TextView meta = new TextView(a, null, 0, R.style.Neo_Label);
            meta.setText((Fmt.date(o.at) + (o.note.isEmpty() ? "" : " · " + o.note)).toUpperCase(Locale.ROOT));
            col.addView(who);
            col.addView(meta);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView rp = new TextView(a, null, 0, R.style.Neo_Mono);
            rp.setText(hidden ? "Rp ••••" : Fmt.rp(o.amount));
            row.addView(rp);
            if (o == top) Neo.onFill(row);
            row.setContentDescription(o.buyer + (hidden ? "" : ", " + Fmt.rp(o.amount))
                    + (o == top ? ", tawaran tertinggi" : "") + ". Ketuk untuk memilih tindakan.");
            row.setOnClickListener(v -> actions(a, s, item, o, after));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.bottomMargin = Neo.dp(a, 8);
            body.addView(row, rl);
        }
        body.addView(Ui.button(a, "Catat tawaran baru", 0, v -> {
            s.dismiss();
            add(a, item, after);
        }), Ui.fullWidth(a, 54, 14));
    }

    private static void actions(BaseActivity a, NeoSheet list, Item item, Offer o, Runnable after) {
        boolean hidden = Prefs.hideValue(a);
        NeoSheet s = new NeoSheet(a, o.buyer);
        long costs = Costs.total(Repo.get(a).costsOf(item.id));
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText(hidden ? "Pilih tindakan untuk tawaran ini."
                : "Tawaran " + Fmt.rp(o.amount) + ". " + gainText(o.amount, item.price, costs));
        s.body().addView(info);
        s.addButton("Jual ke " + o.buyer, 0, () -> sell(a, list, item, o));
        s.addButton("Hapus tawaran", 2, () -> {
            Repo.get(a).deleteOffer(o.id);
            fill(a, list, item, after);
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    private static void sell(BaseActivity a, NeoSheet list, Item item, Offer o) {
        Repo repo = Repo.get(a);
        long now = System.currentTimeMillis();
        if (!repo.sellToOffer(item.id, o.id, now)) {
            Toast.makeText(a, "Barangnya sudah tidak bisa dijual", Toast.LENGTH_SHORT).show();
            return;
        }
        KurasiWidget.refresh(a);
        android.content.Context app = a.getApplicationContext();
        List<Long> ids = Collections.singletonList(item.id);
        Undo.offer(item.name + " terjual ke " + o.buyer, () -> {
            Repo.get(app).undoSold(ids, now);
            KurasiWidget.refresh(app);
        });
        // menutup daftar membuat kartu memuat ulang (statusnya sudah terjual); tawarannya tetap jadi riwayat
        list.dismiss();
        Undo.show(a);
    }

    /** "Untung Rp X setelah modal" atau "Rugi Rp X"; menyebut biaya perawatan kalau ada. */
    static String gainText(long amount, long price, long costs) {
        long gain = Offers.gain(amount, price, costs);
        return (gain >= 0 ? "Untung " : "Rugi ") + Fmt.rp(Math.abs(gain))
                + (costs > 0 ? " setelah harga beli dan biaya perawatan." : " dari harga beli.");
    }
}
