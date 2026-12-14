package id.kurasi.app.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;

/** Tempat sampah: buang, pulihkan, dan hapus permanen. */
class TrashRepo extends ValueRepo {
    TrashRepo(Context c) {
        super(c);
    }

    /**
     * Pindahkan item beserta detail, riwayat nilai, pinjaman, dan fotonya ke tempat sampah. Mengembalikan id isi
     * sampahnya, dipakai untuk mengurungkan.
     */
    public List<Long> trashItems(java.util.Collection<Long> ids) {
        SQLiteDatabase d = w();
        List<Long> out = new ArrayList<>();
        d.beginTransaction();
        try {
            for (long id : ids) {
                long trashId = TrashBin.put(d, id, System.currentTimeMillis());
                if (trashId > 0) out.add(trashId);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return out;
    }

    public List<Long> trashItem(long id) {
        return trashItems(java.util.Collections.singletonList(id));
    }

    public List<Models.Trash> trash() {
        return TrashBin.list(r());
    }

    public int trashCount() {
        return countRows("trash");
    }

    /** Pulihkan dari tempat sampah. Mengembalikan id item, atau 0 kalau isinya tidak ada atau rusak. */
    public long restoreTrash(long trashId) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            long itemId = TrashBin.take(d, trashId);
            if (itemId > 0) {
                closeStrayLoans(d);
                d.setTransactionSuccessful();
            }
            return itemId;
        } catch (org.json.JSONException e) {
            return 0;
        } finally {
            d.endTransaction();
        }
    }

    public void deleteTrash(long trashId) {
        w().delete("trash", "_id=?", new String[]{"" + trashId});
    }

    public void emptyTrash() {
        w().delete("trash", null, null);
    }

    /** Buang isi tempat sampah yang sudah lewat masa simpannya. */
    public void purgeTrash(long now) {
        w().delete("trash", "deleted_at<=?", new String[]{"" + (now - TrashRule.KEEP)});
    }
}
