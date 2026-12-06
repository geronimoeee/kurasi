package id.kurasi.app.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.ValueRecord;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.DonutView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.ui.view.ValueChartView;
import id.kurasi.app.util.Analytics;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Recap;
import id.kurasi.app.util.RecapCard;
import id.kurasi.app.util.Sales;

/** Analitik koleksi: perjalanan nilai, asal perubahannya, yang naik dan turun, komposisi, dan ringkasan tahunan. */
public class AnalyticsActivity extends ScrollScreenActivity {
    private static final int TOP = 5;
    private static final String[] RANGE_LABELS = {"3 bulan", "6 bulan", "1 tahun", "Semua"};
    /** Jumlah titik grafik untuk tiap rentang. */
    private static final int[] RANGE_POINTS = {14, 14, 13, 25};

    private int range = Analytics.RANGE_YEAR;
    private long collectionId;
    private boolean hidden;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            range = savedInstanceState.getInt("range", range);
            collectionId = savedInstanceState.getLong("collection");
        }
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("range", range);
        out.putLong("collection", collectionId);
    }

    @Override
    protected String screenTitle() {
        return "Analitik";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        hidden = Prefs.hideValue(this);
        if (collectionId > 0 && repo.collection(collectionId) == null) collectionId = 0;

        List<Item> all = repo.items(collectionId, null, null);
        List<Item> owned = new ArrayList<>();
        int undated = 0;
        for (Item it : all) {
            if (Models.S_OWNED.equals(it.status)) owned.add(it);
            else if (Models.S_SOLD.equals(it.status) && it.soldAt <= 0) undated++;
        }
        List<Item> tracked = Analytics.tracked(all);

        buildFilters(repo);
        if (tracked.isEmpty()) {
            content.addView(note("Belum ada barang yang dimiliki di sini. Tambahkan item beserta harganya, "
                    + "lalu grafiknya muncul."), wrapTop(18));
        } else {
            Map<Long, List<ValueRecord>> history = repo.allValues();
            long now = System.currentTimeMillis();
            long from = Analytics.rangeStart(range, tracked, history, now);
            buildChart(Analytics.series(tracked, history, from, now, RANGE_POINTS[range]));
            Analytics.Period period = Analytics.period(tracked, history, from, now, TOP);
            buildPeriod(period, from);
            buildMoves("Naik paling tinggi", period.up, Neo.MINT);
            buildMoves("Turun paling dalam", period.down, Neo.PINK);
            if (period.up.isEmpty() && period.down.isEmpty()) {
                content.addView(note("Belum ada perubahan nilai di periode ini. Catat nilai baru lewat kartu barang, "
                        + "menu Nilai, nota, dan garansi."), wrapTop(14));
            }
            if (collectionId == 0) buildShares(owned);
        }
        buildStores(Sales.stores(all));
        buildYears(Analytics.years(all, Repo.get(this).costTotals()));

        if (undated > 0) {
            TextView foot = note(undated + " barang terjual belum punya tanggal jual, jadi tidak masuk grafik. "
                    + "Isi tanggalnya lewat Ubah pada kartunya.");
            foot.setTextColor(Neo.MUTED);
            content.addView(foot, wrapTop(20));
        }
    }

    private void buildFilters(Repo repo) {
        FlowLayout ranges = new FlowLayout(this);
        for (int i = 0; i < RANGE_LABELS.length; i++) {
            final int index = i;
            ranges.addView(Ui.chip(this, RANGE_LABELS[i], i == range, v -> {
                range = index;
                rebuild();
            }));
        }
        content.addView(Ui.label(this, "Rentang waktu"));
        content.addView(ranges, wrapTop(0));

        List<Collection> cols = repo.collections();
        if (cols.size() < 2) return;
        FlowLayout scope = new FlowLayout(this);
        scope.addView(scopeChip(0, "Semua koleksi"));
        for (Collection col : cols) scope.addView(scopeChip(col.id, col.name));
        content.addView(Ui.label(this, "Koleksi"));
        content.addView(scope, wrapTop(0));
    }

    private View scopeChip(long id, String name) {
        return Ui.chip(this, name, id == collectionId, v -> {
            collectionId = id;
            rebuild();
        });
    }

    // ------------------------------------------------------------ grafik

    private void buildChart(List<Analytics.Point> points) {
        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setBackgroundResource(R.drawable.bg_stage);
        stage.setPadding(dp(16), dp(14), dp(14), dp(14));

        TextView when = text("", R.style.Neo_Mono, 11, Neo.STAGE_MUTED);
        TextView value = text("", R.style.Neo_Display, 40, Neo.STAGE_TEXT);
        TextView detail = text("", R.style.Neo_Label, 12, Neo.STAGE_MUTED);
        stage.addView(when);
        stage.addView(value);
        stage.addView(detail);

        ValueChartView chart = new ValueChartView(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190));
        cl.topMargin = dp(10);
        stage.addView(chart, cl);

        TextView legend = text("GARIS UNGU: NILAI · GARIS PUTUS: MODAL · GESER UNTUK MEMBACA", R.style.Neo_Mono, 10,
                Neo.STAGE_MUTED);
        stage.addView(legend, wrapTop(8));
        content.addView(stage, wrapTop(16));

        chart.setData(points, hidden, i -> {
            Analytics.Point p = points.get(i);
            when.setText(("Nilai pada " + Fmt.date(p.at)).toUpperCase(Locale.ROOT));
            value.setText(money(p.value));
            detail.setText("Modal " + money(p.cost) + " · " + p.count + " barang");
            chart.setContentDescription("Grafik nilai koleksi. " + Fmt.date(p.at) + ", nilai " + money(p.value)
                    + ", modal " + money(p.cost) + ", " + p.count + " barang. Ketuk dua kali untuk titik sebelumnya.");
        });
    }

    // ------------------------------------------------------------ ringkasan periode

    private void buildPeriod(Analytics.Period p, long from) {
        content.addView(Ui.label(this, "Sejak " + Fmt.date(from)));
        long change = p.endValue - p.startValue;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(14), dp(12), dp(18), dp(18));
        box.addView(text(change >= 0 ? "NILAI KOLEKSI BERTAMBAH" : "NILAI KOLEKSI BERKURANG", R.style.Neo_Mono, 11,
                Neo.INK));
        box.addView(text(signed(change), R.style.Neo_Display, 36, Neo.INK));

        LinearLayout parts = new LinearLayout(this);
        parts.setBaselineAligned(false);
        parts.addView(part("Dari " + p.newItems + " barang baru", signed(p.fromNewItems), Neo.CYAN), cell(0));
        // warna untung rugi ikut membocorkan arah perubahan, jadi netral saat disembunyikan
        int tone = hidden ? Neo.COMMON : p.fromValueChange >= 0 ? Neo.MINT : Neo.PINK;
        parts.addView(part("Dari perubahan nilai", signed(p.fromValueChange), tone), cell(10));
        box.addView(parts, wrapTop(10));
        if (p.soldItems > 0) {
            box.addView(part("Keluar karena " + p.soldItems + " barang dijual", signed(-p.soldValue), Neo.COMMON),
                    wrapTop(10));
        }
        content.addView(box, wrapTop(0));
    }

    private View part(String title, String amount, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.flatOnFill(this, color, 14));
        box.setPadding(dp(10), dp(8), dp(10), dp(10));
        TextView t = text(title, R.style.Neo_Label, 11, Neo.ON_FILL);
        TextView a = text(amount, R.style.Neo_Display, 22, Neo.ON_FILL);
        // maxLines, bukan singleLine: dengan singleLine angkanya tidak ikut mengecil dan terpotong
        a.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                a, 12, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        box.addView(t);
        box.addView(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
        return box;
    }

    private LinearLayout.LayoutParams cell(int startDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.setMarginStart(dp(startDp));
        return lp;
    }

    private void buildMoves(String title, List<Analytics.Move> moves, int color) {
        if (moves.isEmpty()) return;
        content.addView(Ui.label(this, title));
        for (int i = 0; i < moves.size(); i++) {
            Analytics.Move m = moves.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(this, Neo.PAPER, 16));
            row.setPadding(dp(8), dp(8), dp(12), dp(8));
            row.setOnClickListener(v -> openCard(m.item.id));
            row.addView(Ui.thumb(this, m.item.photo), new LinearLayout.LayoutParams(dp(48), dp(48)));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(m.item.name, R.style.Neo_Body, 14, Neo.INK);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(name);
            info.addView(text(money(m.from) + " ke " + money(m.to) + (m.isNew ? " · baru" : ""),
                    R.style.Neo_Label, 11, Neo.MUTED));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            il.setMarginStart(dp(10));
            il.setMarginEnd(dp(8));
            row.addView(info, il);

            TextView tag = text(hidden ? "••" : (m.percent() > 0 ? "+" : "") + m.percent() + "%",
                    R.style.Neo_Mono, 11, Neo.ON_FILL);
            tag.setBackground(Neo.flat(this, hidden ? Neo.COMMON : color, 99));
            tag.setPadding(dp(8), dp(1), dp(8), dp(1));
            row.addView(tag);
            content.addView(row, wrapTop(i == 0 ? 0 : 8));
        }
    }

    // ------------------------------------------------------------ komposisi

    private void buildShares(List<Item> owned) {
        List<Analytics.Share> shares = Analytics.shares(owned);
        if (shares.isEmpty()) return;
        content.addView(Ui.label(this, "Komposisi nilai sekarang"));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(14), dp(14), dp(18), dp(18));

        DonutView donut = new DonutView(this);
        donut.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        donut.setData(shares);
        box.addView(donut, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));

        for (Analytics.Share s : shares) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(Neo.flat(this, s.color, 99));
            row.addView(dot, new LinearLayout.LayoutParams(dp(16), dp(16)));
            TextView name = text(s.name, R.style.Neo_Body, 14, Neo.INK);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            nl.setMarginStart(dp(10));
            nl.setMarginEnd(dp(8));
            row.addView(name, nl);
            row.addView(text(money(s.value) + " · " + s.percent + "%", R.style.Neo_Mono, 11, Neo.INK));
            box.addView(row, wrapTop(8));
        }
        if (owned.size() > 3) {
            TextView t = text("3 barang termahal memegang " + Analytics.concentration(owned, 3)
                    + "% dari seluruh nilai koleksi.", R.style.Neo_Label, 12, Neo.MUTED);
            box.addView(t, wrapTop(12));
        }
        content.addView(box, wrapTop(0));
    }

    // ------------------------------------------------------------ toko

    private void buildStores(List<Sales.Store> stores) {
        if (stores.isEmpty()) return;
        content.addView(Ui.label(this, "Belanja per toko"));
        long max = Math.max(1, stores.get(0).spend);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(14), dp(10), dp(18), dp(18));
        for (int i = 0; i < Math.min(8, stores.size()); i++) {
            Sales.Store s = stores.get(i);
            LinearLayout row = new LinearLayout(this);
            TextView name = text(s.name + " · " + s.count + " barang", R.style.Neo_Body, 13, Neo.INK);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(text(money(s.spend), R.style.Neo_Mono, 11, Neo.INK));
            box.addView(row, wrapTop(8));
            LinearLayout track = new LinearLayout(this);
            View bar = new View(this);
            bar.setBackground(Neo.flat(this, Neo.PRIMARY, 6));
            int pct = (int) Math.max(3, s.spend * 100 / max);
            track.addView(bar, new LinearLayout.LayoutParams(0, dp(10), pct));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, dp(10), 100 - pct));
            box.addView(track, wrapTop(3));
        }
        content.addView(box, wrapTop(0));
    }

    // ------------------------------------------------------------ tahunan

    private void buildYears(List<Analytics.Year> years) {
        if (years.isEmpty()) return;
        content.addView(Ui.label(this, "Ringkasan per tahun beli"));
        for (int i = 0; i < years.size(); i++) {
            Analytics.Year y = years.get(i);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
            box.setPadding(dp(14), dp(12), dp(18), dp(18));
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(String.valueOf(y.year), R.style.Neo_Display, 30, Neo.INK),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            top.addView(text(y.count + " BARANG", R.style.Neo_Mono, 11, Neo.INK));
            box.addView(top);
            String lines = "Belanja " + money(y.spend) + "\nNilai sekarang yang masih dimiliki " + money(y.keptValue);
            if (y.soldCount > 0) {
                lines += "\n" + y.soldCount + " barang dijual";
                if (y.proceeds > 0) {
                    lines += ", hasil " + money(y.proceeds)
                            + (hidden ? "" : " (" + (y.profit >= 0 ? "untung " : "rugi ")
                            + Fmt.rp(Math.abs(y.profit)) + ")");
                }
            }
            box.addView(text(lines, R.style.Neo_Body, 14, Neo.INK));
            Item p = y.priciest;
            if (p != null) {
                TextView priciest = text("Pembelian termahal: " + p.name + " (" + money(p.price) + ")",
                        R.style.Neo_Label, 12, Neo.MUTED);
                priciest.setOnClickListener(v -> openCard(p.id));
                box.addView(priciest, wrapTop(6));
            }
            box.addView(Ui.button(this, "Rangkuman " + y.year, 0, v -> showRecap(y.year)),
                    Ui.fullWidth(this, 52, 12));
            content.addView(box, wrapTop(i == 0 ? 0 : 10));
        }
    }

    /** Pratinjau gambar rangkuman setahun, lalu bagikan. Mengikuti saringan koleksi dan tombol mata. */
    private void showRecap(int year) {
        Recap recap = Recap.of(Repo.get(this).items(collectionId, null, null), year);
        Bitmap picture = RecapCard.build(this, recap, hidden);
        NeoSheet s = new NeoSheet(this, "Rangkuman " + year);
        ImageView preview = new ImageView(this);
        preview.setImageBitmap(picture);
        preview.setAdjustViewBounds(true);
        preview.setContentDescription("Pratinjau rangkuman " + year + ": " + recap.bought + " barang baru");
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380));
        pl.topMargin = dp(10);
        s.body().addView(preview, pl);
        s.addButton("Bagikan gambar", 0, () -> CardShare.sharePng(this, picture, "rangkuman_" + year + ".png",
                "Rangkuman koleksiku " + year, "Bagikan rangkuman"));
        s.show();
    }

    // ------------------------------------------------------------ bantuan

    private void openCard(long itemId) {
        startActivity(new Intent(this, CardActivity.class).putExtra("id", itemId));
    }

    private String money(long amount) {
        return hidden ? "Rp ••••" : Fmt.rp(amount);
    }

    private String signed(long amount) {
        if (hidden) return "Rp ••••";
        return (amount > 0 ? "+" : amount < 0 ? "-" : "") + Fmt.rp(Math.abs(amount));
    }

    private TextView text(String value, int style, int sizeSp, int color) {
        TextView t = new TextView(this, null, 0, style);
        t.setText(value);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    private TextView note(String value) {
        return text(value, R.style.Neo_Body, 13, Neo.INK);
    }
}
