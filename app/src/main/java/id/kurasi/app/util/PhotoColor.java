package id.kurasi.app.util;

/** Warna dominan foto dan versi pastelnya untuk badan kartu. Tidak memakai Android, jadi bisa dites. */
public final class PhotoColor {
    private PhotoColor() {}

    /** 24 kelompok rona x 4 tingkat terang, ditambah 4 kelompok untuk warna pudar (putih, abu-abu, hitam). */
    private static final int HUES = 24, BANDS = 4, GRAY = HUES * BANDS, BUCKETS = GRAY + BANDS;

    /** Seperti {@link #dominant(int[], int)}, tanpa bobot posisi. */
    public static int dominant(int[] argb) {
        return dominant(argb, 0);
    }

    /**
     * Warna yang paling menonjol di [argb]. Piksel transparan dilewati, dan warna pudar (putih, abu-abu, hitam)
     * diberi bobot kecil supaya latar meja atau dinding tidak menang. Piksel dikelompokkan menurut rona, jadi
     * benda bergradasi tetap terhitung satu warna. Kalau [width] diisi, piksel di tengah foto (tempat benda
     * biasanya berada) diberi bobot lebih. Mengembalikan 0 kalau tidak ada piksel.
     */
    public static int dominant(int[] argb, int width) {
        float[] weight = new float[BUCKETS];
        long[] sumR = new long[BUCKETS], sumG = new long[BUCKETS], sumB = new long[BUCKETS];
        int[] count = new int[BUCKETS];
        int height = width > 0 ? argb.length / width : 0;
        boolean any = false;
        for (int i = 0; i < argb.length; i++) {
            int px = argb[i];
            if ((px >>> 24) < 128) continue;
            int r = (px >> 16) & 0xFF, g = (px >> 8) & 0xFF, b = px & 0xFF;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            float saturation = max == 0 ? 0 : (max - min) / (float) max;
            float brightness = max / 255f;
            // warna gelap pekat juga pudar di mata, jadi bobotnya ikut kecerahan
            float w = 0.08f + saturation * (0.35f + brightness);
            if (height > 0) w *= centerWeight(i % width, i / width, width, height);
            int band = Math.min(BANDS - 1, max * BANDS / 256);
            int bucket = saturation < 0.15f || max < 40 ? GRAY + band : hue(r, g, b, max, min) * BANDS + band;
            weight[bucket] += w;
            sumR[bucket] += r;
            sumG[bucket] += g;
            sumB[bucket] += b;
            count[bucket]++;
            any = true;
        }
        if (!any) return 0;
        int best = 0;
        for (int i = 1; i < BUCKETS; i++) if (weight[i] > weight[best]) best = i;
        int n = count[best];
        return 0xFF000000 | ((int) (sumR[best] / n) << 16) | ((int) (sumG[best] / n) << 8) | (int) (sumB[best] / n);
    }

    /** Kelompok rona 0..HUES-1. */
    private static int hue(int r, int g, int b, int max, int min) {
        float d = max - min, h;
        if (max == r) h = ((g - b) / d + 6) % 6;
        else if (max == g) h = (b - r) / d + 2;
        else h = (r - g) / d + 4;
        return Math.min(HUES - 1, (int) (h / 6f * HUES));
    }

    /** 1,5 di tengah foto, turun sampai 0,5 di pojok. */
    static float centerWeight(int x, int y, int width, int height) {
        float dx = (x + 0.5f) / width - 0.5f, dy = (y + 0.5f) / height - 0.5f;
        float d = (float) Math.min(1, Math.sqrt(dx * dx + dy * dy) / 0.7071);
        return 1.5f - d;
    }

    /**
     * Versi pastel [color] untuk badan kartu: dicampur putih sampai cukup terang, supaya teks gelap di atasnya
     * tetap terbaca.
     */
    public static int cardTone(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        // warna pudar dibuat sedikit lebih berwarna supaya kartu tidak tampak kusam
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max - min < 40 && max > 0) {
            float boost = 1.25f;
            float avg = (r + g + b) / 3f;
            r = clamp(Math.round(avg + (r - avg) * boost));
            g = clamp(Math.round(avg + (g - avg) * boost));
            b = clamp(Math.round(avg + (b - avg) * boost));
        }
        float mix = 0.45f;
        int tr, tg, tb;
        do {
            tr = Math.round(r + (255 - r) * mix);
            tg = Math.round(g + (255 - g) * mix);
            tb = Math.round(b + (255 - b) * mix);
            mix += 0.05f;
        } while (luminance(tr, tg, tb) < 0.55 && mix < 0.95f);
        return 0xFF000000 | (tr << 16) | (tg << 8) | tb;
    }

    /** Kecerahan relatif 0..1 (rumus WCAG). */
    public static double luminance(int r, int g, int b) {
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b);
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
