package id.kurasi.app.ui;

import android.app.DatePickerDialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Borrowed;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.CareDue;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;

/** Barang milik teman yang sedang kita pinjam: kebalikan dari Peminjaman, supaya tidak lupa mengembalikan. */
public class BorrowedActivity extends ScrollScreenActivity {
    /** Pilihan cepat tenggat dalam hari; 0 = tanpa tenggat. */
    private static final int[] DUE_DAYS = {0, 3, 7, 14, 30};
    private static final String[] DUE_LABELS = {"Tanpa tenggat", "3 hari", "1 minggu", "2 minggu", "1 bulan"};

    @Override
    protected String screenTitle() {
        return "Pinjam dari teman";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<Borrowed> active = repo.borrowed(true);
        List<Borrowed> done = repo.borrowed(false);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();

        int late = 0;
        for (Borrowed b : active) if (b.dueAt > 0 && CareDue.daysLeft(b.dueAt, now, tz) < 0) late++;
        TextView summary = new TextView(this, null, 0, R.style.Neo_Label);
        summary.setText(active.isEmpty() ? "TIDAK ADA BARANG TEMAN DI TANGANMU"
                : (active.size() + " barang teman di tanganmu" + (late > 0 ? " · " + late + " terlambat" : ""))
                .toUpperCase(Locale.ROOT));
        content.addView(summary, wrapTop(16));

        if (active.isEmpty() && done.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Catat barang yang kamu pinjam dari teman, misalnya buku, kamera, atau gim. "
                    + "Kamu diingatkan sebelum tenggatnya supaya pertemanan tetap aman.");
            none.setTextSize(14);
            content.addView(none, wrapTop(10));
        }

        for (Borrowed b : active) content.addView(activeRow(b, now, tz), wrapTop(10));

        content.addView(Ui.button(this, "Catat barang pinjaman", 0, v -> edit(null)), Ui.fullWidth(this, 56, 16));

        if (!done.isEmpty()) {
            content.addView(Ui.label(this, "Sudah dikembalikan"));
            for (Borrowed b : done) content.addView(doneRow(b), wrapTop(8));
        }
    }

    private LinearLayout activeRow(Borrowed b, long now, TimeZone tz) {
        int left = b.dueAt > 0 ? CareDue.daysLeft(b.dueAt, now, tz) : Integer.MAX_VALUE;
        int color = left < 0 ? Neo.ORANGE : left <= 1 ? Neo.ACCENT : Neo.PAPER;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(this, color, 16));
        row.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(b.name);
        name.setTextSize(16);
        if (color != Neo.PAPER) name.setTextColor(Neo.ON_FILL);
        info.addView(name);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText(meta(b, left).toUpperCase(Locale.ROOT));
        meta.setTextSize(10);
        if (color != Neo.PAPER) meta.setTextColor(Neo.MUTED_ON_FILL);
        info.addView(meta);
        if (!b.note.isEmpty()) {
            TextView note = new TextView(this, null, 0, R.style.Neo_Body);
            note.setText(b.note);
            note.setTextSize(13);
            if (color != Neo.PAPER) note.setTextColor(Neo.ON_FILL);
            info.addView(note);
        }
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView back = Ui.chip(this, "Kembalikan", false, v -> {
            Repo.get(this).setBorrowedReturned(b.id, System.currentTimeMillis());
            Undo.offer(b.name + " dikembalikan", () ->
                    Repo.get(getApplicationContext()).setBorrowedReturned(b.id, 0));
            rebuild();
            Undo.show(this);
        });
        back.setContentDescription("Tandai " + b.name + " sudah dikembalikan");
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.setMarginStart(dp(8));
        row.addView(back, bl);
        row.setOnClickListener(v -> edit(b));
        return row;
    }

    private static String meta(Borrowed b, int left) {
        StringBuilder sb = new StringBuilder();
        if (!b.owner.isEmpty()) sb.append("milik ").append(b.owner).append(" · ");
        sb.append("dipinjam ").append(Fmt.date(b.borrowedAt));
        if (b.dueAt > 0) {
            sb.append(" · ");
            if (left < 0) sb.append("terlambat ").append(-left).append(" hari");
            else if (left == 0) sb.append("kembalikan hari ini");
            else if (left == 1) sb.append("kembalikan besok");
            else sb.append("kembalikan ").append(Fmt.date(b.dueAt));
        }
        return sb.toString();
    }

    private LinearLayout doneRow(Borrowed b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(Neo.flat(this, Neo.PAPER, 14));
        row.setPadding(dp(14), dp(8), dp(14), dp(10));
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(b.name);
        name.setTextSize(14);
        row.addView(name);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText(((b.owner.isEmpty() ? "" : "milik " + b.owner + " · ") + "dikembalikan "
                + Fmt.date(b.returnedAt)).toUpperCase(Locale.ROOT));
        meta.setTextSize(10);
        row.addView(meta);
        row.setOnClickListener(v -> new NeoSheet(this, b.name)
                .addButton("Belum dikembalikan", 1, () -> {
                    Repo.get(this).setBorrowedReturned(b.id, 0);
                    rebuild();
                })
                .addButton("Hapus dari riwayat", 2, () -> {
                    Repo.get(this).deleteBorrowed(b.id);
                    rebuild();
                })
                .addButton("Tutup", 1, null)
                .show());
        return row;
    }

    /** Catat baru ([b] null) atau ubah barang pinjaman. */
    private void edit(Borrowed b) {
        NeoSheet s = new NeoSheet(this, b == null ? "Barang pinjaman" : "Ubah barang pinjaman");
        LinearLayout body = s.body();
        body.addView(Ui.label(this, "Barang apa"));
        EditText name = input("Misalnya Kamera Fujifilm X100", b == null ? "" : b.name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        body.addView(name);
        body.addView(Ui.label(this, "Milik siapa"));
        EditText owner = input("Nama teman", b == null ? "" : b.owner,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        body.addView(owner);

        body.addView(Ui.label(this, "Dikembalikan paling lambat"));
        long[] due = {b == null ? 0 : b.dueAt};
        TextView chosen = new TextView(this, null, 0, R.style.Neo_Label);
        Runnable showDue = () -> chosen.setText(due[0] > 0 ? ("Tenggat " + Fmt.date(due[0])).toUpperCase(Locale.ROOT)
                : "TANPA TENGGAT");
        FlowLayout chips = new FlowLayout(this);
        List<TextView> all = new ArrayList<>();
        for (int i = 0; i < DUE_DAYS.length; i++) {
            int days = DUE_DAYS[i];
            TextView chip = Ui.chip(this, DUE_LABELS[i], b == null && days == 0, null);
            chip.setOnClickListener(v -> {
                due[0] = days == 0 ? 0 : noonIn(days);
                for (TextView c : all) c.setSelected(c == chip);
                showDue.run();
            });
            all.add(chip);
            chips.addView(chip);
        }
        TextView pick = Ui.chip(this, "Pilih tanggal", false, null);
        pick.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (due[0] > 0) c.setTimeInMillis(due[0]);
            DatePickerDialog picker = new DatePickerDialog(this, (dp, y, m, d) -> {
                Calendar x = Calendar.getInstance();
                x.set(y, m, d, 12, 0, 0);
                x.set(Calendar.MILLISECOND, 0);
                due[0] = x.getTimeInMillis();
                for (TextView t : all) t.setSelected(t == pick);
                showDue.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            picker.show();
        });
        all.add(pick);
        chips.addView(pick);
        body.addView(chips);
        showDue.run();
        body.addView(chosen);

        body.addView(Ui.label(this, "Catatan (opsional)"));
        EditText note = input("Misalnya pinjam untuk acara kantor", b == null ? "" : b.note,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.addView(note);

        body.addView(Ui.button(this, "Simpan", 0, v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("Tulis nama barangnya");
                name.requestFocus();
                return;
            }
            Repo repo = Repo.get(this);
            if (b == null) {
                repo.addBorrowed(n, owner.getText().toString(), System.currentTimeMillis(), due[0],
                        note.getText().toString());
                toast(n + " dicatat");
            } else {
                repo.updateBorrowed(b.id, n, owner.getText().toString(), due[0], note.getText().toString());
            }
            s.dismiss();
            rebuild();
        }), Ui.fullWidth(this, 56, 16));
        if (b != null) {
            s.addButton("Hapus catatan ini", 2, () -> {
                Repo.get(this).deleteBorrowed(b.id);
                rebuild();
            });
        }
        s.addButton("Batal", 1, null);
        s.show();
    }

    private EditText input(String hint, String value, int type) {
        EditText e = new EditText(this, null, 0, R.style.Neo_Input);
        e.setHint(hint);
        e.setInputType(type);
        e.setText(value);
        e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        return e;
    }

    /** Jam 12 siang [days] hari lagi, supaya tanggalnya tidak bergeser karena zona waktu. */
    private static long noonIn(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, days);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
