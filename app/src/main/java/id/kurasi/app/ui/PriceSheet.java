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
import id.kurasi.app.data.Models.PricePoint;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.ui.view.ValueChartView;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.PriceLog;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.widget.KurasiWidget;

/** Riwayat harga barang incaran: catat harga dari berbagai toko dan lihat naik turunnya. */
final class PriceSheet {
    private PriceSheet() {}

    /** Catat harga baru. Harga itu juga jadi harga barangnya, jadi pengingat target harga ikut berlaku. */
    static void add(BaseActivity a, Item item, Runnable after) {
        Repo repo = Repo.get(a);
        NeoSheet s = new NeoSheet(a, "Catat harga");
        LinearLayout body = s.body();

        body.addView(Ui.label(a, "Harga sekarang"));
        EditText price = new EditText(a, null, 0, R.style.Neo_Input);
        price.setHint("Rp 0");
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        price.addTextChangedListener(new MoneyWatcher(price, null));
        body.addView(price);

        body.addView(Ui.label(a, "Di toko mana (boleh kosong)"));
        EditText store = new EditText(a, null, 0, R.style.Neo_Input);
        store.setHint("Misalnya: Tokopedia, toko Mangga Dua");
        store.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        store.setSingleLine(true);
        body.addView(store);
        List<String> known = PriceLog.stores(repo.pricesOf(item.id), item.store, 6);
        if (!known.isEmpty()) {
            FlowLayout chips = new FlowLayout(a);
            for (String name : known) {
                chips.addView(Ui.chip(a, name, false, v -> {
                    store.setText(name);
                    store.setSelection(name.length());
                }));
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.topMargin = Neo.dp(a, 8);
            body.addView(chips, cl);
        }

        body.addView(Ui.button(a, "Simpan harga", 0, v -> {
            long rp = Fmt.parseMoney(price.getText());
            if (rp <= 0) {
                price.setError("Isi harganya");
                price.requestFocus();
                return;
            }
            if (!repo.recordPrice(item.id, rp, store.getText().toString(), System.currentTimeMillis())) {
                Toast.makeText(a, "Barangnya sudah bukan barang incaran", Toast.LENGTH_SHORT).show();
                s.dismiss();
                return;
            }
            KurasiWidget.refresh(a);
            Toast.makeText(a, PriceLog.atOrBelowTarget(rp, item.targetPrice)
                    ? "Harga " + Fmt.rp(rp) + " dicatat, sudah di bawah target!"
                    : "Harga " + Fmt.rp(rp) + " dicatat", Toast.LENGTH_SHORT).show();
            s.dismiss();
        }), Ui.fullWidth(a, 56, 14));
        s.onDismiss(after);
        s.show();
    }

    /** Grafik, ringkasan, dan semua catatan harga. Tahan satu catatan untuk menghapusnya. */
    static void list(BaseActivity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Riwayat harga");
        fill(a, s, item, after);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(BaseActivity a, NeoSheet s, Item item, Runnable after) {
        LinearLayout body = s.body();
        body.removeAllViews();
        boolean hidden = Prefs.hideValue(a);
        List<PricePoint> log = Repo.get(a).pricesOf(item.id);

        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText(log.isEmpty() ? "Belum ada harga yang dicatat. Catat harga dari beberapa toko untuk melihat "
                + "mana yang paling murah dan ke mana arahnya." : summary(log, hidden));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        il.bottomMargin = Neo.dp(a, 10);
        body.addView(info, il);

        if (log.size() >= 2) body.addView(chart(a, log, item.targetPrice, hidden));

        List<PricePoint> newestFirst = new java.util.ArrayList<>(log);
        Collections.reverse(newestFirst);
        for (PricePoint p : newestFirst) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(a, Neo.PAPER, 14));
            row.setPadding(Neo.dp(a, 12), Neo.dp(a, 8), Neo.dp(a, 12), Neo.dp(a, 8));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView where = new TextView(a, null, 0, R.style.Neo_Body);
            where.setText(p.store.isEmpty() ? "Toko tidak dicatat" : p.store);
            TextView when = new TextView(a, null, 0, R.style.Neo_Label);
            when.setText(Fmt.date(p.at).toUpperCase(Locale.ROOT));
            col.addView(where);
            col.addView(when);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView rp = new TextView(a, null, 0, R.style.Neo_Mono);
            rp.setText(hidden ? "Rp ••••" : Fmt.rp(p.price));
            row.addView(rp);
            row.setContentDescription((p.store.isEmpty() ? "Toko tidak dicatat" : p.store) + ", " + Fmt.date(p.at)
                    + (hidden ? "" : ", " + Fmt.rp(p.price)) + ". Tahan untuk menghapus.");
            row.setOnLongClickListener(v -> {
                new NeoSheet(a, "Hapus catatan harga ini?")
                        .addButton("Hapus", 2, () -> {
                            Repo.get(a).deletePrice(p.id);
                            fill(a, s, item, after);
                        })
                        .addButton("Batal", 1, null)
                        .show();
                return true;
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.bottomMargin = Neo.dp(a, 8);
            body.addView(row, rl);
        }
        if (!log.isEmpty()) {
            TextView hint = new TextView(a, null, 0, R.style.Neo_Label);
            hint.setText("Tahan satu catatan untuk menghapusnya. Harga barangnya tidak ikut berubah.");
            body.addView(hint);
        }
        body.addView(Ui.button(a, "Catat harga baru", 0, v -> {
            s.dismiss();
            add(a, item, after);
        }), Ui.fullWidth(a, 54, 14));
    }

    /** Kalimat ringkas: harga sekarang, terendah beserta tokonya, dan arah perubahan terakhir. */
    static String summary(List<PricePoint> log, boolean hidden) {
        if (hidden) return log.size() + " catatan harga.";
        PricePoint now = PriceLog.latest(log), low = PriceLog.lowest(log);
        StringBuilder sb = new StringBuilder("Sekarang ").append(Fmt.rp(now.price));
        if (low != null && low != now) {
            sb.append(". Terendah ").append(Fmt.rp(low.price));
            if (!low.store.isEmpty()) sb.append(" di ").append(low.store);
        } else if (log.size() > 1) {
            sb.append(", ini yang terendah");
        }
        long change = PriceLog.lastChange(log);
        if (change != 0) {
            sb.append(". ").append(change < 0 ? "Turun " : "Naik ").append(Fmt.rp(Math.abs(change)))
                    .append(" dari catatan sebelumnya");
        }
        return sb.append('.').toString();
    }

    private static LinearLayout chart(BaseActivity a, List<PricePoint> log, long target, boolean hidden) {
        LinearLayout stage = new LinearLayout(a);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setBackgroundResource(R.drawable.bg_stage);
        stage.setPadding(Neo.dp(a, 14), Neo.dp(a, 12), Neo.dp(a, 12), Neo.dp(a, 12));
        TextView when = new TextView(a, null, 0, R.style.Neo_Mono);
        when.setTextSize(11);
        when.setTextColor(Neo.STAGE_MUTED);
        TextView value = new TextView(a, null, 0, R.style.Neo_Display);
        value.setTextSize(30);
        value.setTextColor(Neo.STAGE_TEXT);
        stage.addView(when);
        stage.addView(value);
        ValueChartView view = new ValueChartView(a);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Neo.dp(a, 150));
        vl.topMargin = Neo.dp(a, 8);
        stage.addView(view, vl);
        TextView legend = new TextView(a, null, 0, R.style.Neo_Mono);
        legend.setTextSize(10);
        legend.setTextColor(Neo.STAGE_MUTED);
        legend.setText(target > 0 ? "GARIS UNGU: HARGA · GARIS PUTUS: TARGET · GESER UNTUK MEMBACA"
                : "GESER UNTUK MEMBACA HARGA TIAP CATATAN");
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ll.topMargin = Neo.dp(a, 6);
        stage.addView(legend, ll);
        view.setData(PriceLog.chart(log, target), hidden, i -> {
            PricePoint p = log.get(i);
            when.setText((Fmt.date(p.at) + (p.store.isEmpty() ? "" : " · " + p.store)).toUpperCase(Locale.ROOT));
            value.setText(hidden ? "Rp ••••" : Fmt.rp(p.price));
            view.setContentDescription("Grafik harga. " + Fmt.date(p.at) + (hidden ? "" : ", " + Fmt.rp(p.price))
                    + (p.store.isEmpty() ? "" : ", di " + p.store));
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.bottomMargin = Neo.dp(a, 10);
        stage.setLayoutParams(sl);
        return stage;
    }
}
