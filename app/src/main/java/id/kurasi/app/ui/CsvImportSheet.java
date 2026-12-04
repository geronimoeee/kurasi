package id.kurasi.app.ui;

import android.app.Activity;
import android.net.Uri;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.CsvImport;
import id.kurasi.app.widget.KurasiWidget;

/** Pratinjau dan jalannya impor CSV dari Pengaturan. */
final class CsvImportSheet {
    private CsvImportSheet() {}

    /** Berkas lebih besar dari ini hampir pasti bukan daftar barang. */
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    static void open(Activity a, Uri uri) {
        new Thread(() -> {
            String text = null;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_BYTES) break;
                    }
                    if (out.size() <= MAX_BYTES) text = out.toString(StandardCharsets.UTF_8.name());
                }
            } catch (Exception ignored) {
                // ditangani di bawah sebagai berkas yang tidak terbaca
            }
            CsvImport.Result res = text == null ? null : CsvImport.read(text, TimeZone.getDefault());
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (res == null) {
                    toast(a, "Berkas tidak bisa dibaca atau terlalu besar");
                } else if (!res.hasName) {
                    info(a, "Kolom nama tidak ditemukan", "Baris pertama CSV harus berisi judul kolom, salah satunya "
                            + "\"nama\". Kolom lain yang dikenali: koleksi, status, kondisi, harga_beli, nilai_sekarang, "
                            + "tanggal_beli, catatan, lokasi_simpan, barcode, tag, kedaluwarsa, hadiah_dari.");
                } else if (res.rows.isEmpty()) {
                    toast(a, "Tidak ada baris barang di berkas ini");
                } else {
                    preview(a, res);
                }
            });
        }).start();
    }

    private static void preview(Activity a, CsvImport.Result res) {
        Repo repo = Repo.get(a);
        List<Collection> cols = repo.collections();
        if (cols.isEmpty()) {
            toast(a, "Buat koleksi dulu sebelum mengimpor");
            return;
        }
        int matched = 0;
        for (CsvImport.Row r : res.rows) if (find(cols, r.collection) != null) matched++;
        long[] fallback = {cols.get(0).id};
        boolean[] skipSame = {true};

        NeoSheet s = new NeoSheet(a, "Impor CSV");
        TextView summary = new TextView(a, null, 0, R.style.Neo_Body);
        StringBuilder sb = new StringBuilder(res.rows.size() + " barang terbaca.");
        if (matched > 0) sb.append(" ").append(matched).append(" masuk ke koleksi yang namanya sama dengan kolom koleksi.");
        if (res.skipped > 0) sb.append(" ").append(res.skipped).append(" baris tanpa nama dilewati.");
        if (res.cut > 0) sb.append(" ").append(res.cut).append(" baris terakhir tidak dibaca (batas ")
                .append(CsvImport.MAX_ROWS).append(").");
        summary.setText(sb);
        summary.setTextSize(14);
        s.body().addView(summary);

        if (matched < res.rows.size()) {
            s.body().addView(Ui.label(a, (res.rows.size() - matched) + " barang lainnya masuk ke"));
            FlowLayout row = new FlowLayout(a);
            List<TextView> chips = new ArrayList<>();
            for (Collection c : cols) {
                TextView chip = Ui.chip(a, c.name, c.id == fallback[0], null);
                chip.setOnClickListener(v -> {
                    fallback[0] = c.id;
                    for (TextView t : chips) t.setSelected(t == chip);
                });
                chips.add(chip);
                row.addView(chip);
            }
            s.body().addView(row);
        }
        s.body().addView(Ui.label(a, "Nama kembar"));
        FlowLayout dup = new FlowLayout(a);
        TextView skip = Ui.chip(a, "Lewati yang namanya sudah ada", true, null);
        skip.setOnClickListener(v -> {
            skipSame[0] = !skipSame[0];
            skip.setSelected(skipSame[0]);
        });
        dup.addView(skip);
        s.body().addView(dup);

        s.addButton("Impor " + res.rows.size() + " barang", 0, () -> run(a, res, fallback[0], skipSame[0]));
        s.addButton("Batal", 1, null);
        s.show();
    }

    private static Collection find(List<Collection> cols, String name) {
        if (name == null || name.trim().isEmpty()) return null;
        for (Collection c : cols) if (c.name.trim().equalsIgnoreCase(name.trim())) return c;
        return null;
    }

    private static void run(Activity a, CsvImport.Result res, long fallbackId, boolean skipSame) {
        Toast.makeText(a, "Mengimpor...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Repo repo = Repo.get(a);
            List<Collection> cols = repo.collections();
            Collection fallback = null;
            for (Collection c : cols) if (c.id == fallbackId) fallback = c;
            if (fallback == null) fallback = cols.get(0);
            List<Item> items = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            int skipped = 0;
            for (CsvImport.Row r : res.rows) {
                Collection col = find(cols, r.collection);
                if (col == null) col = fallback;
                String key = col.id + "|" + r.name.trim().toLowerCase(Locale.ROOT);
                if (skipSame && (seen.contains(key) || repo.sameName(col.id, r.name) != null)) {
                    skipped++;
                    continue;
                }
                seen.add(key);
                items.add(CsvImport.toItem(r, col));
            }
            int saved;
            try {
                saved = repo.saveAll(items);
            } catch (RuntimeException e) {
                saved = -1;
            }
            int done = saved, left = skipped;
            a.runOnUiThread(() -> {
                KurasiWidget.refresh(a);
                if (done < 0) {
                    toast(a, "Impor gagal, tidak ada yang disimpan");
                } else {
                    info(a, "Impor selesai", done + " barang ditambahkan"
                            + (left > 0 ? ", " + left + " dilewati karena namanya sudah ada." : ".")
                            + " Foto belum ada; tambahkan dari tiap kartu.");
                }
            });
        }).start();
    }

    private static void info(Activity a, String title, String message) {
        TextView t = new TextView(a, null, 0, R.style.Neo_Body);
        t.setText(message);
        t.setTextSize(14);
        NeoSheet s = new NeoSheet(a, title);
        s.body().addView(t);
        s.addButton("Oke", 0, null);
        s.show();
    }

    private static void toast(Activity a, String text) {
        Toast.makeText(a, text, Toast.LENGTH_LONG).show();
    }
}
