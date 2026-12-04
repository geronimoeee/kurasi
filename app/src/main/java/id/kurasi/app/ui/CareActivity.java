package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.CareDue;
import id.kurasi.app.util.Neo;

/** Semua jadwal perawatan, yang paling dekat jatuh temponya di atas. */
public class CareActivity extends ScrollScreenActivity {
    @Override
    protected String screenTitle() {
        return "Perawatan";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Care> tasks = CareDue.byDue(repo.allCare());
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        if (tasks.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada jadwal perawatan. Buka kartu barang, lalu pilih Perawatan untuk membuat jadwal "
                    + "seperti Siram tiap 3 hari atau Ganti silica gel tiap bulan.");
            none.setTextSize(14);
            content.addView(none, wrapTop(16));
            return;
        }
        int due = 0;
        for (Care t : tasks) if (CareDue.isDue(t, now, tz)) due++;
        TextView summary = new TextView(this, null, 0, R.style.Neo_Label);
        summary.setText((due > 0 ? due + " jadwal sudah waktunya · " : "Semua terawat · ") + tasks.size() + " jadwal");
        content.addView(summary, wrapTop(16));

        for (Care t : tasks) {
            int left = CareDue.daysLeft(CareDue.dueAt(t), now, tz);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBaselineAligned(false);
            row.setBackground(Neo.flat(this, left <= 0 ? Neo.ORANGE : Neo.PAPER, 16));
            row.setPadding(dp(8), dp(8), dp(10), dp(8));
            row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", t.itemId)));
            row.addView(Ui.thumb(this, t.itemPhoto), new LinearLayout.LayoutParams(dp(52), dp(52)));
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this, null, 0, R.style.Neo_Body);
            name.setText(t.name + " · " + t.itemName);
            name.setTextSize(14);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (left <= 0) name.setTextColor(Neo.ON_FILL);
            info.addView(name);
            TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
            meta.setText((CareDue.when(left) + " · " + CareDue.every(t.everyDays)).toUpperCase(Locale.ROOT));
            meta.setTextSize(10);
            if (left <= 0) meta.setTextColor(Neo.MUTED_ON_FILL);
            info.addView(meta);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            il.setMarginStart(dp(10));
            il.setMarginEnd(dp(8));
            row.addView(info, il);
            TextView done = Ui.chip(this, "Sudah", false, v -> {
                if (CareDue.doneToday(t, System.currentTimeMillis(), tz)) {
                    toast(t.name + " " + t.itemName + " sudah dicatat hari ini");
                    return;
                }
                long before = t.lastDone;
                long logId = repo.markCared(t.id, System.currentTimeMillis(), "");
                CareSheet.cared(this, t.id);
                Undo.offer(t.name + " " + t.itemName + " dicatat", () -> {
                    Repo.get(getApplicationContext()).unmarkCared(t.id, before, logId);
                    id.kurasi.app.widget.CareWidget.refresh(getApplicationContext());
                });
                rebuild();
                Undo.show(this);
            });
            done.setContentDescription("Tandai " + t.name + " " + t.itemName + " sudah dilakukan");
            row.addView(done);
            content.addView(row, wrapTop(10));
        }
    }
}
