package id.kurasi.app.ui;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Timeline;

/** Sheet linimasa satu barang. Mengikuti tombol mata untuk angka rupiah. */
final class TimelineSheet {
    private TimelineSheet() {}

    static void show(Activity a, Item item) {
        Repo repo = Repo.get(a);
        List<Timeline.Event> events = Timeline.of(item, repo.values(item.id), repo.loanHistory(item.id),
                System.currentTimeMillis());
        NeoSheet s = new NeoSheet(a, "Linimasa");
        if (events.isEmpty()) {
            TextView t = new TextView(a, null, 0, R.style.Neo_Body);
            t.setText("Belum ada yang bisa ditampilkan. Barang wishlist belum punya riwayat.");
            t.setTextSize(14);
            s.body().addView(t);
        }
        boolean hidden = Prefs.hideValue(a);
        for (int i = 0; i < events.size(); i++) {
            s.body().addView(row(a, events.get(i), i == events.size() - 1, hidden));
        }
        s.show();
    }

    private static View row(Activity a, Timeline.Event e, boolean last, boolean hidden) {
        String money = e.amount <= 0 ? "" : hidden ? "Rp ••••" : Fmt.rp(e.amount);
        String title;
        int color;
        switch (e.kind) {
            case ACQUIRED:
                title = "Dibeli" + (money.isEmpty() ? "" : " " + money);
                color = Neo.LAVENDER;
                break;
            case VALUE:
                title = "Nilai dicatat " + money;
                color = Neo.SKY;
                break;
            case LOAN:
                title = "Dipinjam " + e.who;
                color = Neo.ORANGE;
                break;
            case RETURN:
                title = "Kembali dari " + e.who;
                color = Neo.MINT;
                break;
            case WARRANTY:
                title = "Garansi berakhir";
                color = Neo.COMMON;
                break;
            case TRADE:
                title = "Ditukar dengan " + e.who;
                color = Neo.CYAN;
                break;
            default:
                title = "Dijual" + (money.isEmpty() ? "" : " " + money);
                color = Neo.PINK;
        }
        LinearLayout row = new LinearLayout(a);
        // titik dan garis di kiri menyambung jadi satu jalur
        LinearLayout rail = new LinearLayout(a);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        View dot = new View(a);
        dot.setBackground(Neo.flat(a, color, 99));
        rail.addView(dot, new LinearLayout.LayoutParams(Neo.dp(a, 18), Neo.dp(a, 18)));
        if (!last) {
            View line = new View(a);
            line.setBackgroundColor(Neo.INK);
            rail.addView(line, new LinearLayout.LayoutParams(Neo.dp(a, 2), 0, 1));
        }
        row.addView(rail, new LinearLayout.LayoutParams(Neo.dp(a, 24), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout text = new LinearLayout(a);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(Neo.dp(a, 10), 0, 0, Neo.dp(a, 16));
        TextView head = new TextView(a, null, 0, R.style.Neo_Body);
        head.setText(title);
        head.setTextSize(14);
        text.addView(head);
        TextView when = new TextView(a, null, 0, R.style.Neo_Label);
        when.setText(Fmt.date(e.at).toUpperCase(Locale.ROOT));
        text.addView(when);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = last ? 0 : 0;
        row.setLayoutParams(lp);
        if (e.kind == Timeline.Kind.ACQUIRED) row.setContentDescription(title + ", " + Fmt.date(e.at));
        return row;
    }
}
