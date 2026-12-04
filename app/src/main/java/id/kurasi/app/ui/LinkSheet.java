package id.kurasi.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Neo;

/** Barang yang saling terkait, misalnya lensa dengan kameranya atau kotak dengan isinya. */
final class LinkSheet {
    private LinkSheet() {}

    /** Batas baris pilihan, supaya lembar tetap ringan walau koleksinya besar. */
    private static final int MAX_ROWS = 30;

    /** Daftar barang terkait: ketuk untuk membuka kartunya, tahan untuk melepas hubungannya. */
    static void list(Activity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Barang terkait");
        fill(a, s, item, after);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(Activity a, NeoSheet s, Item item, Runnable after) {
        LinearLayout body = s.body();
        body.removeAllViews();
        List<Item> linked = Repo.get(a).linked(item.id);
        if (linked.isEmpty()) {
            TextView e = new TextView(a, null, 0, R.style.Neo_Body);
            e.setText("Belum ada barang yang dihubungkan.");
            body.addView(e);
        }
        for (Item other : linked) {
            LinearLayout row = row(a, other);
            row.setOnClickListener(v -> {
                s.dismiss();
                a.startActivity(new Intent(a, CardActivity.class).putExtra("id", other.id));
            });
            row.setOnLongClickListener(v -> {
                new NeoSheet(a, "Lepas hubungan?")
                        .addButton("Lepas dari " + item.name, 2, () -> {
                            Repo.get(a).unlink(item.id, other.id);
                            fill(a, s, item, after);
                        })
                        .addButton("Batal", 1, null)
                        .show();
                return true;
            });
            row.setContentDescription(other.name + ". Ketuk untuk membuka, tahan untuk melepas hubungannya.");
            body.addView(row, rowParams(a));
        }
        if (!linked.isEmpty()) {
            TextView hint = new TextView(a, null, 0, R.style.Neo_Label);
            hint.setText("TAHAN SATU BARANG UNTUK MELEPAS HUBUNGANNYA.");
            hint.setTextSize(10);
            body.addView(hint);
        }
        body.addView(Ui.button(a, "Hubungkan barang lain", 1, v -> {
            s.dismiss();
            pick(a, item, after);
        }), Ui.fullWidth(a, 54, 12));
    }

    /** Pilih barang lain untuk dihubungkan, bisa dicari dari nama, kode, atau koleksinya. */
    static void pick(Activity a, Item item, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Hubungkan dengan");
        LinearLayout body = s.body();
        EditText search = new EditText(a, null, 0, R.style.Neo_Input);
        search.setHint("Cari nama, kode, atau koleksi");
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(a, 48)));
        LinearLayout results = new LinearLayout(a);
        results.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = Neo.dp(a, 10);
        body.addView(results, rl);

        Repo repo = Repo.get(a);
        List<Item> all = repo.items(0, null, null, Repo.SORT_NAME);
        Set<Long> taken = new HashSet<>();
        taken.add(item.id);
        for (Item it : repo.linked(item.id)) taken.add(it.id);
        Runnable show = () -> {
            results.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int shown = 0, matches = 0;
            for (Item other : all) {
                if (taken.contains(other.id)) continue;
                if (!q.isEmpty() && !(other.name.toLowerCase(Locale.ROOT).contains(q)
                        || other.code.toLowerCase(Locale.ROOT).contains(q)
                        || other.collectionName.toLowerCase(Locale.ROOT).contains(q))) continue;
                matches++;
                if (shown >= MAX_ROWS) continue;
                LinearLayout row = row(a, other);
                row.setOnClickListener(v -> {
                    repo.link(item.id, other.id);
                    Toast.makeText(a, item.name + " terhubung dengan " + other.name, Toast.LENGTH_SHORT).show();
                    s.dismiss();
                });
                results.addView(row, rowParams(a));
                shown++;
            }
            if (matches == 0) {
                TextView e = new TextView(a, null, 0, R.style.Neo_Body);
                e.setText(all.size() <= taken.size() ? "Tidak ada barang lain untuk dihubungkan."
                        : "Tidak ada barang yang cocok.");
                results.addView(e);
            } else if (matches > shown) {
                TextView more = new TextView(a, null, 0, R.style.Neo_Label);
                more.setText(("Ada " + (matches - shown) + " barang lagi. Ketik nama untuk mempersempit.")
                        .toUpperCase(Locale.ROOT));
                more.setTextSize(10);
                results.addView(more);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence t, int b, int c, int d) {
            }

            @Override
            public void onTextChanged(CharSequence t, int b, int c, int d) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                show.run();
            }
        });
        show.run();
        s.onDismiss(after);
        s.show();
    }

    private static LinearLayout row(Activity a, Item it) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setBackground(Neo.flat(a, Neo.PAPER, 14));
        row.setPadding(Neo.dp(a, 8), Neo.dp(a, 8), Neo.dp(a, 12), Neo.dp(a, 8));
        row.addView(Ui.thumb(a, it.photo), new LinearLayout.LayoutParams(Neo.dp(a, 44), Neo.dp(a, 44)));
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(a, null, 0, R.style.Neo_Body);
        n.setText(it.name);
        n.setTextSize(14);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(n);
        TextView meta = new TextView(a, null, 0, R.style.Neo_Label);
        String status = Models.S_WISHLIST.equals(it.status) ? " · wishlist"
                : Models.S_SOLD.equals(it.status) ? " · sudah dilepas" : "";
        meta.setText((it.code + " · " + it.collectionName + status).toUpperCase(Locale.ROOT));
        meta.setTextSize(10);
        info.addView(meta);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        il.setMarginStart(Neo.dp(a, 10));
        row.addView(info, il);
        return row;
    }

    private static LinearLayout.LayoutParams rowParams(Activity a) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Neo.dp(a, 8);
        return lp;
    }
}
