package id.kurasi.app.ui;

import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Stat;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.ui.view.SpendChartView;
import id.kurasi.app.util.CalendarEvents;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

/** Belanja dan hasil jual per tahun: grafik bulanan, ringkasan, dan pembagian per koleksi. */
public class SpendingActivity extends ScrollScreenActivity {
    private int year = Calendar.getInstance().get(Calendar.YEAR);
    /** Bulan yang dipilih di grafik, -1 = setahun penuh. */
    private int month = -1;

    @Override
    protected String screenTitle() {
        return "Belanja per tahun";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        boolean hidden = Prefs.hideValue(this);
        int thisYear = Calendar.getInstance().get(Calendar.YEAR);
        int first = Math.min(repo.firstMoneyYear(), thisYear);

        TextView title = new TextView(this, null, 0, R.style.Neo_Display);
        title.setText(String.valueOf(year));
        title.setTextSize(30);
        content.addView(title, wrapTop(14));
        FlowLayout nav = new FlowLayout(this);
        if (year > first) nav.addView(Ui.chip(this, "Tahun lalu", false, v -> moveYear(-1)));
        if (year != thisYear) nav.addView(Ui.chip(this, "Tahun ini", false, v -> moveYear(thisYear - year)));
        if (year < thisYear) nav.addView(Ui.chip(this, "Tahun depan", false, v -> moveYear(1)));
        if (nav.getChildCount() > 0) content.addView(nav, wrapTop(6));

        long[][] money = repo.yearMoney(year);
        long spend = 0, sold = 0;
        int busiest = -1;
        for (int i = 0; i < 12; i++) {
            spend += money[0][i];
            sold += money[1][i];
            if (money[0][i] > 0 && (busiest < 0 || money[0][i] > money[0][busiest])) busiest = i;
        }

        // ringkasan setahun atau bulan yang dipilih
        long showSpend = month < 0 ? spend : money[0][month];
        long showSold = month < 0 ? sold : money[1][month];
        TimeZone tz = TimeZone.getDefault();
        String period = month < 0 ? "Setahun" : Fmt.monthYear(CalendarEvents.monthStart(year, month, tz));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Neo.flat(this, Neo.PAPER, 18));
        box.setPadding(dp(14), dp(12), dp(14), dp(14));
        TextView head = new TextView(this, null, 0, R.style.Neo_Label);
        head.setText(period.toUpperCase(Locale.ROOT));
        box.addView(head);
        box.addView(line("Belanja", hidden ? "Rp ••••" : Fmt.rp(showSpend), SpendChartView.SPEND));
        box.addView(line("Hasil jual", hidden ? "Rp ••••" : Fmt.rp(showSold), SpendChartView.SOLD));
        long net = showSold - showSpend;
        TextView diff = new TextView(this, null, 0, R.style.Neo_Label);
        diff.setText(hidden ? "SELISIH ••••" : (net >= 0 ? "Hasil jual lebih besar " + Fmt.rpJt(net)
                : "Belanja lebih besar " + Fmt.rpJt(-net)).toUpperCase(Locale.ROOT));
        diff.setPadding(0, dp(6), 0, 0);
        box.addView(diff);
        content.addView(box, wrapTop(14));

        SpendChartView chart = new SpendChartView(this);
        chart.setData(money[0], money[1], month, m -> {
            month = m;
            rebuild();
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170));
        cl.topMargin = dp(16);
        content.addView(chart, cl);
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setText(month < 0 ? "KETUK SATU BULAN UNTUK MELIHAT ANGKANYA" : "KETUK BULAN YANG SAMA UNTUK KEMBALI KE SETAHUN");
        hint.setTextSize(10);
        content.addView(hint, wrapTop(6));

        if (spend == 0 && sold == 0) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada barang yang dibeli atau dijual di tahun ini. Isi tanggal beli dan harga jual "
                    + "supaya angkanya muncul di sini.");
            none.setTextSize(14);
            content.addView(none, wrapTop(12));
            return;
        }
        if (busiest >= 0 && month < 0) {
            TextView most = new TextView(this, null, 0, R.style.Neo_Body);
            most.setText("Bulan paling banyak belanja: " + Fmt.monthYear(CalendarEvents.monthStart(year, busiest, tz))
                    + (hidden ? "" : ", " + Fmt.rp(money[0][busiest])) + ".");
            most.setTextSize(14);
            content.addView(most, wrapTop(12));
        }

        List<Stat> stats = repo.yearSpendByCollection(year);
        if (!stats.isEmpty()) {
            content.addView(Ui.label(this, "Belanja per koleksi"));
            long max = 1;
            for (Stat s : stats) max = Math.max(max, s.amount);
            for (Stat s : stats) content.addView(collectionRow(s, max, hidden), wrapTop(8));
        }
    }

    private LinearLayout line(String label, String amount, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);
        android.view.View dot = new android.view.View(this);
        dot.setBackground(Neo.flat(this, color, 99));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(12), dp(12));
        dl.setMarginEnd(dp(8));
        row.addView(dot, dl);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(label);
        name.setTextSize(15);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView value = new TextView(this, null, 0, R.style.Neo_Display);
        value.setText(amount);
        value.setTextSize(20);
        row.addView(value);
        return row;
    }

    private LinearLayout collectionRow(Stat s, long max, boolean hidden) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(s.label + " · " + s.count + " barang");
        name.setTextSize(14);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView val = new TextView(this, null, 0, R.style.Neo_Mono);
        val.setText(hidden ? "••••" : Fmt.jt(s.amount).toUpperCase(Locale.ROOT));
        top.addView(val);
        row.addView(top);
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Neo.flat(this, Neo.BG, 8));
        track.setPadding(dp(2), dp(2), dp(2), dp(2));
        int pct = (int) Math.max(3, s.amount * 100 / max);
        android.view.View bar = new android.view.View(this);
        bar.setBackground(Neo.flat(this, s.color, 6));
        track.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct));
        track.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT,
                100 - pct));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16));
        tl.topMargin = dp(4);
        row.addView(track, tl);
        return row;
    }

    private void moveYear(int delta) {
        year += delta;
        month = -1;
        rebuild();
    }
}
