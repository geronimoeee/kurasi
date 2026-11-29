package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Typeface;

import androidx.core.content.res.ResourcesCompat;

import id.kurasi.app.R;

/** Cache Typeface untuk dipakai saat menggambar langsung di Canvas. */
public final class Fonts {
    private Fonts() {}

    private static Typeface display, bold, semi;

    public static Typeface display(Context c) {
        if (display == null) display = load(c, R.font.display, Typeface.DEFAULT_BOLD);
        return display;
    }

    public static Typeface bold(Context c) {
        if (bold == null) bold = load(c, R.font.text_bold, Typeface.DEFAULT);
        return bold;
    }

    public static Typeface semi(Context c) {
        if (semi == null) semi = load(c, R.font.text_semi, Typeface.DEFAULT);
        return semi;
    }

    private static Typeface load(Context c, int res, Typeface fallback) {
        try {
            Typeface t = ResourcesCompat.getFont(c.getApplicationContext(), res);
            return t != null ? t : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }
}
