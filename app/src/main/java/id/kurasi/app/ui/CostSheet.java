package id.kurasi.app.ui;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Cost;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Costs;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

/** Biaya perawatan dan servis satu barang: catat baru, lihat semuanya, dan hapus. */
final class CostSheet {
    private CostSheet() {}

    /** Catat biaya baru. [template] dipakai untuk saran keterangan. */
    static void add(Activity a, Item item, String template, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Catat biaya perawatan");
        LinearLayout body = s.body();

        body.addView(Ui.label(a, "Untuk apa"));
        EditText note = new EditText(a, null, 0, R.style.Neo_Input);
        note.setHint("Misalnya: servis CLA");
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setSingleLine(true);
        body.addView(note);
        FlowLayout tips = new FlowLayout(a);
        for (String tip : Costs.suggestions(template)) {
            tips.addView(Ui.chip(a, tip, false, v -> {
                note.setText(tip);
                note.setSelection(tip.length());
            }));
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = Neo.dp(a, 8);
        body.addView(tips, tl);

        body.addView(Ui.label(a, "Biaya"));
        EditText amount = new EditText(a, null, 0, R.style.Neo_Input);
        amount.setHint("Rp 0");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER);
        amount.addTextChangedListener(new MoneyWatcher(amount, null));
        body.addView(amount);

        long[] at = {System.currentTimeMillis()};
        body.addView(Ui.label(a, "Tanggal"));
        FlowLayout dates = new FlowLayout(a);
        TextView today = Ui.chip(a, "Hari ini", true, null);
        TextView pick = Ui.chip(a, "Pilih tanggal", false, null);
        today.setOnClickListener(v -> {
            at[0] = System.currentTimeMillis();
            today.setSelected(true);
            pick.setSelected(false);
            pick.setText("PILIH TANGGAL");
        });
        pick.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(at[0]);
            DatePickerDialog dialog = new DatePickerDialog(a, (dp, y, m, d) -> {
                Calendar x = Calendar.getInstance();
                x.set(y, m, d, 12, 0, 0);
                x.set(Calendar.MILLISECOND, 0);
                at[0] = x.getTimeInMillis();
                today.setSelected(false);
                pick.setSelected(true);
                pick.setText(Fmt.date(at[0]).toUpperCase(Locale.ROOT));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            // biaya yang belum dikeluarkan bukan catatan biaya
            dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
            dialog.show();
        });
        dates.addView(today);
        dates.addView(pick);
        body.addView(dates);

        body.addView(Ui.button(a, "Simpan biaya", 0, v -> {
            String text = note.getText().toString().trim();
            long rp = Fmt.parseMoney(amount.getText());
            if (text.isEmpty()) {
                note.setError("Tulis untuk apa biayanya");
                note.requestFocus();
                return;
            }
            if (rp <= 0) {
                amount.setError("Isi jumlah biayanya");
                amount.requestFocus();
                return;
            }
            Repo.get(a).addCost(item.id, at[0], rp, text);
            Toast.makeText(a, "Biaya " + Fmt.rp(rp) + " dicatat", Toast.LENGTH_SHORT).show();
            s.dismiss();
        }), Ui.fullWidth(a, 56, 14));
        s.onDismiss(after);
        s.show();
    }

    /** Semua biaya satu barang, terbaru dulu. Tahan satu baris untuk menghapusnya. */
    static void list(Activity a, Item item, String template, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Biaya perawatan");
        fill(a, s, item, template, after);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(Activity a, NeoSheet s, Item item, String template, Runnable after) {
        LinearLayout body = s.body();
        body.removeAllViews();
        boolean hidden = Prefs.hideValue(a);
        List<Cost> costs = Repo.get(a).costsOf(item.id);
        long total = Costs.total(costs);
        TextView sum = new TextView(a, null, 0, R.style.Neo_Body);
        sum.setTextSize(14);
        sum.setText(costs.isEmpty() ? "Belum ada biaya yang dicatat."
                : hidden ? costs.size() + " catatan biaya."
                : "Total " + Fmt.rp(total) + " dari " + costs.size() + " catatan. Modal barang ini jadi "
                + Fmt.rp(item.price + total) + " (harga beli " + Fmt.rp(item.price) + ").");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.bottomMargin = Neo.dp(a, 10);
        body.addView(sum, sl);
        for (Cost c : costs) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(a, Neo.PAPER, 14));
            row.setPadding(Neo.dp(a, 12), Neo.dp(a, 8), Neo.dp(a, 12), Neo.dp(a, 8));
            LinearLayout info = new LinearLayout(a);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView text = new TextView(a, null, 0, R.style.Neo_Body);
            text.setText(c.note);
            TextView meta = new TextView(a, null, 0, R.style.Neo_Label);
            meta.setText(Fmt.date(c.at).toUpperCase(Locale.ROOT));
            info.addView(text);
            info.addView(meta);
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView rp = new TextView(a, null, 0, R.style.Neo_Mono);
            rp.setText(hidden ? "Rp ••••" : Fmt.rp(c.amount));
            row.addView(rp);
            row.setContentDescription(c.note + ", " + Fmt.date(c.at) + (hidden ? "" : ", " + Fmt.rp(c.amount))
                    + ". Tahan untuk menghapus.");
            row.setOnLongClickListener(v -> {
                new NeoSheet(a, "Hapus biaya ini?")
                        .addButton("Hapus", 2, () -> {
                            Repo.get(a).deleteCost(c.id);
                            fill(a, s, item, template, after);
                        })
                        .addButton("Batal", 1, null)
                        .show();
                return true;
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.bottomMargin = Neo.dp(a, 8);
            body.addView(row, rl);
        }
        if (!costs.isEmpty()) {
            TextView hint = new TextView(a, null, 0, R.style.Neo_Label);
            hint.setText("Tahan satu catatan untuk menghapusnya.");
            body.addView(hint);
        }
        body.addView(Ui.button(a, "Catat biaya baru", 0, v -> {
            s.dismiss();
            add(a, item, template, after);
        }), Ui.fullWidth(a, 54, 14));
    }
}
