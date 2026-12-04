package id.kurasi.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Damage;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Damages;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;

/** Catatan kerusakan barang: keterangan, foto bukti, dan kondisi yang ikut turun. */
final class DamageSheet {
    private DamageSheet() {}

    /** Cara membuka galeri dari layar pemanggil; hasilnya path foto yang sudah disalin ke penyimpanan aplikasi. */
    interface PhotoPicker {
        void pick(Consumer<String> done);
    }

    static void add(Activity a, Item item, PhotoPicker picker, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Catat kerusakan");
        LinearLayout body = s.body();
        body.addView(Ui.label(a, "Apa yang rusak"));
        EditText note = new EditText(a, null, 0, R.style.Neo_Input);
        note.setHint("Misalnya: sudut kotak penyok");
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setMaxLines(4);
        body.addView(note);

        // kerusakan hanya bisa menurunkan kondisi; pilihan pertama membiarkannya
        List<String> worse = Damages.options(item.condition);
        String[] chosen = {""};
        if (!worse.isEmpty()) {
            body.addView(Ui.label(a, "Kondisi sekarang"));
            FlowLayout row = new FlowLayout(a);
            java.util.List<TextView> chips = new java.util.ArrayList<>();
            TextView keep = Ui.chip(a, "Tetap " + Fmt.cap(item.condition.toLowerCase(Locale.ROOT)), true, null);
            chips.add(keep);
            row.addView(keep);
            keep.setOnClickListener(v -> {
                chosen[0] = "";
                for (TextView c : chips) c.setSelected(c == keep);
            });
            for (String cond : worse) {
                TextView chip = Ui.chip(a, "Jadi " + Fmt.cap(cond.toLowerCase(Locale.ROOT)), false, null);
                chip.setOnClickListener(v -> {
                    chosen[0] = cond;
                    for (TextView c : chips) c.setSelected(c == chip);
                });
                chips.add(chip);
                row.addView(chip);
            }
            body.addView(row);
        }

        String[] photo = {""};
        boolean[] saved = {false};
        TextView photoButton = Ui.button(a, "Tambah foto bukti", 1, null);
        photoButton.setOnClickListener(v -> picker.pick(path -> {
            if (saved[0]) return;
            if (!photo[0].isEmpty()) new File(photo[0]).delete();
            photo[0] = path;
            photoButton.setText("FOTO TERPASANG · GANTI");
        }));
        body.addView(photoButton, Ui.fullWidth(a, 54, 14));

        body.addView(Ui.button(a, "Simpan catatan", 0, v -> {
            String text = note.getText().toString().trim();
            if (text.isEmpty()) {
                note.setError("Tulis apa yang rusak");
                note.requestFocus();
                return;
            }
            Repo.get(a).addDamage(item.id, System.currentTimeMillis(), text, photo[0], chosen[0]);
            saved[0] = true;
            Toast.makeText(a, chosen[0].isEmpty() ? "Kerusakan dicatat"
                    : "Kerusakan dicatat, kondisi jadi " + chosen[0].toLowerCase(Locale.ROOT), Toast.LENGTH_SHORT).show();
            s.dismiss();
        }), Ui.fullWidth(a, 56, 10));
        s.onDismiss(() -> {
            // foto yang batal dipakai tidak dibiarkan memenuhi penyimpanan
            if (!saved[0] && !photo[0].isEmpty()) new File(photo[0]).delete();
            if (after != null) after.run();
        });
        s.show();
    }

    /** Semua catatan kerusakan satu barang. Ketuk untuk melihat foto, tahan untuk menghapus. */
    static void list(Activity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Kerusakan");
        fill(a, s, item);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(Activity a, NeoSheet s, Item item) {
        LinearLayout body = s.body();
        body.removeAllViews();
        List<Damage> notes = Repo.get(a).damageOf(item.id);
        if (notes.isEmpty()) {
            TextView e = new TextView(a, null, 0, R.style.Neo_Body);
            e.setText("Belum ada catatan kerusakan.");
            body.addView(e);
            return;
        }
        for (Damage d : notes) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(a, Neo.PAPER, 14));
            row.setPadding(Neo.dp(a, 10), Neo.dp(a, 8), Neo.dp(a, 12), Neo.dp(a, 8));
            if (!d.photo.isEmpty() && new File(d.photo).exists()) {
                ImageView img = Ui.thumb(a, d.photo);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Neo.dp(a, 52), Neo.dp(a, 52));
                il.setMarginEnd(Neo.dp(a, 10));
                row.addView(img, il);
                row.setOnClickListener(v -> view(a, d.photo));
            }
            LinearLayout info = new LinearLayout(a);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView text = new TextView(a, null, 0, R.style.Neo_Body);
            text.setText(d.note);
            TextView meta = new TextView(a, null, 0, R.style.Neo_Label);
            meta.setText((Fmt.date(d.at) + (d.condition.isEmpty() ? "" : " · kondisi jadi " + d.condition))
                    .toUpperCase(Locale.ROOT));
            info.addView(text);
            info.addView(meta);
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.setContentDescription(d.note + ", " + Fmt.date(d.at) + ". Tahan untuk menghapus.");
            row.setOnLongClickListener(v -> {
                new NeoSheet(a, "Hapus catatan ini?")
                        .addButton("Hapus", 2, () -> {
                            Repo.get(a).deleteDamage(d.id);
                            if (!d.photo.isEmpty()) new File(d.photo).delete();
                            fill(a, s, item);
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
        TextView hint = new TextView(a, null, 0, R.style.Neo_Label);
        hint.setText("Tahan satu catatan untuk menghapusnya. Kondisi barang tidak ikut kembali.");
        body.addView(hint);
    }

    private static void view(Activity a, String path) {
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", new File(path));
            a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            Toast.makeText(a, "Tidak bisa membuka foto", Toast.LENGTH_SHORT).show();
        }
    }
}
