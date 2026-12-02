package id.kurasi.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.DueDate;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.LoanMessage;
import id.kurasi.app.util.Neo;
import id.kurasi.app.widget.KurasiWidget;

/** Semua peminjaman di satu tempat: yang sedang berjalan, yang terlambat, dan riwayatnya. */
public class LoansActivity extends ScrollScreenActivity {
    private static final int HISTORY_SHOWN = 50, PICK_SHOWN = 30;

    private boolean history;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        history = savedInstanceState != null && savedInstanceState.getBoolean("history");
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("history", history);
    }

    @Override
    protected String screenTitle() {
        return "Peminjaman";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        long now = System.currentTimeMillis();
        List<Loan> active = repo.activeLoans();
        List<Loan> done = repo.returnedLoans();
        int late = 0;
        for (Loan l : active) if (l.dueAt < now) late++;

        LinearLayout sum = new LinearLayout(this);
        sum.setBackgroundResource(R.drawable.bg_stage);
        sum.setPadding(dp(10), dp(12), dp(10), dp(12));
        sum.addView(count(active.size(), "DIPINJAM", Neo.CYAN), cell(0));
        sum.addView(count(late, "TERLAMBAT", Neo.PINK), cell(8));
        sum.addView(count(done.size(), "KEMBALI", Neo.MINT), cell(8));
        content.addView(sum, wrapTop(14));

        FlowLayout tabs = new FlowLayout(this);
        tabs.addView(Ui.chip(this, "Sedang dipinjam", !history, v -> show(false)));
        tabs.addView(Ui.chip(this, "Riwayat", history, v -> show(true)));
        content.addView(tabs, wrapTop(16));

        List<Loan> list = history ? done : active;
        if (list.isEmpty()) {
            content.addView(note(history ? "Belum ada riwayat. Pinjaman yang sudah kembali akan tercatat di sini."
                    : "Tidak ada barang yang sedang dipinjam. Semua ada di rak."), wrapTop(16));
        }
        int shown = history ? Math.min(list.size(), HISTORY_SHOWN) : list.size();
        for (int i = 0; i < shown; i++) content.addView(row(list.get(i), now), wrapTop(12));
        if (shown < list.size()) {
            content.addView(note("Menampilkan " + shown + " riwayat terbaru dari " + list.size() + "."), wrapTop(12));
        }

        content.addView(Ui.button(this, "+ Pinjamkan barang", 0, v -> pickItem()), Ui.fullWidth(this, 58, 24));
        content.addView(Ui.button(this, "Scan untuk pinjamkan", 1, v -> scan(false)), Ui.fullWidth(this, 54, 12));
        if (!active.isEmpty()) {
            content.addView(Ui.button(this, "Scan untuk mengembalikan", 1, v -> scan(true)),
                    Ui.fullWidth(this, 54, 12));
        }
    }

    private void scan(boolean returning) {
        startActivity(new Intent(this, BatchScanActivity.class).putExtra(BatchScanActivity.EXTRA_RETURN, returning));
    }

    private void show(boolean wantHistory) {
        history = wantHistory;
        rebuild();
    }

    private View count(int number, String label, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Neo.flatOnFill(this, color, 14));
        box.setPadding(dp(4), dp(8), dp(4), dp(8));
        TextView n = new TextView(this, null, 0, R.style.Neo_Display);
        n.setText(String.valueOf(number));
        n.setTextSize(30);
        n.setTextColor(Neo.ON_FILL);
        n.setGravity(Gravity.CENTER);
        TextView l = new TextView(this, null, 0, R.style.Neo_Mono);
        l.setText(label);
        l.setTextColor(Neo.ON_FILL);
        l.setGravity(Gravity.CENTER);
        l.setSingleLine(true);
        l.setLetterSpacing(0f);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                l, 7, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        box.addView(n);
        box.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16)));
        return box;
    }

    private LinearLayout.LayoutParams cell(int startDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginStart(dp(startDp));
        return lp;
    }

    private TextView note(String text) {
        TextView t = new TextView(this, null, 0, R.style.Neo_Body);
        t.setText(text);
        t.setTextSize(14);
        return t;
    }

    private View row(Loan l, long now) {
        boolean returned = l.returnedAt > 0;
        String status = returned ? DueDate.returned(l.dueAt, l.returnedAt) : DueDate.status(l.dueAt, now);
        boolean bad = returned ? DueDate.daysBetween(l.dueAt, l.returnedAt) > 0 : l.dueAt < now;
        boolean soon = !returned && !bad && DueDate.daysBetween(now, l.dueAt) <= 1;

        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Neo.card(this, Neo.PAPER, 18, 4));
        box.setPadding(dp(10), dp(10), dp(14), dp(14));
        box.setOnClickListener(v -> actions(l));
        box.addView(Ui.thumb(this, l.itemPhoto), new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Display);
        name.setText(l.itemName.toUpperCase(Locale.ROOT));
        name.setTextSize(20);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        TextView who = new TextView(this, null, 0, R.style.Neo_Body);
        who.setText(l.borrower);
        who.setTextSize(14);
        info.addView(who);
        TextView when = new TextView(this, null, 0, R.style.Neo_Label);
        when.setText((returned ? "Kembali " + Fmt.date(l.returnedAt) : "Tempo " + Fmt.date(l.dueAt))
                .toUpperCase(Locale.ROOT));
        info.addView(when);
        TextView tag = new TextView(this, null, 0, R.style.Neo_Mono);
        tag.setTextSize(10);
        tag.setText(status.toUpperCase(Locale.ROOT));
        tag.setBackground(Neo.flat(this, bad ? Neo.PINK : soon ? Neo.ORANGE : Neo.MINT, 99));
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

    private void actions(Loan l) {
        if (l.returnedAt > 0) {
            openCard(l.itemId);
            return;
        }
        NeoSheet s = new NeoSheet(this, l.itemName);
        s.body().addView(note("Dipinjam " + l.borrower + " sejak " + Fmt.date(l.loanedAt)
                + ". Jatuh tempo " + Fmt.date(l.dueAt) + "."));
        s.addButton("Tandai sudah kembali", 0, () -> {
            Repo.get(this).returnLoan(l.id);
            KurasiWidget.refresh(this);
            toast(l.itemName + " sudah kembali");
            rebuild();
        });
        List<Loan> same = sameBorrower(l);
        s.addButton(same.size() > 1 ? "Bukti pinjam " + same.size() + " barang (QR)" : "Bukti pinjam (QR)", 1,
                () -> ReceiptSheet.show(this, same));
        s.addButton("Kirim pengingat", 1, () -> remind(l));
        s.addButton("Masukkan ke kalender", 1, () -> LoanCalendar.add(this, l, l.itemName));
        long next = DueDate.extend(l.dueAt, System.currentTimeMillis());
        s.addButton("Perpanjang ke " + Fmt.date(next), 1, () -> {
            Repo.get(this).extendLoan(l.id, next);
            toast("Jatuh tempo diperpanjang");
            rebuild();
        });
        s.addButton("Buka kartu", 1, () -> openCard(l.itemId));
        s.show();
    }

    /** Semua pinjaman berjalan atas nama peminjam yang sama, supaya cukup satu bukti untuk semuanya. */
    private List<Loan> sameBorrower(Loan l) {
        List<Loan> out = new ArrayList<>();
        String who = l.borrower.trim();
        for (Loan x : Repo.get(this).activeLoans()) {
            if (x.borrower.trim().equalsIgnoreCase(who)) out.add(x);
        }
        if (out.isEmpty()) out.add(l);
        return out;
    }

    private void openCard(long itemId) {
        startActivity(new Intent(this, CardActivity.class).putExtra("id", itemId));
    }

    private void remind(Loan l) {
        String text = LoanMessage.text(l.borrower, l.itemName, l.itemCode, Fmt.date(l.loanedAt), Fmt.date(l.dueAt),
                l.dueAt < System.currentTimeMillis());
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "Kirim pengingat"));
    }

    /** Pilih barang yang masih di rak, dengan kotak pencarian, lalu buka sheet peminjaman. */
    private void pickItem() {
        List<Item> free = new ArrayList<>();
        for (Item it : Repo.get(this).items(0, Models.S_OWNED, null, Repo.SORT_NAME)) {
            if (!it.loaned) free.add(it);
        }
        NeoSheet s = new NeoSheet(this, "Pilih barang");
        if (free.isEmpty()) {
            s.body().addView(note("Tidak ada barang yang bisa dipinjamkan saat ini."));
            s.addButton("Mengerti", 0, null).show();
            return;
        }
        EditText search = new EditText(this, null, 0, R.style.Neo_Input);
        search.setHint("Cari nama atau kode");
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        s.body().addView(search, Ui.fullWidth(this, 48, 12));
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        s.body().addView(results);

        Runnable fill = () -> {
            results.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int matches = 0;
            for (Item it : free) {
                if (!(it.name + " " + it.code).toLowerCase(Locale.ROOT).contains(q)) continue;
                if (++matches > PICK_SHOWN) continue;
                TextView b = Ui.button(this, it.code + " · " + it.name, 1, v -> {
                    s.dismiss();
                    LoanSheet.show(this, it, () -> {
                        KurasiWidget.refresh(this);
                        history = false;
                        rebuild();
                    });
                });
                b.setSingleLine(true);
                b.setEllipsize(android.text.TextUtils.TruncateAt.END);
                b.setPadding(dp(16), 0, dp(16), dp(5));
                results.addView(b, Ui.fullWidth(this, 54, 10));
            }
            if (matches == 0) results.addView(note("Tidak ada yang cocok."), wrapTop(12));
            else if (matches > PICK_SHOWN) {
                results.addView(note("Masih ada " + (matches - PICK_SHOWN) + " lagi. Persempit pencarian."), wrapTop(12));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence c, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence c, int start, int before, int count) {
                fill.run();
            }

            @Override
            public void afterTextChanged(Editable e) {
            }
        });
        fill.run();
        s.show();
    }
}
