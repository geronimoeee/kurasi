package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Usage;

/** Barang yang dicatat pemakaiannya: yang lama tidak disentuh, yang paling sering, dan biaya per pakainya. */
public class UsageActivity extends ScrollScreenActivity {
    private static final String[] SORTS = {"Lama tidak dipakai", "Paling sering", "Termurah per pakai"};
    private int sort;

    @Override
    protected String screenTitle() {
        return "Pemakaian";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        Map<Long, long[]> usage = repo.usageSummary();
        List<Item> owned = repo.items(0, Models.S_OWNED, null);
        List<Item> tracked = new ArrayList<>();
        for (Item it : owned) if (usage.containsKey(it.id)) tracked.add(it);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();

        if (tracked.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada pemakaian yang dicatat. Buka kartu barang lalu ketuk Dipakai hari ini setiap kali "
                    + "kamu memakainya. Dari situ terlihat barang yang jarang disentuh dan biaya per pakainya.");
            none.setTextSize(14);
            content.addView(none, wrapTop(16));
            return;
        }

        int idle30 = 0;
        for (Item it : tracked) if (Usage.idleDays(usage.get(it.id)[1], now, tz) >= 30) idle30++;
        TextView sum = new TextView(this, null, 0, R.style.Neo_Label);
        sum.setText((tracked.size() + " barang dicatat · " + idle30 + " tidak dipakai 30 hari lebih · "
                + (owned.size() - tracked.size()) + " belum pernah dicatat").toUpperCase(Locale.ROOT));
        content.addView(sum, wrapTop(16));

        FlowLayout chips = new FlowLayout(this);
        for (int i = 0; i < SORTS.length; i++) {
            int which = i;
            chips.addView(Ui.chip(this, SORTS[i], sort == i, v -> {
                sort = which;
                rebuild();
            }));
        }
        content.addView(chips, wrapTop(10));

        Collections.sort(tracked, (a, b) -> {
            long[] ua = usage.get(a.id), ub = usage.get(b.id);
            if (sort == 1) return Long.compare(ub[0], ua[0]);
            if (sort == 2) {
                long ca = Usage.costPerUse(a.price, ua[0]), cb = Usage.costPerUse(b.price, ub[0]);
                // barang tanpa harga beli ditaruh paling bawah
                if ((ca == 0) != (cb == 0)) return ca == 0 ? 1 : -1;
                return Long.compare(ca, cb);
            }
            return Long.compare(ua[1], ub[1]);
        });
        boolean hidden = Prefs.hideValue(this);
        for (Item it : tracked) content.addView(row(it, usage.get(it.id), now, tz, hidden), wrapTop(10));
    }

    private LinearLayout row(Item it, long[] u, long now, TimeZone tz, boolean hidden) {
        int idle = Usage.idleDays(u[1], now, tz);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, idle >= 30 ? Neo.LAVENDER : Neo.PAPER, 14));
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
        long per = Usage.costPerUse(it.price, u[0]);
        meta.setText((u[0] + " kali · " + Usage.idleText(idle)
                + (per > 0 ? " · " + (hidden ? "Rp ••••" : Fmt.jt(per)) + "/pakai" : "")).toUpperCase(Locale.ROOT));
        meta.setTextSize(10);
        if (idle >= 30) {
            n.setTextColor(Neo.ON_FILL);
            meta.setTextColor(Neo.MUTED_ON_FILL);
        }
        info.addView(n);
        info.addView(meta);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(10));
        row.addView(info, il);
        if (!Usage.usedToday(u[1], now, tz)) {
            TextView use = Ui.chip(this, "Pakai", false, v -> {
                long id = Repo.get(this).markUsed(it.id, System.currentTimeMillis());
                Undo.offer(it.name + " dicatat dipakai", () -> Repo.get(getApplicationContext()).deleteUsage(id));
                rebuild();
                Undo.show(this);
            });
            use.setContentDescription("Catat " + it.name + " dipakai hari ini");
            row.addView(use);
        }
        row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
        return row;
    }
}
