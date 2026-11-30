package id.kurasi.app.util;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import id.kurasi.app.data.Repo;

/**
 * Cadangan otomatis mingguan ke folder yang dipilih pengguna (Storage Access Framework). Hanya beberapa berkas
 * terbaru yang disimpan; berkas lain di folder itu tidak pernah disentuh.
 */
public final class AutoBackup {
    private AutoBackup() {}

    static final long EVERY = 7L * 24 * 3600 * 1000;
    public static final int KEEP = 3;
    private static final Pattern OURS = Pattern.compile("kurasi_otomatis_\\d{8}_\\d{6}( \\(\\d+\\))?\\.zip");

    public enum Outcome {
        /** Mati atau belum waktunya. */
        SKIPPED,
        /** Belum ada item, jadi tidak ada yang dicadangkan dan cadangan lama dibiarkan. */
        EMPTY,
        SAVED, FAILED
    }

    static boolean isDue(long now, long last) {
        // jam HP yang dimundurkan tidak boleh menunda cadangan selamanya
        return last <= 0 || now - last >= EVERY || now < last;
    }

    static String fileName(long now) {
        return "kurasi_otomatis_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date(now)) + ".zip";
    }

    /** Dari semua nama berkas di folder, yang boleh dihapus: cadangan otomatis di luar [keep] yang terbaru. */
    static List<String> oldNames(List<String> names, int keep) {
        List<String> ours = new ArrayList<>();
        for (String n : names) if (OURS.matcher(n).matches()) ours.add(n);
        // tanggal ada di nama, jadi urutan nama terbalik berarti terbaru dulu
        Collections.sort(ours, Collections.reverseOrder());
        return ours.size() <= keep ? new ArrayList<>() : new ArrayList<>(ours.subList(keep, ours.size()));
    }

    /** Jalankan di thread latar. */
    public static synchronized Outcome runIfDue(Context c) {
        if (Prefs.autoBackupFolder(c).isEmpty() || !isDue(System.currentTimeMillis(), Prefs.autoBackupAt(c))) {
            return Outcome.SKIPPED;
        }
        return run(c);
    }

    /** Cadangkan sekarang ke folder pilihan. Jalankan di thread latar. */
    public static synchronized Outcome run(Context c) {
        String folder = Prefs.autoBackupFolder(c);
        if (folder.isEmpty()) return Outcome.SKIPPED;
        if (Repo.get(c).firstItemAt() <= 0) return Outcome.EMPTY;
        long now = System.currentTimeMillis();
        ContentResolver resolver = c.getContentResolver();
        Uri file = null;
        boolean done = false;
        try {
            Uri tree = Uri.parse(folder);
            file = DocumentsContract.createDocument(resolver, root(tree), "application/zip", fileName(now));
            if (file == null) throw new IOException("Berkas tidak bisa dibuat");
            try (OutputStream out = resolver.openOutputStream(file)) {
                if (out == null) throw new IOException("Berkas tidak bisa ditulis");
                Backup.writeTo(c, out);
            }
            done = true;
        } catch (Exception e) {
            Prefs.setAutoBackupFailed(c, now);
            return Outcome.FAILED;
        } finally {
            // berkas setengah jadi tidak boleh tertinggal dan terlihat seperti cadangan yang sah
            if (!done && file != null) delete(resolver, file);
        }
        Prefs.setAutoBackupDone(c, now);
        Prefs.setLastBackup(c, now);
        prune(resolver, Uri.parse(folder));
        return Outcome.SAVED;
    }

    /** Nama folder untuk ditampilkan, kosong kalau tidak bisa dibaca. */
    public static String folderName(Context c, Uri tree) {
        try (Cursor q = c.getContentResolver().query(root(tree), new String[]{Document.COLUMN_DISPLAY_NAME},
                null, null, null)) {
            return q != null && q.moveToFirst() && q.getString(0) != null ? q.getString(0) : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static Uri root(Uri tree) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    /** Buang cadangan otomatis yang sudah lama. Gagal di sini tidak membatalkan cadangan yang baru jadi. */
    private static void prune(ContentResolver resolver, Uri tree) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree));
        Map<String, String> ids = new HashMap<>();
        try (Cursor q = resolver.query(children,
                new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (q != null && q.moveToNext()) ids.put(q.getString(1), q.getString(0));
        } catch (Exception e) {
            return;
        }
        for (String name : oldNames(new ArrayList<>(ids.keySet()), KEEP)) {
            delete(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, ids.get(name)));
        }
    }

    private static void delete(ContentResolver resolver, Uri document) {
        try {
            DocumentsContract.deleteDocument(resolver, document);
        } catch (Exception ignored) {
            // penyedia folder menolak menghapus: biarkan saja
        }
    }
}
