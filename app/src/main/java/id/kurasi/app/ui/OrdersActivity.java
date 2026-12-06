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
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.PreOrder;
import id.kurasi.app.util.Prefs;

/** Barang pre-order yang belum datang: sisa bayar, tenggat pelunasan, dan perkiraan tiba. */
public class OrdersActivity extends ScrollScreenActivity {
    @Override
    protected String screenTitle() {
        return "Pesanan";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Item> orders = repo.onOrder();
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        boolean hidden = Prefs.hideValue(this);

        long left = 0;
        for (Item it : orders) left += PreOrder.remaining(it.price, it.deposit);
        TextView summary = new TextView(this, null, 0, R.style.Neo_Label);
        summary.setText(orders.isEmpty() ? "TIDAK ADA PESANAN YANG DITUNGGU"
                : (orders.size() + " pesanan belum datang" + (left > 0 ? " · sisa bayar "
                + (hidden ? "Rp ••••" : Fmt.rpJt(left)) : " · semua lunas")).toUpperCase(Locale.ROOT));
        content.addView(summary, wrapTop(16));

        if (orders.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Barang pre-order dicatat seperti barang biasa, lalu pilih Masih dipesan di formnya. "
                    + "Kamu diingatkan sebelum tenggat pelunasan dan saat perkiraan tibanya lewat.");
            none.setTextSize(14);
            content.addView(none, wrapTop(10));
        }
        for (Item it : orders) content.addView(row(it, now, tz, hidden), wrapTop(10));

        content.addView(Ui.button(this, "Catat pesanan baru", 0, v -> startActivity(
                new Intent(this, ItemFormActivity.class).putExtra(ItemFormActivity.EXTRA_PREORDER, true))),
                Ui.fullWidth(this, 56, 16));
    }

    private LinearLayout row(Item it, long now, TimeZone tz, boolean hidden) {
        boolean paid = PreOrder.paid(it.price, it.deposit);
        int payLeft = it.payDue > 0 && !paid ? PreOrder.daysLeft(it.payDue, now, tz) : Integer.MAX_VALUE;
        int etaLeft = it.arriveEta > 0 ? PreOrder.daysLeft(it.arriveEta, now, tz) : Integer.MAX_VALUE;
        int color = payLeft < 0 ? Neo.ORANGE : payLeft <= PreOrder.PAY_WARN_DAYS ? Neo.ACCENT : Neo.PAPER;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, color, 16));
        row.setPadding(dp(8), dp(8), dp(10), dp(8));
        row.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(it.name);
        name.setTextSize(16);
        info.addView(name);
        StringBuilder meta = new StringBuilder();
        if (it.price > 0) {
            meta.append(paid ? "lunas" : "sisa " + (hidden ? "Rp ••••" : Fmt.jt(PreOrder.remaining(it.price, it.deposit))));
        }
        if (payLeft != Integer.MAX_VALUE) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(PreOrder.payText(payLeft));
        }
        if (etaLeft != Integer.MAX_VALUE) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(PreOrder.arriveText(etaLeft));
        }
        TextView m = new TextView(this, null, 0, R.style.Neo_Label);
        m.setText((meta.length() == 0 ? "dipesan " + Fmt.date(it.acquiredAt) : meta.toString()).toUpperCase(Locale.ROOT));
        m.setTextSize(10);
        info.addView(m);
        if (color != Neo.PAPER) {
            name.setTextColor(Neo.ON_FILL);
            m.setTextColor(Neo.MUTED_ON_FILL);
        }
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(dp(10));
        row.addView(info, il);

        TextView came = Ui.chip(this, "Datang", false, v -> {
            long deposit = it.deposit, payDue = it.payDue, eta = it.arriveEta;
            Repo.get(this).markArrived(it.id);
            Undo.offer(it.name + " ditandai sudah datang", () ->
                    Repo.get(getApplicationContext()).restoreOrder(it.id, deposit, payDue, eta));
            rebuild();
            Undo.show(this);
        });
        came.setContentDescription("Tandai " + it.name + " sudah datang");
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMarginStart(dp(8));
        row.addView(came, cl);
        row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
        return row;
    }
}
