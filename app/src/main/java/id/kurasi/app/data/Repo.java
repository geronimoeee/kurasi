package id.kurasi.app.data;

import android.content.Context;

/** Semua akses database lewat sini. Satu instance untuk seluruh aplikasi.
 * Isinya terbagi per topik, berantai: RepoBase, CollectionRepo, LoanRepo, ItemRepo, ValueRepo, TrashRepo, CareRepo, ItemDetailRepo, WishlistRepo, StatsRepo, BackupRepo, lalu Repo.
 * Kelas yang lebih bawah di rantai itu tidak bisa memanggil method kelas di atasnya.
 */
public final class Repo extends BackupRepo {
    private static Repo instance;

    private Repo(Context c) {
        super(c);
    }

    public static synchronized Repo get(Context c) {
        if (instance == null) instance = new Repo(c);
        return instance;
    }
}
