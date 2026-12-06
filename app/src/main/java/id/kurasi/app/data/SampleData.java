package id.kurasi.app.data;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.SetDef;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Prefs;

/** Koleksi bawaan dan data contoh untuk demo. */
public final class SampleData {
    private SampleData() {}

    private static final long DAY = 24L * 3600 * 1000;

    /** Buat koleksi bawaan (Sneakers, Buku, Tanaman, Vinyl) saat aplikasi pertama dibuka. */
    public static void ensureDefaults(Context c) {
        if (!Prefs.isFirstRun(c)) return;
        Repo repo = Repo.get(c);
        if (repo.collections().isEmpty()) {
            for (String key : new String[]{"SNEAKERS", "BUKU", "TANAMAN", "VINYL"}) {
                repo.saveCollection(Templates.build(key));
            }
        }
        Prefs.setSeeded(c);
    }

    private static long collectionId(Repo repo, String key) {
        for (Collection col : repo.collections()) if (key.equals(col.template)) return col.id;
        return repo.saveCollection(Templates.build(key));
    }

    private static long fieldId(Repo repo, long collectionId, String name) {
        for (Models.FieldDef f : repo.fieldsOf(collectionId)) if (f.name.equals(name)) return f.id;
        return 0;
    }

    /**
     * Salin foto contoh dari assets/sample ke folder foto, supaya bisa diubah dan dihapus seperti foto biasa.
     * Kalau gagal, item tetap dibuat tanpa foto.
     */
    private static String samplePhoto(Context c, String asset) {
        File out = ImageStore.newPhotoFile(c);
        try (InputStream in = c.getAssets().open("sample/" + asset + ".jpg");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            return out.getAbsolutePath();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return "";
        }
    }

    private static Item make(Context c, Repo repo, String photo, String key, String name, long price, String cond,
                             int daysAgo, String status, String... fieldPairs) {
        Item it = new Item();
        it.collectionId = collectionId(repo, key);
        it.name = name;
        it.photo = samplePhoto(c, photo);
        it.price = price;
        it.condition = cond;
        it.status = status;
        it.acquiredAt = System.currentTimeMillis() - daysAgo * DAY;
        for (int i = 0; i + 1 < fieldPairs.length; i += 2) {
            long fid = fieldId(repo, it.collectionId, fieldPairs[i]);
            if (fid != 0) it.values.put(fid, fieldPairs[i + 1]);
        }
        return it;
    }

    /**
     * Isi aplikasi dengan data contoh. Kalau data contoh sudah ada (dikenali dari set "Seri Dune"),
     * tidak menambah lagi supaya binder tidak penuh item ganda. Mengembalikan true kalau data ditambahkan.
     */
    public static boolean load(Context c) {
        Repo repo = Repo.get(c);
        for (SetDef s : repo.sets()) if ("Seri Dune".equals(s.name)) return false;

        SetDef dune = new SetDef();
        dune.name = "Seri Dune";
        dune.targetCount = 6;
        repo.saveSet(dune);
        SetDef aj = new SetDef();
        aj.name = "Air Jordan 1, semua warna";
        aj.targetCount = 12;
        repo.saveSet(aj);

        Item a = make(c, repo, "air_jordan_1",
                "SNEAKERS", "Air Jordan 1 Retro High", 2_850_000, "BARU", 12, Models.S_OWNED,
                "Ukuran", "42", "Merek", "Nike", "Warna", "Chicago");
        a.setId = aj.id;
        repo.saveItem(a);
        Item nb = make(c, repo, "new_balance_550",
                "SNEAKERS", "New Balance 550", 1_900_000, "MULUS", 75, Models.S_OWNED,
                "Ukuran", "42", "Merek", "New Balance", "Warna", "Putih merah marun");
        repo.saveItem(nb);
        // beberapa barang diberi riwayat nilai, supaya Analitik punya contoh yang naik dan yang turun
        repo.addValue(nb.id, 1_550_000, System.currentTimeMillis() - 20 * DAY);
        repo.saveItem(make(c, repo, "converse_chuck_70",
                "SNEAKERS", "Converse Chuck 70", 850_000, "BEKAS", 150, Models.S_OWNED,
                "Ukuran", "41", "Merek", "Converse", "Warna", "Hitam"));

        Item w1 = make(c, repo, "asics_gel_kayano_14",
                "SNEAKERS", "Asics Gel-Kayano 14", 2_020_000, "BARU", 3, Models.S_WISHLIST,
                "Ukuran", "42", "Merek", "Asics");
        w1.targetPrice = 2_200_000;
        repo.saveItem(w1);

        Item d1 = make(c, repo, "dune", "BUKU", "Dune, cetakan pertama", 1_200_000, "BAGUS", 120, Models.S_OWNED,
                "Penulis", "Frank Herbert", "Penerbit", "Chilton", "Tahun", "1965");
        d1.setId = dune.id;
        repo.saveItem(d1);
        repo.addValue(d1.id, 1_450_000, System.currentTimeMillis() - 45 * DAY);
        Item d2 = make(c, repo, "dune_messiah", "BUKU", "Dune Messiah", 180_000, "BAGUS", 118, Models.S_OWNED,
                "Penulis", "Frank Herbert", "Tahun", "1969");
        d2.setId = dune.id;
        repo.saveItem(d2);
        Item d3 = make(c, repo, "children_of_dune", "BUKU", "Children of Dune", 160_000, "BAGUS", 100, Models.S_OWNED,
                "Penulis", "Frank Herbert", "Tahun", "1976");
        d3.setId = dune.id;
        repo.saveItem(d3);
        repo.saveItem(make(c, repo, "laskar_pelangi", "BUKU", "Laskar Pelangi", 90_000, "BAGUS", 200, Models.S_OWNED,
                "Penulis", "Andrea Hirata", "Tahun", "2005"));

        repo.saveItem(make(c, repo, "monstera", "TANAMAN", "Monstera Deliciosa", 120_000, "BAGUS", 60, Models.S_OWNED,
                "Lokasi", "Ruang tamu", "Jadwal siram", "3 hari"));
        repo.saveItem(make(c, repo, "sansevieria", "TANAMAN", "Sansevieria", 65_000, "BAGUS", 30, Models.S_OWNED,
                "Lokasi", "Kamar", "Jadwal siram", "Mingguan"));

        Item kob = make(c, repo, "kind_of_blue",
                "VINYL", "Kind of Blue, pressing 1959", 3_400_000, "BAGUS", 58, Models.S_OWNED,
                "Artis", "Miles Davis", "Tahun", "1959", "Pressing", "Columbia 6-eye");
        repo.saveItem(kob);
        repo.addValue(kob.id, 3_750_000, System.currentTimeMillis() - 10 * DAY);
        Item w2 = make(c, repo, "blue_note",
                "VINYL", "Blue Note, pressing 1957", 1_100_000, "BAGUS", 2, Models.S_WISHLIST,
                "Artis", "Art Blakey", "Tahun", "1957");
        w2.targetPrice = 900_000;
        repo.saveItem(w2);

        Item cam = make(c, repo, "canon_ae1", "KAMERA", "Canon AE-1 Program", 3_100_000, "MULUS", 160, Models.S_OWNED,
                "Merek", "Canon", "Tipe film", "35mm", "Tahun", "1981");
        cam.store = "Toko Kamera Klasik";
        cam.warrantyUntil = System.currentTimeMillis() + 41 * DAY;
        repo.saveItem(cam);
        repo.addValue(cam.id, 3_300_000, System.currentTimeMillis() - 120 * DAY);
        repo.addValue(cam.id, 3_500_000, System.currentTimeMillis() - 80 * DAY);
        repo.addValue(cam.id, 3_700_000, System.currentTimeMillis() - 40 * DAY);
        repo.addValue(cam.id, 3_900_000, System.currentTimeMillis() - 5 * DAY);

        Item w3 = make(c, repo, "nikon_fm2", "KAMERA", "Nikon FM2", 4_800_000, "MULUS", 1, Models.S_WISHLIST,
                "Merek", "Nikon", "Tahun", "1982");
        w3.targetPrice = 4_000_000;
        repo.saveItem(w3);

        Prefs.setSeeded(c);
        return true;
    }

    /** Hapus semua data (koleksi, item, set). Berkas fotonya dibersihkan saat aplikasi dibuka berikutnya. */
    public static void clearAll(Context c) {
        Repo repo = Repo.get(c);
        for (Collection col : repo.collections()) repo.deleteCollection(col.id);
        List<SetDef> sets = repo.sets();
        for (SetDef s : sets) repo.deleteSet(s.id);
        for (id.kurasi.app.data.Models.Smart s : repo.smartFilters()) repo.deleteSmartFilter(s.id);
        repo.clearBorrowed();
        Prefs.clearAudit(c);
    }

    /** Dipakai di daftar: peta id koleksi ke nama untuk menampilkan label cepat. */
    public static Map<Long, String> collectionNames(Repo repo) {
        Map<Long, String> m = new HashMap<>();
        for (Collection col : repo.collections()) m.put(col.id, col.name);
        return m;
    }
}
