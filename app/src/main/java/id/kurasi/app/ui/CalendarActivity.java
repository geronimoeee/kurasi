package id.kurasi.app.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.CalendarEvents;
import id.kurasi.app.util.CalendarEvents.Event;
import id.kurasi.app.util.CalendarEvents.Kind;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;

/** Kalender koleksi: pembelian, penjualan, tempo pinjam, garansi habis, dan jadwal rawat dalam satu bulan. */
public class CalendarActivity extends ScrollScreenActivity {
    private static final String[] DAYS = {"SEN", "SEL", "RAB", "KAM", "JUM", "SAB", "MIN"};
    private int year = -1, month0;
    /** Tanggal yang dipilih, 0 = tampilkan semua kejadian sebulan. */
    private int selected;

    @Override
    protected String screenTitle() {
        return "Kalender";
    }

    static int color(Kind k) {
        switch (k) {
            case BUY: return Neo.MINT;
            case SELL: return Neo.PINK;
            case TRADE: return Neo.CYAN;
            case LOAN_DUE: return Neo.ORANGE;
            case WARRANTY: return Neo.SKY;
            case EXPIRY: return Neo.ACCENT;
            // hijau toska, beda dari jingga tempo pinjam milik sendiri
            case BORROW_DUE: return 0xFF5FB7B0;
            // merah muda tua dan biru periwinkle, beda dari warna kejadian lain
            case PAY_DUE: return 0xFFD9779B;
            case ARRIVE: return 0xFF8FA3E0;
            default: return Neo.LAVENDER;
        }
    }

    @Override
    protected void build() {
        TimeZone tz = TimeZone.getDefault();
        Calendar today = Calendar.getInstance(tz);
        if (year < 0) {
            year = today.get(Calendar.YEAR);
            month0 = today.get(Calendar.MONTH);
            // awalnya seluruh bulan; hari ini cukup ditandai garis
            selected = 0;
        }
        Repo repo = Repo.get(this);
        List<Event> events = CalendarEvents.forMonth(year, month0, repo.items(0, null, null), repo.activeLoans(),
                repo.allCare(), repo.borrowed(true), tz);

        // nama bulan di barisnya sendiri, tombol pindah bulan di bawahnya, supaya tidak terpotong di layar sempit
        TextView title = new TextView(this, null, 0, R.style.Neo_Display);
        title.setText(Fmt.monthYear(CalendarEvents.monthStart(year, month0, tz)).toUpperCase(Locale.ROOT));
        title.setTextSize(30);
        content.addView(title, wrapTop(14));
        boolean current = today.get(Calendar.YEAR) == year && today.get(Calendar.MONTH) == month0;
        id.kurasi.app.ui.view.FlowLayout nav = new id.kurasi.app.ui.view.FlowLayout(this);
        nav.addView(Ui.chip(this, "Bulan lalu", false, v -> move(-1)));
        if (!current) {
            nav.addView(Ui.chip(this, "Bulan ini", false, v -> {
                year = today.get(Calendar.YEAR);
                month0 = today.get(Calendar.MONTH);
                selected = 0;
                rebuild();
            }));
        }
        nav.addView(Ui.chip(this, "Bulan depan", false, v -> move(1)));
        content.addView(nav, wrapTop(6));

        // nama hari
        LinearLayout head = new LinearLayout(this);
        for (String d : DAYS) {
            TextView t = new TextView(this, null, 0, R.style.Neo_Label);
            t.setText(d);
            t.setTextSize(10);
            t.setGravity(Gravity.CENTER);
            head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        content.addView(head, wrapTop(12));

        // kisi tanggal, Senin di kiri
        Calendar first = Calendar.getInstance(tz);
        first.setTimeInMillis(CalendarEvents.monthStart(year, month0, tz));
        int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int days = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        boolean thisMonth = today.get(Calendar.YEAR) == year && today.get(Calendar.MONTH) == month0;
        int todayDay = thisMonth ? today.get(Calendar.DAY_OF_MONTH) : -1;
        List<Set<Kind>> kinds = new ArrayList<>();
        for (int d = 0; d <= days; d++) kinds.add(new LinkedHashSet<>());
        for (Event e : events) kinds.get(CalendarEvents.dayOfMonth(e.at, tz)).add(e.kind);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        int cells = ((offset + days + 6) / 7) * 7;
        LinearLayout week = null;
        for (int i = 0; i < cells; i++) {
            if (i % 7 == 0) {
                week = new LinearLayout(this);
                grid.addView(week);
            }
            int day = i - offset + 1;
            TextView cell = new TextView(this, null, 0, R.style.Neo_Body);
            cell.setGravity(Gravity.CENTER);
            cell.setTextSize(14);
            if (day >= 1 && day <= days) {
                cell.setText(dayText(day, kinds.get(day), day == selected));
                if (day == selected) cell.setBackground(Neo.flat(this, Neo.ACCENT, 12));
                else if (day == todayDay) cell.setBackground(Neo.card(this, Neo.PAPER, 12, 2));
                if (day == selected) cell.setTextColor(Neo.ON_FILL);
                cell.setContentDescription(day + " " + Fmt.monthYear(first.getTimeInMillis())
                        + (kinds.get(day).isEmpty() ? "" : ", ada " + kinds.get(day).size() + " jenis kejadian"));
                cell.setOnClickListener(v -> {
                    selected = selected == day ? 0 : day;
                    rebuild();
                });
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, dp(52), 1);
            cl.setMargins(dp(2), dp(2), dp(2), dp(2));
            week.addView(cell, cl);
        }
        content.addView(grid, wrapTop(4));

        // keterangan warna
        id.kurasi.app.ui.view.FlowLayout legend = new id.kurasi.app.ui.view.FlowLayout(this);
        for (Kind k : Kind.values()) {
            TextView t = new TextView(this, null, 0, R.style.Neo_Label);
            SpannableStringBuilder b = new SpannableStringBuilder("● " + CalendarEvents.label(k).toUpperCase(Locale.ROOT));
            b.setSpan(new ForegroundColorSpan(color(k)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setText(b);
            t.setTextSize(10);
            t.setPadding(0, 0, dp(12), dp(4));
            legend.addView(t);
        }
        content.addView(legend, wrapTop(10));

        // daftar kejadian
        List<Event> shown = new ArrayList<>();
        for (Event e : events) if (selected == 0 || CalendarEvents.dayOfMonth(e.at, tz) == selected) shown.add(e);
        content.addView(Ui.label(this, selected == 0 ? "Sebulan · " + shown.size() + " kejadian"
                : selected + " " + Fmt.monthYear(first.getTimeInMillis()) + " · " + shown.size() + " kejadian"));
        if (shown.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText(selected == 0 ? "Tidak ada kejadian bulan ini." : "Tidak ada kejadian di tanggal ini. "
                    + "Ketuk tanggal yang sama lagi untuk melihat sebulan penuh.");
            none.setTextSize(14);
            content.addView(none);
        }
        for (int i = 0; i < Math.min(60, shown.size()); i++) content.addView(eventRow(shown.get(i)), wrapTop(i == 0 ? 0 : 8));
    }

    private CharSequence dayText(int day, Set<Kind> kinds, boolean selectedDay) {
        SpannableStringBuilder b = new SpannableStringBuilder(String.valueOf(day));
        b.setSpan(new StyleSpan(Typeface.BOLD), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (kinds.isEmpty()) return b;
        b.append('\n');
        int shown = 0;
        for (Kind k : kinds) {
            if (shown++ == 3) break;
            int start = b.length();
            b.append('●');
            b.setSpan(new ForegroundColorSpan(selectedDay ? Neo.ON_FILL : color(k)), start, start + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new RelativeSizeSpan(0.7f), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return b;
    }

    private LinearLayout eventRow(Event e) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, Neo.PAPER, 14));
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setText(CalendarEvents.label(e.kind).toUpperCase(Locale.ROOT));
        tag.setTextSize(10);
        tag.setTextColor(Neo.ON_FILL);
        tag.setBackground(Neo.flat(this, color(e.kind), 99));
        tag.setPadding(dp(8), dp(1), dp(8), dp(1));
        row.addView(tag);
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this, null, 0, R.style.Neo_Body);
        n.setText(e.title);
        n.setTextSize(14);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView when = new TextView(this, null, 0, R.style.Neo_Label);
        when.setText(Fmt.date(e.at).toUpperCase(Locale.ROOT));
        when.setTextSize(10);
        info.addView(n);
        info.addView(when);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(10));
        row.addView(info, il);
        if (e.itemId > 0) {
            row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", e.itemId)));
        } else if (e.kind == Kind.BORROW_DUE) {
            row.setOnClickListener(v -> startActivity(new Intent(this, BorrowedActivity.class)));
        }
        return row;
    }

    private void move(int delta) {
        month0 += delta;
        if (month0 < 0) {
            month0 = 11;
            year--;
        } else if (month0 > 11) {
            month0 = 0;
            year++;
        }
        selected = 0;
        rebuild();
    }
}
