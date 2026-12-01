package id.kurasi.app.data;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.Models.Item;

/**
 * Susunan foto satu item: satu sampul (items.photo, yang tampil di kartu) dan foto tambahan. Selama ada foto
 * tambahan, sampul tidak pernah kosong.
 */
public final class ItemPhotos {
    private ItemPhotos() {}

    /** Paling banyak foto per item, sampul ikut dihitung. */
    public static final int MAX = 8;

    /** Semua foto, sampul paling depan. */
    public static List<String> all(Item it) {
        List<String> out = new ArrayList<>();
        if (!it.photo.isEmpty()) out.add(it.photo);
        if (it.morePhotos != null) out.addAll(it.morePhotos);
        return out;
    }

    /** Berapa foto lagi yang bisa ditambahkan. */
    public static int room(Item it) {
        return Math.max(0, MAX - all(it).size());
    }

    /** Tambah foto; menjadi sampul kalau belum ada sampul. False kalau sudah penuh. */
    public static boolean add(Item it, String path) {
        if (room(it) == 0) return false;
        if (it.photo.isEmpty()) it.photo = path;
        else {
            if (it.morePhotos == null) it.morePhotos = new ArrayList<>();
            it.morePhotos.add(path);
        }
        return true;
    }

    /** Buang sampul; foto tambahan pertama naik menggantikannya. */
    public static void removeCover(Item it) {
        it.photo = it.morePhotos == null || it.morePhotos.isEmpty() ? "" : it.morePhotos.remove(0);
    }

    /** Tukar foto tambahan ke-[index] dengan sampul. */
    public static void makeCover(Item it, int index) {
        String chosen = it.morePhotos.get(index);
        if (it.photo.isEmpty()) it.morePhotos.remove(index);
        else it.morePhotos.set(index, it.photo);
        it.photo = chosen;
    }
}
