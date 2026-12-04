package id.kurasi.app.ui;

import android.content.Intent;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Neo;

/** Barang disimpan di mana saja: daftar lokasi simpan dan isinya. */
public class LocationsActivity extends ScrollScreenActivity {
    /** Lokasi yang sedang dibuka, null kalau semua tertutup. */
    private String open;

    @Override
    protected String screenTitle() {
        return "Lokasi simpan";
    }

    @Override
    protected void build() {
        Repo repo = Repo.get(this);
        List<String[]> places = repo.locations();
        if (places.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Neo_Body);
            none.setText("Belum ada lokasi simpan. Isi Lokasi simpan saat mengubah barang, misalnya Rak buku atas "
                    + "atau Kotak sepatu 2. Setelah itu barang bisa dicari dari lokasinya di Binder.");
            none.setTextSize(14);
            content.addView(none, wrapTop(16));
            return;
        }
        TextView hint = new TextView(this, null, 0, R.style.Neo_Label);
        hint.setText((places.size() + " lokasi · ketuk untuk melihat isinya").toUpperCase(Locale.ROOT));
        content.addView(hint, wrapTop(16));

        boolean found = false;
        for (String[] p : places) if (p[0].equalsIgnoreCase(open)) found = true;
        if (!found) open = null;

        for (String[] p : places) {
            String place = p[0];
            boolean expanded = place.equalsIgnoreCase(open);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Neo.flat(this, expanded ? Neo.ACCENT : Neo.PAPER, 16));
            box.setPadding(dp(14), dp(12), dp(10), dp(12));

            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setBaselineAligned(false);
            TextView name = new TextView(this, null, 0, R.style.Neo_Body);
            name.setText(place);
            name.setTextSize(16);
            if (expanded) name.setTextColor(Neo.ON_FILL);
            head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView count = new TextView(this, null, 0, R.style.Neo_Mono);
            count.setText(p[1] + " BARANG");
            count.setTextSize(11);
            count.setTextColor(expanded ? Neo.MUTED_ON_FILL : Neo.MUTED);
            head.addView(count);
            box.addView(head);
            box.setOnClickListener(v -> {
                open = expanded ? null : place;
                rebuild();
            });

            if (expanded) {
                for (Item it : repo.itemsAt(place)) {
                    LinearLayout row = new LinearLayout(this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setBaselineAligned(false);
                    row.setBackground(Neo.flat(this, Neo.PAPER, 12));
                    row.setPadding(dp(6), dp(6), dp(10), dp(6));
                    row.addView(Ui.thumb(this, it.photo), new LinearLayout.LayoutParams(dp(44), dp(44)));
                    LinearLayout info = new LinearLayout(this);
                    info.setOrientation(LinearLayout.VERTICAL);
                    TextView n = new TextView(this, null, 0, R.style.Neo_Body);
                    n.setText(it.name);
                    n.setTextSize(14);
                    n.setMaxLines(2);
                    n.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    info.addView(n);
                    TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
                    meta.setText((it.collectionName + (it.loaned ? " · sedang dipinjam" : "")).toUpperCase(Locale.ROOT));
                    meta.setTextSize(10);
                    info.addView(meta);
                    LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                    il.setMarginStart(dp(10));
                    row.addView(info, il);
                    row.setOnClickListener(v -> startActivity(new Intent(this, CardActivity.class).putExtra("id", it.id)));
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
                    rl.topMargin = dp(8);
                    box.addView(row, rl);
                }
                id.kurasi.app.ui.view.FlowLayout actions = new id.kurasi.app.ui.view.FlowLayout(this);
                actions.addView(Ui.chip(this, "Label QR", false, v -> label(place)));
                actions.addView(Ui.chip(this, "Ganti nama lokasi", false, v -> rename(place)));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                cl.topMargin = dp(10);
                box.addView(actions, cl);
            }
            content.addView(box, wrapTop(10));
        }
    }

    /** Dokumen cetak dibiarkan terbuka sampai layar ditutup, karena layanan cetak membacanya belakangan. */
    private android.graphics.pdf.PdfDocument printing;

    /** Label QR untuk ditempel di rak atau kotak; dipindai dari tab Scan untuk melihat isinya. */
    private void label(String place) {
        NeoSheet s = new NeoSheet(this, "Label lokasi");
        android.graphics.Bitmap bmp = id.kurasi.app.util.LocationLabel.bitmap(place);
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setImageBitmap(bmp);
        img.setAdjustViewBounds(true);
        img.setContentDescription("Label QR lokasi " + place);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT);
        il.gravity = Gravity.CENTER_HORIZONTAL;
        s.body().addView(img, il);
        TextView note = new TextView(this, null, 0, R.style.Neo_Label);
        note.setText("TEMPEL DI RAK ATAU KOTAKNYA. SCAN DARI TAB SCAN UNTUK MELIHAT ISINYA.");
        note.setTextSize(10);
        s.body().addView(note, wrapTop(10));
        s.addButton("Bagikan gambar", 0, () -> CardShare.sharePng(this, bmp, "label_lokasi.png",
                "Label lokasi " + place, "Bagikan label"));
        s.addButton("Cetak", 1, () -> {
            if (printing != null) printing.close();
            printing = id.kurasi.app.util.LocationLabel.pdf(place);
            android.print.PrintManager pm = (android.print.PrintManager) getSystemService(PRINT_SERVICE);
            pm.print("Label " + place, id.kurasi.app.util.LabelPdf.printAdapter(printing, "Label " + place), null);
        });
        s.addButton("Tutup", 1, null);
        s.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (printing != null) printing.close();
    }

    private void rename(String place) {
        NeoSheet s = new NeoSheet(this, "Ganti nama lokasi");
        EditText name = new EditText(this, null, 0, R.style.Neo_Input);
        name.setText(place);
        name.setSelection(place.length());
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        s.body().addView(Ui.label(this, "Nama baru"));
        s.body().addView(name);
        TextView note = new TextView(this, null, 0, R.style.Neo_Label);
        note.setText("SEMUA BARANG DI LOKASI INI IKUT PINDAH NAMA. KOSONGKAN UNTUK MENGHAPUS LOKASINYA.");
        note.setTextSize(10);
        s.body().addView(note, wrapTop(8));
        s.addButton("Simpan", 0, () -> {
            String to = name.getText().toString().trim();
            int moved = Repo.get(this).renameLocation(place, to);
            open = to.isEmpty() ? null : to;
            toast(to.isEmpty() ? "Lokasi " + place + " dihapus dari " + moved + " barang"
                    : moved + " barang sekarang di " + to);
            rebuild();
        });
        s.addButton("Batal", 1, null);
        s.show();
    }
}
