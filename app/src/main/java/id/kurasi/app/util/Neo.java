package id.kurasi.app.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import id.kurasi.app.R;

/**
 * Warna dan helper gambar bergaya neobrutalism (outline tebal, bayangan keras).
 *
 * Ada dua jenis warna:
 * - Warna tema (INK, BG, PAPER, MUTED): berubah di mode terang dan gelap. Diisi ulang oleh init()
 *   setiap layar dibuat, dari res/values dan res/values-night.
 * - Warna tetap (ACCENT, CYAN, ..., ON_FILL, WHITE): sama di kedua mode. Isi kartu berwarna selalu
 *   memakai teks ON_FILL (gelap) supaya terbaca.
 */
public final class Neo {
    private Neo() {}

    // ---- Warna tema (diisi oleh init)
    public static int INK = 0xFF111112;     // teks dan garis di atas latar halaman
    public static int BG = 0xFFFBF6EC;      // latar halaman
    public static int PAPER = 0xFFFFFFFF;   // permukaan kartu, input, chip
    public static int MUTED = 0xFF55574D;   // teks sekunder

    // ---- Warna tetap
    public static final int ON_FILL = 0xFF111112;      // teks dan garis di atas isi berwarna
    public static final int MUTED_ON_FILL = 0xFF55574D;
    public static final int LIGHT = 0xFFFBF6EC;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int BLACK = 0xFF111112;
    public static final int ACCENT = 0xFFFFC94D;
    public static final int CYAN = 0xFF8FDCE6;
    public static final int LAVENDER = 0xFFC3B1F5;
    public static final int ORANGE = 0xFFFFA06B;
    public static final int PINK = 0xFFFF93B4;
    public static final int MINT = 0xFF86D9A8;
    public static final int SKY = 0xFFAFCBFF;
    public static final int COMMON = 0xFFD9D9CF;
    public static final int HATCH_B = 0xFFECECE2;
    // aksi utama dan panggung gelap, sama dengan res/values/colors.xml
    public static final int PRIMARY = LAVENDER;
    public static final int STAGE = 0xFF17161F;
    public static final int STAGE_LINE = 0xFF4A4860;
    public static final int STAGE_TEXT = 0xFFFBF6EC;
    public static final int STAGE_MUTED = 0xFFC9C7D6;

    /**
     * Warna neon versi lama yang masih tersimpan di database atau cadangan dipetakan ke versi lembutnya.
     * Warna lain dikembalikan apa adanya.
     */
    public static int soften(int color) {
        switch (color) {
            case 0xFFD2FF00: return ACCENT;
            case 0xFF00E5FF: return CYAN;
            case 0xFFB69CFF: return LAVENDER;
            case 0xFFFF6B00: return ORANGE;
            case 0xFFFF3D81: return PINK;
            case 0xFF3DDC97: return MINT;
            case 0xFFFFD23F: return SKY;
            default: return color;
        }
    }

    /** Pilihan warna koleksi. */
    public static final int[] PALETTE = {ACCENT, CYAN, LAVENDER, ORANGE, PINK, MINT, SKY};

    /** Baca warna tema dari resource sesuai mode terang/gelap saat ini. Panggil dengan context Activity. */
    public static void init(Context c) {
        INK = c.getColor(R.color.ink);
        BG = c.getColor(R.color.bg);
        PAPER = c.getColor(R.color.paper);
        MUTED = c.getColor(R.color.muted);
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Kotak bulat berisi warna, outline tema, dan bayangan keras di kanan bawah. */
    public static Drawable card(Context c, int fill, float radiusDp, float shadowDp) {
        float r = dp(c, radiusDp);
        int s = dp(c, shadowDp);
        GradientDrawable shadow = new GradientDrawable();
        shadow.setColor(INK);
        shadow.setCornerRadius(r);
        GradientDrawable front = new GradientDrawable();
        front.setColor(fill);
        front.setCornerRadius(r);
        front.setStroke(dp(c, 2.5f), INK);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{shadow, front});
        ld.setLayerInset(0, s, s, 0, 0);
        ld.setLayerInset(1, 0, 0, s, s);
        return ld;
    }

    /** Pil/kotak berisi warna dengan outline tema, tanpa bayangan. */
    public static Drawable flat(Context c, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 2f), INK);
        return g;
    }

    /** Kotak bertepi putus-putus warna redup, untuk sesuatu yang belum ada (kartu bayangan). */
    public static Drawable dashed(Context c, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 2f), MUTED, dp(c, 6f), dp(c, 4f));
        return g;
    }

    /** Seperti flat(), tetapi outline selalu gelap. Untuk elemen di dalam wadah berwarna. */
    public static Drawable flatOnFill(Context c, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 2f), ON_FILL);
        return g;
    }

    /** Tombol bertepi bawah dengan warna isi bebas. */
    public static Drawable button(Context c, int fill, float radiusDp) {
        float r = dp(c, radiusDp);
        int e = dp(c, 5);
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(INK);
        edge.setCornerRadius(r);
        GradientDrawable front = new GradientDrawable();
        front.setColor(fill);
        front.setCornerRadius(r);
        front.setStroke(dp(c, 2.5f), INK);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{edge, front});
        ld.setLayerInset(0, 0, e, 0, 0);
        ld.setLayerInset(1, 0, 0, 0, e);
        return ld;
    }

    /**
     * Beri semua teks di dalam [root] warna ON_FILL. Dipakai untuk wadah berisi warna (lime, pink, ...)
     * supaya teksnya tetap gelap dan terbaca di mode gelap.
     */
    public static void onFill(View root) {
        if (root instanceof TextView) {
            ((TextView) root).setTextColor(ON_FILL);
        } else if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) onFill(g.getChildAt(i));
        }
    }
}
