package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;

/**
 * Cari kartu yang foto sampulnya sama atau hampir sama dengan sebuah foto, di HP saja. Sidik tiap sampul
 * disimpan sekali di database, jadi pemeriksaan berikutnya cepat. Jalankan di thread latar.
 */
public final class SimilarPhotos {
    private SimilarPhotos() {}

    /** Sidik foto [path], null kalau berkasnya tidak bisa dibaca. */
    public static Long hash(String path) {
        Bitmap b = ImageStore.load(path, 64);
        if (b == null) return null;
        Bitmap small = Bitmap.createScaledBitmap(b, PhotoHash.W, PhotoHash.H, true);
        int[] px = new int[PhotoHash.W * PhotoHash.H];
        small.getPixels(px, 0, PhotoHash.W, 0, 0, PhotoHash.W, PhotoHash.H);
        int[] gray = new int[px.length];
        for (int i = 0; i < px.length; i++) gray[i] = PhotoHash.luma(px[i]);
        return PhotoHash.of(gray);
    }

    /** Sidik sampul dari cache, atau dihitung lalu disimpan. */
    private static Long cached(Repo repo, String path) {
        Long h = repo.photoHash(path);
        if (h != null) return h;
        h = hash(path);
        if (h != null) repo.putPhotoHash(path, h);
        return h;
    }

    /** Paling banyak [limit] kartu selain [exceptId] yang sampulnya mirip [path], yang paling mirip dulu. */
    public static List<Item> find(Context c, String path, long exceptId, int limit) {
        List<Item> out = new ArrayList<>();
        Long mine = hash(path);
        if (mine == null) return out;
        Repo repo = Repo.get(c);
        List<long[]> hits = new ArrayList<>();
        for (Object[] cover : repo.covers()) {
            long id = (Long) cover[0];
            String other = (String) cover[1];
            if (id == exceptId || other.equals(path)) continue;
            Long h = cached(repo, other);
            if (h == null) continue;
            int d = PhotoHash.distance(mine, h);
            if (d <= PhotoHash.SIMILAR) hits.add(new long[]{id, d});
        }
        Collections.sort(hits, (a, b) -> Long.compare(a[1], b[1]));
        for (long[] hit : hits) {
            Item it = repo.item(hit[0]);
            if (it != null) out.add(it);
            if (out.size() == limit) break;
        }
        return out;
    }
}
