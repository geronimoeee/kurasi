package id.kurasi.app.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Doc;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.Docs;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;

/** Dokumen terlampir pada barang (sertifikat keaslian, buku manual, kartu garansi): daftar, buka, dan hapus. */
final class DocSheet {
    private DocSheet() {}

    /** Jenis berkas yang ditawarkan pemilih dokumen. */
    static final String[] MIME_TYPES = {"application/pdf", "image/*"};

    /** Daftar dokumen. [pick] membuka pemilih berkas milik layar pemanggil; [after] dipanggil saat sheet ditutup. */
    static void list(Activity a, Item item, Runnable pick, Runnable after) {
        NeoSheet s = new NeoSheet(a, "Dokumen");
        fill(a, s, item, pick);
        s.onDismiss(after);
        s.show();
    }

    private static void fill(Activity a, NeoSheet s, Item item, Runnable pick) {
        LinearLayout body = s.body();
        body.removeAllViews();
        List<Doc> docs = Repo.get(a).docsOf(item.id);
        TextView info = new TextView(a, null, 0, R.style.Neo_Body);
        info.setTextSize(14);
        info.setText(docs.isEmpty() ? "Belum ada dokumen. Lampirkan PDF atau foto sertifikat keaslian, buku manual, "
                + "atau kartu garansi supaya selalu ada di kartunya." : docs.size() + " dokumen. Ketuk untuk membuka.");
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        il.bottomMargin = Neo.dp(a, 10);
        body.addView(info, il);
        for (Doc d : docs) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Neo.flat(a, Neo.PAPER, 14));
            row.setPadding(Neo.dp(a, 12), Neo.dp(a, 10), Neo.dp(a, 12), Neo.dp(a, 10));
            TextView tag = new TextView(a, null, 0, R.style.Neo_Mono);
            tag.setText(Docs.KIND_PDF.equals(d.kind) ? "PDF" : "FOTO");
            tag.setBackground(Neo.flat(a, Docs.KIND_PDF.equals(d.kind) ? Neo.PINK : Neo.CYAN, 8));
            tag.setTextColor(Neo.ON_FILL);
            tag.setPadding(Neo.dp(a, 8), Neo.dp(a, 4), Neo.dp(a, 8), Neo.dp(a, 4));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.setMarginEnd(Neo.dp(a, 10));
            row.addView(tag, tl);
            LinearLayout info2 = new LinearLayout(a);
            info2.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(a, null, 0, R.style.Neo_Body);
            name.setText(d.name);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView meta = new TextView(a, null, 0, R.style.Neo_Label);
            File f = new File(d.path);
            meta.setText((Fmt.date(d.addedAt) + (f.isFile() ? " · " + Docs.sizeText(f.length()) : " · BERKAS HILANG"))
                    .toUpperCase(Locale.ROOT));
            info2.addView(name);
            info2.addView(meta);
            row.addView(info2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.setContentDescription(d.name + ", " + (Docs.KIND_PDF.equals(d.kind) ? "PDF" : "foto") + ". "
                    + "Ketuk untuk membuka, tahan untuk menghapus.");
            row.setOnClickListener(v -> open(a, d));
            row.setOnLongClickListener(v -> {
                new NeoSheet(a, "Hapus dokumen ini?")
                        .addButton("Hapus", 2, () -> {
                            Repo.get(a).deleteDoc(d.id);
                            fill(a, s, item, pick);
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
        if (!docs.isEmpty()) {
            TextView hint = new TextView(a, null, 0, R.style.Neo_Label);
            hint.setText("Tahan satu dokumen untuk menghapusnya.");
            body.addView(hint);
        }
        body.addView(Ui.button(a, "Lampirkan dokumen", 0, v -> {
            if (docs.size() >= Docs.MAX_PER_ITEM) {
                Toast.makeText(a, "Paling banyak " + Docs.MAX_PER_ITEM + " dokumen per barang", Toast.LENGTH_SHORT)
                        .show();
                return;
            }
            s.dismiss();
            pick.run();
        }), Ui.fullWidth(a, 54, 14));
    }

    /** Buka dokumen di aplikasi lain (pembaca PDF atau galeri). */
    private static void open(Context c, Doc d) {
        File f = new File(d.path);
        if (!f.isFile()) {
            Toast.makeText(c, "Berkasnya sudah tidak ada di HP ini", Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", f);
        Intent view = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, Docs.KIND_PDF.equals(d.kind) ? "application/pdf" : "image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            c.startActivity(Intent.createChooser(view, d.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, Docs.KIND_PDF.equals(d.kind) ? "Belum ada aplikasi pembuka PDF di HP ini"
                    : "Belum ada aplikasi untuk membuka foto", Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Salin berkas pilihan pengguna ke penyimpanan aplikasi dan catat sebagai dokumen [item]. Berjalan di thread
     * latar; hasilnya diberitahukan lewat toast, lalu [after] dipanggil kalau berhasil.
     */
    static void importUri(Activity a, Item item, Uri uri, Runnable after) {
        Context app = a.getApplicationContext();
        Toast.makeText(a, "Menyalin dokumen…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = null;
            try {
                add(app, item.id, uri);
            } catch (IOException e) {
                error = e.getMessage() == null || e.getMessage().isEmpty() ? "Dokumen gagal disalin" : e.getMessage();
            } catch (RuntimeException e) {
                error = "Dokumen gagal disalin";
            }
            String result = error;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Toast.makeText(a, result == null ? "Dokumen dilampirkan" : result, Toast.LENGTH_SHORT).show();
                if (result == null && after != null) after.run();
            });
        }).start();
    }

    /** Inti penyalinan, terpisah dari layar supaya mudah dibaca. Melempar IOException berpesan untuk pengguna. */
    private static void add(Context c, long itemId, Uri uri) throws IOException {
        Repo repo = Repo.get(c);
        if (repo.docCount(itemId) >= Docs.MAX_PER_ITEM) {
            throw new IOException("Paling banyak " + Docs.MAX_PER_ITEM + " dokumen per barang");
        }
        String name = "", mime = c.getContentResolver().getType(uri);
        long size = -1;
        try (Cursor q = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE}, null, null, null)) {
            if (q != null && q.moveToFirst()) {
                if (!q.isNull(0)) name = q.getString(0);
                if (!q.isNull(1)) size = q.getLong(1);
            }
        } catch (RuntimeException ignored) {
            // penyedia berkas yang tidak mau memberi nama: dipakai nama bawaan
        }
        String kind = Docs.kindOf(mime, name);
        if (kind == null) throw new IOException("Hanya PDF atau foto yang bisa dilampirkan");
        if (size > Docs.MAX_BYTES) throw new IOException("Dokumen terlalu besar, paling besar 25 MB");

        String path;
        if (Docs.KIND_IMAGE.equals(kind)) {
            path = ImageStore.importUri(c, uri);
        } else {
            File dst = ImageStore.newFile(c, "pdf");
            try {
                copyPdf(c, uri, dst);
            } catch (IOException | RuntimeException e) {
                //noinspection ResultOfMethodCallIgnored
                dst.delete();
                throw e;
            }
            path = dst.getAbsolutePath();
        }
        try {
            repo.addDoc(itemId, Docs.displayName(name), path, kind, System.currentTimeMillis());
        } catch (RuntimeException e) {
            // barangnya terhapus selagi menyalin: jangan tinggalkan berkas yatim
            //noinspection ResultOfMethodCallIgnored
            new File(path).delete();
            throw new IOException("Barangnya sudah tidak ada");
        }
    }

    /** Salin PDF dan pastikan isinya memang PDF serta tidak melebihi batas ukuran. */
    private static void copyPdf(Context c, Uri uri, File dst) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new IOException("Berkas tidak bisa dibuka");
            byte[] buf = new byte[16 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > Docs.MAX_BYTES) throw new IOException("Dokumen terlalu besar, paling besar 25 MB");
                out.write(buf, 0, n);
            }
        }
        byte[] head = new byte[5];
        try (InputStream in = new FileInputStream(dst)) {
            int got = 0, r;
            while (got < head.length && (r = in.read(head, got, head.length - got)) > 0) got += r;
            if (got < head.length || head[0] != '%' || head[1] != 'P' || head[2] != 'D' || head[3] != 'F') {
                throw new IOException("Berkasnya bukan PDF yang valid");
            }
        }
    }
}
