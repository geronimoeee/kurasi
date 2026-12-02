package id.kurasi.app.ui;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Borrowers;
import id.kurasi.app.util.DueDate;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;

/** Sheet untuk mencatat peminjaman atau pengembalian. */
public final class LoanSheet {
    private LoanSheet() {}

    private static final long DAY = 24L * 3600 * 1000;
    private static final int SUGGESTIONS = 4;

    private interface Save {
        void on(String borrower, long dueAt);
    }

    public static NeoSheet show(Activity a, Item item, Runnable onDone) {
        Repo repo = Repo.get(a);
        Loan active = repo.activeLoan(item.id);
        NeoSheet sheet = new NeoSheet(a, active == null ? "Pinjamkan" : "Sedang dipinjam");
        subtitle(a, sheet, item.code + " · " + item.name.toUpperCase(Locale.ROOT));

        if (active != null) {
            TextView t = new TextView(a, null, 0, R.style.Neo_Body);
            t.setText(active.borrower + " meminjam sejak " + Fmt.date(active.loanedAt)
                    + ".\nJatuh tempo " + Fmt.date(active.dueAt)
                    + (active.dueAt < System.currentTimeMillis() ? " (terlambat)" : "") + ".");
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Neo.dp(a, 12);
            sheet.body().addView(t, tl);
            sheet.addButton("Tandai sudah kembali", 0, () -> {
                repo.returnLoan(active.id);
                if (onDone != null) onDone.run();
            });
            active.itemName = item.name;
            active.itemCode = item.code;
            sheet.addButton("Bukti pinjam (QR)", 1, () -> ReceiptSheet.show(a, Collections.singletonList(active)));
            sheet.show();
            return sheet;
        }

        form(a, sheet, (borrower, due) -> {
            repo.startLoan(item.id, borrower, due);
            if (onDone != null) onDone.run();
        });
        sheet.show();
        return sheet;
    }

    /** Satu peminjam untuk beberapa barang sekaligus. [onDone] menerima jumlah yang tercatat. */
    static void showMany(Activity a, List<Long> ids, java.util.function.Consumer<Integer> onDone) {
        NeoSheet sheet = new NeoSheet(a, "Pinjamkan");
        subtitle(a, sheet, ids.size() + " BARANG TERPILIH");
        form(a, sheet, (borrower, due) -> onDone.accept(Repo.get(a).startLoans(ids, borrower, due)));
        sheet.show();
    }

    private static void subtitle(Activity a, NeoSheet sheet, String text) {
        TextView info = new TextView(a, null, 0, R.style.Neo_Mono);
        info.setText(text);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        il.topMargin = Neo.dp(a, 6);
        sheet.body().addView(info, il);
    }

    /** Isian peminjam dan tempo, diakhiri tombol simpan. */
    private static void form(Activity a, NeoSheet sheet, Save save) {
        LinearLayout body = sheet.body();
        body.addView(Ui.label(a, "Dipinjam oleh"));
        EditText who = new EditText(a, null, 0, R.style.Neo_Input);
        who.setHint("Nama peminjam");
        who.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        body.addView(who, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Neo.dp(a, 48)));
        suggestions(a, body, who);

        body.addView(Ui.label(a, "Kembali dalam"));
        // salah satu dari dua: jumlah hari, atau tanggal yang dipilih sendiri
        final int[] days = {7};
        final long[] picked = {0};
        FlowLayout row = new FlowLayout(a);
        final int[] opts = {3, 7, 14};
        final String[] names = {"3 hari", "1 minggu", "2 minggu"};
        final List<TextView> chips = new ArrayList<>();
        TextView custom = Ui.chip(a, "Pilih tanggal", false, null);
        for (int i = 0; i < opts.length; i++) {
            final int d = opts[i];
            TextView c = Ui.chip(a, names[i], d == days[0], null);
            c.setOnClickListener(v -> {
                days[0] = d;
                picked[0] = 0;
                custom.setText("PILIH TANGGAL");
                for (TextView x : chips) x.setSelected(x == c);
            });
            chips.add(c);
            row.addView(c);
        }
        chips.add(custom);
        row.addView(custom);
        custom.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(picked[0] > 0 ? picked[0] : System.currentTimeMillis() + days[0] * DAY);
            DatePickerDialog dialog = new DatePickerDialog(a, (view, y, m, d) -> {
                picked[0] = DueDate.onDay(y, m, d);
                custom.setText(Fmt.date(picked[0]).toUpperCase(Locale.ROOT));
                for (TextView x : chips) x.setSelected(x == custom);
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            dialog.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
            dialog.show();
        });
        body.addView(row);

        sheet.addButton("Catat peminjaman", 0, null);
        // tombol terakhir menutup sheet lewat addButton; validasi nama dilakukan sebelum menutup
        View btn = body.getChildAt(body.getChildCount() - 1);
        btn.setOnClickListener(v -> {
            String name = who.getText().toString().trim();
            if (name.isEmpty()) {
                who.setError("Isi nama peminjam");
                return;
            }
            sheet.dismiss();
            save.on(name, picked[0] > 0 ? picked[0] : System.currentTimeMillis() + days[0] * DAY);
        });
    }

    /** Chip nama peminjam sebelumnya, tersaring sambil mengetik. */
    private static void suggestions(Activity a, LinearLayout body, EditText who) {
        List<String> recent = Repo.get(a).borrowers();
        if (recent.isEmpty()) return;
        FlowLayout row = new FlowLayout(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Neo.dp(a, 8);
        body.addView(row, lp);
        Runnable fill = () -> {
            row.removeAllViews();
            for (String name : Borrowers.suggest(recent, who.getText().toString(), SUGGESTIONS)) {
                TextView chip = Ui.chip(a, name, false, v -> {
                    who.setText(name);
                    who.setSelection(who.length());
                });
                // nama ditulis apa adanya, tidak dikapitalkan semua seperti chip lain
                chip.setText(name);
                row.addView(chip);
            }
        };
        who.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void onTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                fill.run();
            }
        });
        fill.run();
    }
}
