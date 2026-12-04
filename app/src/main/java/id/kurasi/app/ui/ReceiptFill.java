package id.kurasi.app.ui;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import id.kurasi.app.R;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.ReceiptReader;
import id.kurasi.app.util.Vision;

/** Baca foto nota, tampilkan yang terbaca, lalu isikan bagian yang dipilih pengguna. */
final class ReceiptFill {
    private ReceiptFill() {}

    interface Apply {
        /** [r] hasil baca; tiga tanda berikutnya: bagian yang dipilih untuk dipakai. */
        void apply(ReceiptReader.Result r, boolean total, boolean date, boolean store);
    }

    /** Nota yang sedang dibaca; ketukan kedua diabaikan sampai hasilnya keluar. */
    private static boolean reading;

    static void read(Activity a, String path, Apply apply) {
        if (reading) return;
        reading = true;
        toast(a, "Membaca nota…");
        Vision.readReceipt(a, path, msg -> toast(a, msg), new Vision.Done<ReceiptReader.Result>() {
            @Override
            public void ok(ReceiptReader.Result r) {
                reading = false;
                if (!a.isFinishing() && !a.isDestroyed()) show(a, r, apply);
            }

            @Override
            public void fail(String message) {
                reading = false;
                toast(a, message);
            }
        });
    }

    private static void show(Activity a, ReceiptReader.Result r, Apply apply) {
        NeoSheet s = new NeoSheet(a, "Isi dari nota");
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setText("Ini yang terbaca dari nota. Periksa dulu, lalu pilih yang mau dipakai.");
        info.setTextSize(14);
        s.body().addView(info);
        boolean hidden = Prefs.hideValue(a);
        boolean[] use = {r.total > 0, r.date > 0, !r.store.isEmpty()};
        String[] labels = {"Total belanja", "Tanggal beli", "Nama toko"};
        String[] values = {r.total > 0 ? (hidden ? "Rp ••••" : Fmt.rp(r.total)) : "",
                r.date > 0 ? Fmt.date(r.date) : "", r.store};
        for (int i = 0; i < 3; i++) {
            final int index = i;
            boolean found = !values[i].isEmpty();
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Neo.dp(a, 14), Neo.dp(a, 10), Neo.dp(a, 14), Neo.dp(a, 12));
            TextView label = new TextView(a, null, 0, R.style.Neo_Label);
            TextView value = new TextView(a, null, 0, R.style.Neo_Body);
            value.setText(found ? values[i] : "Tidak terbaca");
            row.addView(label);
            row.addView(value);
            Runnable paint = () -> {
                label.setText((labels[index] + (use[index] ? " · dipakai" : found ? " · tidak dipakai" : ""))
                        .toUpperCase(java.util.Locale.ROOT));
                row.setBackground(Neo.flat(a, use[index] ? Neo.MINT : Neo.PAPER, 14));
                int text = use[index] ? Neo.ON_FILL : Neo.INK;
                value.setTextColor(text);
                label.setTextColor(use[index] ? Neo.MUTED_ON_FILL : Neo.MUTED);
                row.setAlpha(found ? 1f : 0.55f);
            };
            paint.run();
            if (found) {
                row.setClickable(true);
                row.setFocusable(true);
                row.setOnClickListener(v -> {
                    use[index] = !use[index];
                    paint.run();
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Neo.dp(a, 10);
            s.body().addView(row, lp);
        }
        TextView tip = new TextView(a, null, 0, R.style.Neo_Label);
        tip.setText("KETUK BARIS UNTUK MEMAKAI ATAU MELEWATINYA");
        tip.setPadding(0, Neo.dp(a, 8), 0, 0);
        s.body().addView(tip);
        s.addButton("Pakai yang dipilih", 0, () -> apply.apply(r, use[0], use[1], use[2]));
        s.addButton("Batal", 1, null);
        s.show();
    }

    private static void toast(Activity a, String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }
}
