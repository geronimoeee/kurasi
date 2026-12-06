package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Sales;

/** Riwayat penjualan: hasil, untung rugi per bulan, dan daftar barang yang sudah dijual. */
public class SalesActivity extends ScrollScreenActivity {
    private static final int MONTHS = 6;
    private boolean hidden;
    /** Biaya perawatan per barang, ikut mengurangi untung. */
    private java.util.Map<Long, Long> costs = java.util.Collections.emptyMap();

    @Override
    protected String screenTitle() {
        return "Penjualan";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        hidden = Prefs.hideValue(this);
        long now = System.currentTimeMillis();
        costs = Repo.get(this).costTotals();
        Sales.Summary s = Sales.summary(Repo.get(this).items(0, null, null), costs, MONTHS, now);
        if (s.sold.isEmpty()) {
            content.addView(text("Belum ada barang yang dijual. Ubah status sebuah item menjadi Terjual, atau pakai "
                    + "pilih banyak di Binder.", R.style.Neo_Body, 14, Neo.INK), wrapTop(18));
            return;
        }

        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setBackgroundResource(R.drawable.bg_stage);
        stage.setPadding(dp(18), dp(16), dp(18), dp(18));
        stage.addView(text((s.sold.size() - s.traded) + " BARANG TERJUAL" + (s.traded > 0 ? " · " + s.traded + " DITUKAR" : ""), R.style.Neo_Mono, 11, Neo.STAGE_MUTED));
        stage.addView(text(hidden ? "Rp ••••" : Fmt.rp(s.proceeds), R.style.Neo_Display, 40, Neo.STAGE_TEXT));
        String result = s.priced == 0 ? "Isi harga jual untuk melihat untung atau ruginya."
                : hidden ? "Untung rugi disembunyikan."
                : (s.profit >= 0 ? "Untung " : "Rugi ") + Fmt.rp(Math.abs(s.profit)) + " dari " + s.priced
                + " barang berharga jual" + (hasCosts(s) ? ", setelah biaya perawatan" : "");
        stage.addView(text(result, R.style.Neo_Body, 14,
                hidden || s.priced == 0 ? Neo.STAGE_MUTED : s.profit >= 0 ? Neo.MINT : Neo.PINK));
        content.addView(stage, wrapTop(14));

        content.addView(Ui.label(this, "Untung rugi " + MONTHS + " bulan terakhir"));
        content.addView(chart(s.monthly, now), wrapTop(0));

        content.addView(Ui.label(this, "Barang terjual"));
        for (int i = 0; i < s.sold.size(); i++) content.addView(row(s.sold.get(i)), wrapTop(i == 0 ? 0 : 10));
    }

    /** Ada biaya perawatan pada barang yang dihitung untung ruginya. */
    private boolean hasCosts(Sales.Summary s) {
        for (id.kurasi.app.data.Models.Item it : s.sold) {
            if (it.soldPrice > 0 && !it.traded() && costs.containsKey(it.id)) return true;
        }
        return false;
    }

    /** Batang ke atas untuk untung (hijau), batang merah muda untuk rugi. */
    private View chart(long[] monthly, long now) {
        long max = 1;
        for (long v : monthly) max = Math.max(max, Math.abs(v));
        LinearLayout chart = new LinearLayout(this);
        chart.setGravity(Gravity.BOTTOM);
        chart.setBackground(Neo.flat(this, Neo.PAPER, 18));
        chart.setPadding(dp(12), dp(10), dp(12), dp(10));
        Calendar month = Calendar.getInstance();
        month.setTimeInMillis(now);
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.add(Calendar.MONTH, -(monthly.length - 1));
        for (int i = 0; i < monthly.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            long v = monthly[i];
            TextView amount = text(v == 0 ? "0" : hidden ? "••" : (v > 0 ? "+" : "-") + Fmt.jt(Math.abs(v)),
                    R.style.Neo_Mono, 10, Neo.INK);
            amount.setGravity(Gravity.CENTER);
            amount.setMaxLines(1);
            col.addView(amount);
            View bar = new View(this);
            bar.setBackground(Neo.flat(this, v == 0 ? Neo.COMMON : hidden ? Neo.COMMON : v > 0 ? Neo.MINT : Neo.PINK, 6));
            int height = v == 0 ? dp(8) : Math.max(dp(14), (int) (dp(80) * Math.abs(v) / (float) max));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
            bl.setMargins(0, dp(3), 0, dp(3));
            col.addView(bar, bl);
            col.addView(text(Fmt.monthShort(month.getTimeInMillis()), R.style.Neo_Label, 10, Neo.MUTED));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) cl.setMarginStart(dp(6));
            chart.addView(col, cl);
            month.add(Calendar.MONTH, 1);
        }
        return chart;
    }

    private View row(Item it) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.flat(this, Neo.PAPER, 16));
        box.setPadding(dp(8), dp(8), dp(12), dp(8));
        box.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
        box.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(it.name, R.style.Neo_Body, 14, Neo.INK);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        String when = it.soldAt > 0 ? Fmt.date(it.soldAt) : "Tanggal belum diisi";
        String price = it.traded() ? "ditukar dengan " + it.tradeWith
                : it.soldPrice <= 0 ? "harga jual belum diisi" : hidden ? "Rp ••••" : Fmt.rp(it.soldPrice);
        info.addView(text((when + " · " + price).toUpperCase(Locale.ROOT), R.style.Neo_Label, 10, Neo.MUTED));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(10));
        il.setMarginEnd(dp(8));
        box.addView(info, il);
        if (it.soldPrice > 0 && !hidden) {
            long diff = id.kurasi.app.util.Costs.profit(it.soldPrice, it.price,
                    id.kurasi.app.util.Costs.of(costs, it.id));
            TextView tag = text((diff >= 0 ? "+" : "-") + Fmt.jt(Math.abs(diff)), R.style.Neo_Mono, 11, Neo.ON_FILL);
            tag.setBackground(Neo.flat(this, diff >= 0 ? Neo.MINT : Neo.PINK, 99));
            tag.setPadding(dp(8), dp(1), dp(8), dp(1));
            box.addView(tag);
        }
        return box;
    }

    private TextView text(String value, int style, int sizeSp, int color) {
        TextView t = new TextView(this, null, 0, style);
        t.setText(value);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }
}
