package id.kurasi.app.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Warranty;

/** Semua garansi di satu tempat, yang paling cepat habis di atas. */
public class WarrantyActivity extends ScrollScreenActivity {

    @Override
    protected String screenTitle() {
        return "Garansi";
    }

    @Override
    protected void build() {
        long now = System.currentTimeMillis();
        Warranty.Groups g = Warranty.group(Repo.get(this).items(0, Models.S_OWNED, null), now);
        if (g.soon.isEmpty() && g.active.isEmpty() && g.expired.isEmpty()) {
            TextView e = new TextView(this, null, 0, R.style.Neo_Body);
            e.setText("Belum ada garansi dicatat. Buka sebuah kartu, pilih Nilai, nota, dan garansi, lalu atur "
                    + "tanggal garansinya.");
            e.setTextSize(14);
            content.addView(e, wrapTop(18));
            return;
        }
        section("Segera habis", g.soon, Neo.ORANGE, now);
        section("Masih berlaku", g.active, Neo.MINT, now);
        section("Sudah habis", g.expired, Neo.COMMON, now);
    }

    private void section(String title, List<Item> items, int color, long now) {
        if (items.isEmpty()) return;
        content.addView(Ui.label(this, title + " · " + items.size()));
        for (int i = 0; i < items.size(); i++) {
            content.addView(row(items.get(i), color, now), wrapTop(i == 0 ? 0 : 12));
        }
    }

    private View row(Item it, int color, long now) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(10), dp(10), dp(14), dp(14));
        box.setOnClickListener(v ->
                startActivity(new Intent(this, ValueActivity.class).putExtra("id", it.id)));
        box.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Display);
        name.setText(it.name.toUpperCase(Locale.ROOT));
        name.setTextSize(20);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        TextView until = new TextView(this, null, 0, R.style.Neo_Label);
        until.setText(("Sampai " + Fmt.date(it.warrantyUntil)
                + (it.store.isEmpty() ? "" : " · " + it.store)).toUpperCase(Locale.ROOT));
        info.addView(until);
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setTextSize(10);
        tag.setText(it.warrantyUntil > now ? "SISA " + Warranty.daysLeft(it.warrantyUntil, now) + " HARI" : "HABIS");
        tag.setBackground(Neo.flat(this, color, 99));
        tag.setTextColor(Neo.ON_FILL);
        tag.setPadding(dp(8), dp(1), dp(8), dp(1));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(6);
        info.addView(tag, tl);

        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(12));
        box.addView(info, il);
        return box;
    }
}
