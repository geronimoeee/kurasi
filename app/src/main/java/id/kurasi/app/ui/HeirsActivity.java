package id.kurasi.app.ui;

import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.HeirPdf;
import id.kurasi.app.util.Heirs;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;

/** Rencana pewarisan: siapa nanti menerima barang yang mana, dan PDF-nya untuk disimpan bersama dokumen keluarga. */
public class HeirsActivity extends ScrollScreenActivity {
    @Override
    protected String screenTitle() {
        return "Pewarisan";
    }

    @Override
    protected void decorateHeader(LinearLayout header) {
        Ui.headerEye(header, this::rebuild);
    }

    @Override
    protected void build() {
        List<Item> owned = Repo.get(this).items(0, Models.S_OWNED, null, Repo.SORT_NAME);
        Map<String, List<Item>> groups = Heirs.group(owned);
        List<Item> none = groups.containsKey("") ? groups.get("") : new ArrayList<>();
        int assigned = owned.size() - none.size();
        boolean hidden = Prefs.hideValue(this);

        TextView summary = new TextView(this, null, 0, R.style.Neo_Label);
        summary.setText((owned.isEmpty() ? "Belum ada barang yang dimiliki"
                : assigned + " dari " + owned.size() + " barang sudah ada penerimanya").toUpperCase(Locale.ROOT));
        content.addView(summary, wrapTop(16));
        if (assigned == 0) {
            TextView intro = new TextView(this, null, 0, R.style.Neo_Body);
            intro.setText("Catat nanti tiap barang untuk siapa, beserta pesan singkat. Daftarnya bisa dibagikan "
                    + "sebagai PDF lengkap dengan foto dan tempat simpannya, supaya keluarga tahu harus mencari di mana. "
                    + "Ini catatan pribadi, bukan dokumen hukum.");
            intro.setTextSize(14);
            content.addView(intro, wrapTop(10));
        }

        for (Map.Entry<String, List<Item>> g : groups.entrySet()) {
            content.addView(group(g.getKey(), g.getValue(), hidden), wrapTop(10));
        }

        if (!owned.isEmpty()) {
            content.addView(Ui.button(this, "Atur penerima barang", 0, v -> pickHeir()), Ui.fullWidth(this, 56, 16));
            content.addView(Ui.button(this, "Bagikan PDF", 1, v -> pdfSheet()), Ui.fullWidth(this, 54, 10));
        }
    }

    private LinearLayout group(String heir, List<Item> items, boolean hidden) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        boolean none = heir.isEmpty();
        box.setBackground(Neo.flat(this, none ? Neo.PAPER : Neo.LAVENDER, 16));
        box.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView title = new TextView(this, null, 0, R.style.Neo_Display);
        title.setText((none ? "Belum ditentukan" : "Untuk " + heir).toUpperCase(Locale.ROOT));
        title.setTextSize(20);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText((items.size() + " barang" + (none ? "" : " · nilai "
                + (hidden ? "Rp ••••" : Fmt.rpJt(Heirs.value(items))))).toUpperCase(Locale.ROOT));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(5, items.size()); i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(items.get(i).name);
        }
        if (items.size() > 5) sb.append("\n+").append(items.size() - 5).append(" barang lain");
        TextView list = new TextView(this, null, 0, R.style.Neo_Body);
        list.setText(sb);
        list.setTextSize(14);
        box.addView(title);
        box.addView(meta);
        box.addView(list);
        if (!none) Neo.onFill(box);
        box.setOnClickListener(v -> {
            if (none) pickItems("", items);
            else manage(heir, items);
        });
        box.setContentDescription((none ? "Belum ditentukan, " : "Untuk " + heir + ", ") + items.size()
                + " barang. Ketuk untuk mengatur.");
        return box;
    }

    private void manage(String heir, List<Item> items) {
        new NeoSheet(this, "Untuk " + heir)
                .addButton("Tambah barang untuk " + heir, 0, () -> pickItems(heir, null))
                .addButton("Ganti nama penerima", 1, () -> rename(heir, items))
                .addButton("Kosongkan penerima ini", 2, () -> {
                    List<Long> ids = ids(items);
                    Repo.get(this).setHeir(ids, "");
                    toast(ids.size() + " barang kembali belum ditentukan");
                    rebuild();
                })
                .addButton("Tutup", 1, null)
                .show();
    }

    private void rename(String heir, List<Item> items) {
        NeoSheet s = new NeoSheet(this, "Ganti nama penerima");
        EditText name = nameField(heir);
        s.body().addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.addButton("Simpan", 0, () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) return;
            Repo.get(this).setHeir(ids(items), n);
            rebuild();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /** Pilih atau ketik nama penerima, lalu pilih barangnya. */
    private void pickHeir() {
        NeoSheet s = new NeoSheet(this, "Untuk siapa?");
        EditText name = nameField("");
        s.body().addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        List<String[]> known = Repo.get(this).heirs();
        if (!known.isEmpty()) {
            FlowLayout chips = new FlowLayout(this);
            for (String[] k : known) {
                chips.addView(Ui.chip(this, k[0], false, v -> {
                    name.setText(k[0]);
                    name.setSelection(k[0].length());
                }));
            }
            s.body().addView(chips);
        }
        s.addButton("Pilih barangnya", 0, () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                toast("Tulis nama penerimanya dulu");
                return;
            }
            pickItems(n, null);
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    /**
     * Daftar barang untuk dicentang. [heir] kosong berarti penerimanya dipilih setelah barangnya.
     * [only] membatasi pilihan, null berarti semua barang dimiliki.
     */
    private void pickItems(String heir, List<Item> only) {
        List<Item> all = only != null ? only : Repo.get(this).items(0, Models.S_OWNED, null, Repo.SORT_NAME);
        Set<Long> picked = new LinkedHashSet<>();
        for (Item it : all) if (!heir.isEmpty() && heir.equalsIgnoreCase(it.heir)) picked.add(it.id);
        NeoSheet s = new NeoSheet(this, heir.isEmpty() ? "Pilih barang" : "Barang untuk " + heir);
        for (Item it : all) {
            TextView chip = Ui.chip(this, it.name + (it.heir.isEmpty() || it.heir.equalsIgnoreCase(heir) ? ""
                    : " · " + it.heir), picked.contains(it.id), null);
            chip.setOnClickListener(v -> {
                if (picked.remove(it.id)) chip.setSelected(false);
                else {
                    picked.add(it.id);
                    chip.setSelected(true);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            s.body().addView(chip, lp);
        }
        s.addButton(heir.isEmpty() ? "Lanjut pilih penerima" : "Simpan", 0, () -> {
            if (heir.isEmpty()) {
                if (picked.isEmpty()) return;
                askName(new ArrayList<>(picked));
                return;
            }
            Repo repo = Repo.get(this);
            List<Long> drop = new ArrayList<>();
            for (Item it : all) if (heir.equalsIgnoreCase(it.heir) && !picked.contains(it.id)) drop.add(it.id);
            repo.setHeir(drop, "");
            int n = repo.setHeir(picked, heir);
            toast(n + " barang untuk " + heir);
            rebuild();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    private void askName(List<Long> ids) {
        NeoSheet s = new NeoSheet(this, "Untuk siapa?");
        EditText name = nameField("");
        s.body().addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        s.addButton("Simpan", 0, () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) return;
            Repo.get(this).setHeir(ids, n);
            toast(ids.size() + " barang untuk " + n);
            rebuild();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }

    private EditText nameField(String value) {
        EditText e = new EditText(this, null, 0, R.style.Neo_Input);
        e.setHint("Nama penerima, misalnya Adik");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setText(value);
        return e;
    }

    private static List<Long> ids(List<Item> items) {
        List<Long> out = new ArrayList<>();
        for (Item it : items) out.add(it.id);
        return out;
    }

    private void pdfSheet() {
        boolean hidden = Prefs.hideValue(this);
        new NeoSheet(this, "PDF rencana pewarisan")
                .addButton("Dengan nilai barang", hidden ? 1 : 0, () -> sharePdf(true))
                .addButton("Tanpa angka rupiah", hidden ? 0 : 1, () -> sharePdf(false))
                .show();
    }

    private void sharePdf(boolean withMoney) {
        toast("Menyiapkan PDF…");
        new Thread(() -> {
            try {
                File dir = new File(getCacheDir(), "share");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, "rencana_pewarisan.pdf");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    HeirPdf.write(this, out, withMoney);
                }
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        CardShare.shareFile(this, f, "application/pdf", "Rencana pewarisan koleksi", "Bagikan PDF");
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membuat PDF"));
            }
        }).start();
    }
}
