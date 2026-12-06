package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Menyimpan foto item di penyimpanan aplikasi (diperkecil) dan memuatnya dengan cache. */
public final class ImageStore {
    private ImageStore() {}

    private static final int MAX_SIDE = 1280;

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    public static File photosDir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static File newPhotoFile(Context c) {
        return new File(photosDir(c), UUID.randomUUID() + ".jpg");
    }

    /** Berkas baru di folder foto dengan akhiran [ext] tanpa titik, misalnya "png" atau "m4a". */
    public static File newFile(Context c, String ext) {
        return new File(photosDir(c), UUID.randomUUID() + "." + ext);
    }

    /** Akhiran berkas yang dipertahankan saat memulihkan cadangan; selain ini dianggap foto JPEG. */
    public static String keptExtension(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".png")) return "png";
        if (n.endsWith(".m4a")) return "m4a";
        if (n.endsWith(".pdf")) return "pdf";
        return "jpg";
    }

    /** Foto berlatar transparan (hasil hapus latar) disimpan sebagai PNG supaya transparannya tidak hilang. */
    static boolean isPng(String path) {
        return path != null && path.toLowerCase(java.util.Locale.ROOT).endsWith(".png");
    }

    /** Simpan [b] sebagai berkas PNG baru di folder foto. Jalankan di thread latar. */
    public static String savePng(Context c, Bitmap b) throws IOException {
        File dst = new File(photosDir(c), UUID.randomUUID() + ".png");
        try (OutputStream out = new FileOutputStream(dst)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return dst.getAbsolutePath();
    }

    /** Simpan [b] dengan format yang sama seperti foto [like]: PNG kalau transparan, selain itu JPEG. */
    private static String saveLike(Context c, String like, Bitmap b) throws IOException {
        if (isPng(like)) return savePng(c, b);
        File dst = newPhotoFile(c);
        try (OutputStream out = new FileOutputStream(dst)) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        return dst.getAbsolutePath();
    }

    /**
     * Salinan foto yang dipotong ke [frac] (kotak dalam pecahan 0..1 dari lebar dan tinggi foto). Berkas baru,
     * seperti rotated(...). Jalankan di thread latar.
     */
    public static String cropped(Context c, String path, android.graphics.RectF frac) throws IOException {
        Bitmap bmp = decode(path, MAX_SIDE);
        if (bmp == null) throw new IOException("Gambar tidak valid");
        int[] box = cropBox(bmp.getWidth(), bmp.getHeight(), frac.left, frac.top, frac.right, frac.bottom);
        Bitmap cut = Bitmap.createBitmap(bmp, box[0], box[1], box[2], box[3]);
        return saveLike(c, path, cut);
    }

    /** Kotak piksel {kiri, atas, lebar, tinggi} dari pecahan, selalu di dalam gambar dan paling kecil 1 piksel. */
    static int[] cropBox(int width, int height, float l, float t, float r, float b) {
        int left = Math.max(0, Math.min(width - 1, Math.round(Math.min(l, r) * width)));
        int top = Math.max(0, Math.min(height - 1, Math.round(Math.min(t, b) * height)));
        int right = Math.max(left + 1, Math.min(width, Math.round(Math.max(l, r) * width)));
        int bottom = Math.max(top + 1, Math.min(height, Math.round(Math.max(t, b) * height)));
        return new int[]{left, top, right - left, bottom - top};
    }

    /** Salin gambar dari Uri (galeri) ke penyimpanan aplikasi. Mengembalikan path file. */
    public static String importUri(Context c, Uri uri) throws IOException {
        File raw = new File(c.getCacheDir(), "import_" + UUID.randomUUID());
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(raw)) {
            if (in == null) throw new IOException("Tidak bisa membuka gambar");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        File dst = newPhotoFile(c);
        try {
            normalize(raw, dst);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            raw.delete();
        }
        return dst.getAbsolutePath();
    }

    /** Perkecil dan putar sesuai EXIF, hasilnya ditimpa ke file yang sama (untuk foto kamera). */
    public static void normalizeInPlace(File f) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        normalize(f, tmp);
        if (!f.delete() || !tmp.renameTo(f)) throw new IOException("Gagal menyimpan foto");
    }

    /**
     * Salinan foto yang diputar 90 derajat searah jarum jam. Berkas baru, supaya item lain yang memakai foto asal
     * (misalnya hasil duplikat) tidak ikut berubah. Jalankan di thread latar.
     */
    public static String rotated(Context c, String path) throws IOException {
        Bitmap bmp = decode(path, MAX_SIDE);
        if (bmp == null) throw new IOException("Gambar tidak valid");
        Matrix m = new Matrix();
        m.postRotate(90);
        Bitmap turned = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
        return saveLike(c, path, turned);
    }

    private static void normalize(File src, File dst) throws IOException {
        Bitmap bmp = decode(src.getAbsolutePath(), MAX_SIDE);
        if (bmp == null) throw new IOException("Gambar tidak valid");
        int rotation = 0;
        try {
            ExifInterface exif = new ExifInterface(src.getAbsolutePath());
            switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90: rotation = 90; break;
                case ExifInterface.ORIENTATION_ROTATE_180: rotation = 180; break;
                case ExifInterface.ORIENTATION_ROTATE_270: rotation = 270; break;
                default: break;
            }
        } catch (IOException ignored) {
        }
        if (rotation != 0) {
            Matrix m = new Matrix();
            m.postRotate(rotation);
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
        }
        try (OutputStream out = new FileOutputStream(dst)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out);
        }
    }

    /** Muat gambar dengan sisi terpanjang paling besar [maxSide] piksel. Hasil di-cache. Bisa null. */
    public static Bitmap load(String path, int maxSide) {
        Bitmap hit = cached(path, maxSide);
        if (hit != null || path == null || path.isEmpty()) return hit;
        Bitmap b = decode(path, maxSide);
        if (b != null) CACHE.put(path + "@" + maxSide, b);
        return b;
    }

    /** Gambar yang sudah ada di cache, tanpa membaca berkas. Bisa null. */
    public static Bitmap cached(String path, int maxSide) {
        return path == null || path.isEmpty() ? null : CACHE.get(path + "@" + maxSide);
    }

    // Foto untuk daftar dibaca di thread latar supaya scroll tidak tersendat.
    private static final ExecutorService THUMBS = Executors.newFixedThreadPool(2);

    /**
     * Seperti load(...), tetapi di thread latar dan hasilnya (bisa null) diserahkan di thread utama.
     * Kalau [wanted] sudah false saat gilirannya tiba (barisnya sudah tergulir lewat), foto tidak dibaca.
     */
    public static void loadAsync(String path, int maxSide, BooleanSupplier wanted, Consumer<Bitmap> done) {
        Handler main = new Handler(Looper.getMainLooper());
        THUMBS.execute(() -> {
            if (!wanted.getAsBoolean()) return;
            Bitmap b = load(path, maxSide);
            main.post(() -> done.accept(b));
        });
    }

    /** Hapus berkas foto yang tidak dipakai lagi oleh item mana pun (misalnya sisa data sebelum dipulihkan). */
    public static void cleanup(Context c, java.util.Collection<String> keepPaths) {
        deleteUnused(photosDir(c), keepPaths, 0, System.currentTimeMillis());
        CACHE.evictAll();
    }

    /**
     * Hapus foto yatim: sisa item yang dihapus atau foto yang diganti. Hanya berkas berumur lebih dari [minAgeMs],
     * supaya foto yang baru diambil tetapi itemnya belum disimpan tidak ikut terhapus.
     */
    public static void removeOrphans(Context c, java.util.Collection<String> keepPaths, long minAgeMs) {
        deleteUnused(photosDir(c), keepPaths, minAgeMs, System.currentTimeMillis());
    }

    static void deleteUnused(File dir, java.util.Collection<String> keepPaths, long minAgeMs, long now) {
        java.util.Set<String> keep = new java.util.HashSet<>();
        for (String p : keepPaths) keep.add(new File(p).getName());
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (keep.contains(f.getName()) || (minAgeMs > 0 && now - f.lastModified() < minAgeMs)) continue;
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    public static void evict(String path) {
        CACHE.evictAll();
    }

    private static Bitmap decode(String path, int maxSide) {
        if (!new File(path).exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int longest = Math.max(o.outWidth, o.outHeight);
        int sample = 1;
        while (longest / (sample * 2) >= maxSide) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(path, o);
        if (b == null) return null;
        // inSampleSize hanya bisa membagi dua, sisanya diperkecil di sini supaya memori tidak boros
        int[] size = fit(b.getWidth(), b.getHeight(), maxSide);
        return size[0] == b.getWidth() && size[1] == b.getHeight() ? b
                : Bitmap.createScaledBitmap(b, size[0], size[1], true);
    }

    /** Ukuran baru dengan sisi terpanjang paling besar [maxSide], perbandingan tetap. Tidak pernah memperbesar. */
    static int[] fit(int width, int height, int maxSide) {
        int longest = Math.max(width, height);
        if (longest <= maxSide) return new int[]{width, height};
        return new int[]{Math.max(1, Math.round(width * (float) maxSide / longest)),
                Math.max(1, Math.round(height * (float) maxSide / longest))};
    }
}
