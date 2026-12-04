package id.kurasi.app.ui;

import android.app.Activity;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.CareDue;
import id.kurasi.app.util.Neo;

/** Jadwal perawatan satu barang: daftar jadwalnya, tandai sudah dirawat, dan tambah jadwal baru. */
final class CareSheet {
    private CareSheet() {}

    static void show(Activity a, Item item, String collectionName, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Perawatan");
        fill(a, s, item, collectionName);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(Activity a, NeoSheet s, Item item, String collectionName) {
        LinearLayout body = s.body();
        body.removeAllViews();
        Repo repo = Repo.get(a);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();

        List<Care> tasks = CareDue.byDue(repo.careOf(item.id));
        if (tasks.isEmpty()) {
            body.addView(text(a, "Belum ada jadwal untuk " + item.name + ". Tambahkan misalnya Siram tiap 3 hari "
                    + "atau Ganti silica gel tiap bulan, nanti kamu diingatkan saat waktunya tiba.", R.style.Neo_Body, 14));
        }
        for (Care t : tasks) {
            int left = CareDue.daysLeft(CareDue.dueAt(t), now, tz);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBaselineAligned(false);
            row.setBackground(Neo.flat(a, left <= 0 ? Neo.ORANGE : Neo.PAPER, 16));
            row.setPadding(Neo.dp(a, 14), Neo.dp(a, 10), Neo.dp(a, 10), Neo.dp(a, 10));
            LinearLayout info = new LinearLayout(a);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(a, t.name, R.style.Neo_Body, 15);
            if (left <= 0) name.setTextColor(Neo.ON_FILL);
            info.addView(name);
            int streak = CareDue.streak(doneTimes(repo, t.id), t.everyDays, now, tz);
            String sub = CareDue.every(t.everyDays) + " · " + CareDue.when(left)
                    + (t.timesDone > 0 ? " · sudah " + t.timesDone + " kali" : "")
                    + (streak >= 2 ? " · " + streak + "x tepat waktu" : "");
            TextView meta = text(a, sub.toUpperCase(java.util.Locale.ROOT), R.style.Neo_Label, 10);
            if (left <= 0) meta.setTextColor(Neo.MUTED_ON_FILL);
            info.addView(meta);
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView done = Ui.chip(a, "Sudah", false, v -> {
                if (CareDue.doneToday(t, System.currentTimeMillis(), tz)) {
                    toast(a, t.name + " sudah dicatat hari ini");
                    return;
                }
                repo.markCared(t.id, System.currentTimeMillis(), "");
                cared(a, t.id);
                toast(a, t.name + " dicatat. Berikutnya " + CareDue.when(t.everyDays) + ".");
                fill(a, s, item, collectionName);
            });
            done.setContentDescription("Tandai " + t.name + " sudah dilakukan");
            row.addView(done);
            row.setOnClickListener(v -> manage(a, s, item, collectionName, t));
            row.setOnLongClickListener(v -> {
                manage(a, s, item, collectionName, t);
                return true;
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.bottomMargin = Neo.dp(a, 8);
            body.addView(row, rl);
        }
        if (!tasks.isEmpty()) {
            body.addView(text(a, "Ketuk jadwal untuk melihat riwayat, mencatat dengan keterangan, atau mengubahnya.",
                    R.style.Neo_Label, 10));
        }

        // tambah jadwal
        body.addView(Ui.label(a, "Tambah jadwal"));
        EditText name = new EditText(a, null, 0, R.style.Neo_Input);
        name.setHint("Nama perawatan");
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        FlowLayout ideas = new FlowLayout(a);
        for (String idea : CareDue.suggestions(collectionName)) {
            ideas.addView(Ui.chip(a, idea, false, v -> {
                name.setText(idea);
                name.setSelection(idea.length());
            }));
        }
        body.addView(ideas);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = Neo.dp(a, 4);
        body.addView(name, nl);

        body.addView(Ui.label(a, "Seberapa sering"));
        int[] every = {7};
        FlowLayout gaps = everyChips(a, every);
        body.addView(gaps);

        body.addView(Ui.button(a, "Tambah jadwal", 0, v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("Nama perawatannya belum diisi");
                name.requestFocus();
                return;
            }
            repo.addCare(item.id, n, every[0], System.currentTimeMillis());
            toast(a, n + " " + CareDue.every(every[0]) + " ditambahkan");
            fill(a, s, item, collectionName);
        }), Ui.fullWidth(a, 56, 14));
    }

    /** Ubah jarak atau hapus satu jadwal. */
    private static void manage(Activity a, NeoSheet parent, Item item, String collectionName, Care t) {
        NeoSheet m = new NeoSheet(a, t.name);
        Repo repo = Repo.get(a);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();

        // catat dengan keterangan, misalnya pupuk yang dipakai atau bagian yang dibersihkan
        if (!CareDue.doneToday(t, now, tz)) {
            m.body().addView(Ui.label(a, "Catat hari ini"));
            EditText note = new EditText(a, null, 0, R.style.Neo_Input);
            note.setHint("Keterangan (opsional)");
            note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            m.body().addView(note);
            m.body().addView(Ui.button(a, "Catat " + t.name, 0, v -> {
                repo.markCared(t.id, System.currentTimeMillis(), note.getText().toString());
                cared(a, t.id);
                toast(a, t.name + " dicatat. Berikutnya " + CareDue.when(t.everyDays) + ".");
                m.dismiss();
                fill(a, parent, item, collectionName);
            }), Ui.fullWidth(a, 54, 10));
        }

        // riwayat: tanggal, keterangan, dan rangkaian tepat waktu
        List<id.kurasi.app.data.Models.CareLog> log = repo.careLog(t.id);
        if (!log.isEmpty()) {
            int streak = CareDue.streak(doneTimes(repo, t.id), t.everyDays, now, tz);
            m.body().addView(Ui.label(a, "Riwayat · " + log.size() + " kali"
                    + (streak >= 2 ? " · " + streak + "x tepat waktu" : "")));
            for (int i = 0; i < Math.min(8, log.size()); i++) {
                id.kurasi.app.data.Models.CareLog e = log.get(i);
                TextView row = text(a, id.kurasi.app.util.Fmt.date(e.doneAt)
                        + (e.note.isEmpty() ? "" : " · " + e.note), R.style.Neo_Body, 14);
                row.setBackground(Neo.flat(a, Neo.PAPER, 12));
                row.setPadding(Neo.dp(a, 12), Neo.dp(a, 8), Neo.dp(a, 12), Neo.dp(a, 8));
                row.setContentDescription("Riwayat " + row.getText() + ". Tahan untuk menghapus.");
                row.setOnLongClickListener(v -> {
                    new NeoSheet(a, "Hapus catatan " + id.kurasi.app.util.Fmt.date(e.doneAt) + "?")
                            .addButton("Hapus", 2, () -> {
                                repo.deleteCareLog(e.id);
                                cared(a, t.id);
                                m.dismiss();
                                fill(a, parent, item, collectionName);
                            })
                            .addButton("Batal", 1, null)
                            .show();
                    return true;
                });
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                rl.topMargin = Neo.dp(a, 6);
                m.body().addView(row, rl);
            }
            m.body().addView(text(a, "Tahan satu catatan untuk menghapusnya.", R.style.Neo_Label, 10));
        }

        EditText name = new EditText(a, null, 0, R.style.Neo_Input);
        name.setText(t.name);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        m.body().addView(Ui.label(a, "Nama"));
        m.body().addView(name);
        m.body().addView(Ui.label(a, "Seberapa sering"));
        int[] every = {t.everyDays};
        m.body().addView(everyChips(a, every));
        m.body().addView(Ui.label(a, "Terakhir dirawat"));
        long[] last = {t.lastDone};
        TextView lastButton = Ui.button(a, t.lastDone > 0 ? id.kurasi.app.util.Fmt.date(t.lastDone) : "Belum pernah", 1, null);
        lastButton.setOnClickListener(v -> {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            if (last[0] > 0) cal.setTimeInMillis(last[0]);
            android.app.DatePickerDialog dlg = new android.app.DatePickerDialog(a, (dp, y, mo, d) -> {
                java.util.Calendar pick = java.util.Calendar.getInstance();
                pick.set(y, mo, d, 12, 0, 0);
                last[0] = Math.min(pick.getTimeInMillis(), System.currentTimeMillis());
                lastButton.setText(id.kurasi.app.util.Fmt.date(last[0]).toUpperCase(java.util.Locale.ROOT));
            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH));
            dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
            dlg.show();
        });
        m.body().addView(lastButton, Ui.fullWidth(a, 50, 0));
        m.addButton("Simpan", 0, () -> {
            String n = name.getText().toString().trim();
            Repo.get(a).updateCare(t.id, n.isEmpty() ? t.name : n, every[0]);
            if (last[0] != t.lastDone) Repo.get(a).setCareLast(t.id, last[0]);
            cared(a, t.id);
            fill(a, parent, item, collectionName);
        });
        m.addButton("Hapus jadwal ini", 2, () -> {
            Repo.get(a).deleteCare(t.id);
            cared(a, t.id);
            toast(a, "Jadwal " + t.name + " dihapus");
            fill(a, parent, item, collectionName);
        });
        m.addButton("Batal", 1, null);
        m.show();
    }

    /** Pilihan jarak perawatan; yang terpilih disimpan di [every][0]. Jarak lain di luar pilihan ikut ditampilkan. */
    static FlowLayout everyChips(Activity a, int[] every) {
        FlowLayout row = new FlowLayout(a);
        java.util.List<Integer> options = new java.util.ArrayList<>();
        for (int d : CareDue.PRESETS) options.add(d);
        if (!options.contains(every[0])) options.add(0, every[0]);
        java.util.List<TextView> chips = new java.util.ArrayList<>();
        for (int d : options) {
            TextView chip = Ui.chip(a, CareDue.every(d), d == every[0], null);
            chip.setOnClickListener(v -> {
                every[0] = d;
                for (TextView c : chips) c.setSelected(c == chip);
            });
            chips.add(chip);
            row.addView(chip);
        }
        return row;
    }

    /** Waktu perawatan satu jadwal, terbaru dulu, untuk menghitung rangkaian tepat waktu. */
    static List<Long> doneTimes(Repo repo, long careId) {
        List<Long> out = new java.util.ArrayList<>();
        for (id.kurasi.app.data.Models.CareLog e : repo.careLog(careId)) out.add(e.doneAt);
        return out;
    }

    /** Setelah jadwal berubah: pengingatnya ditutup dan widget perawatan diperbarui. */
    static void cared(Activity a, long careId) {
        id.kurasi.app.notify.Notifier.cancelCare(a, careId);
        id.kurasi.app.widget.CareWidget.refresh(a);
    }

    private static TextView text(Activity a, String s, int style, int size) {
        TextView t = new TextView(a, null, 0, style);
        t.setText(s);
        t.setTextSize(size);
        return t;
    }

    private static void toast(Activity a, String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }
}
