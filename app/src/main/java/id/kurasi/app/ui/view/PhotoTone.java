package id.kurasi.app.ui.view;

import android.graphics.Bitmap;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import id.kurasi.app.util.PhotoColor;

/** Warna dominan dan tanda "tanpa latar" sebuah foto, dihitung sekali per gambar lalu diingat. */
public final class PhotoTone {
    private PhotoTone() {}

    private static final Map<Bitmap, Integer> DOMINANT = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Bitmap, Boolean> CUTOUT = Collections.synchronizedMap(new WeakHashMap<>());

    /** Warna paling menonjol di foto, atau abu-abu muda kalau tidak bisa ditentukan. */
    public static int dominant(Bitmap b) {
        Integer hit = DOMINANT.get(b);
        if (hit != null) return hit;
        int w = Math.max(1, Math.min(40, b.getWidth())), h = Math.max(1, Math.min(40, b.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(b, w, h, true);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        int c = PhotoColor.dominant(px, w);
        if (c == 0) c = 0xFFE3E3DC;
        DOMINANT.put(b, c);
        return c;
    }

    /** True untuk foto hasil hapus latar: pojok-pojoknya transparan. */
    public static boolean isCutout(Bitmap b) {
        if (!b.hasAlpha()) return false;
        Boolean hit = CUTOUT.get(b);
        if (hit != null) return hit;
        int w = b.getWidth() - 1, h = b.getHeight() - 1;
        int clear = 0;
        int[][] spots = {{0, 0}, {w, 0}, {0, h}, {w, h}};
        for (int[] s : spots) if ((b.getPixel(s[0], s[1]) >>> 24) < 16) clear++;
        boolean cut = clear >= 3;
        CUTOUT.put(b, cut);
        return cut;
    }

    /** Campuran [a] dan [b]; [t] = 0 berarti a, 1 berarti b. */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
