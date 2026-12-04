package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;

import id.kurasi.app.ui.view.CardRenderer;

/** Kolase sampai 9 kartu berukuran 1080 x 1350, siap diunggah ke Instagram. Warnanya tetap gelap. */
public final class CollageCard {
    private CollageCard() {}

    public static final int MAX = 9;
    private static final int W = 1080, H = 1350;
    private static final float SIDE = 56, TOP = 190, BOTTOM = 80, GAP = 22;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};

    /** Jumlah kolom yang paling pas untuk [n] kartu. */
    static int columns(int n) {
        return n <= 1 ? 1 : n == 2 || n == 4 ? 2 : 3;
    }

    /** Lebar kartu supaya [n] kartu muat di area gambar. */
    static float cardWidth(int n) {
        int cols = columns(n), rows = (n + cols - 1) / cols;
        float byWidth = (W - 2 * SIDE - (cols - 1) * GAP) / cols;
        float byHeight = ((H - TOP - BOTTOM - (rows - 1) * GAP) / rows) / CardRenderer.RATIO_FULL;
        return Math.min(byWidth, byHeight);
    }

    public static Bitmap build(Context c, List<CardRenderer.Data> cards, String title, String subtitle) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        TextPaint head = paint(Fonts.display(c), 78, Neo.STAGE_TEXT);
        head.setShader(new LinearGradient(SIDE, 0, SIDE + 700, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawText(TextUtils.ellipsize(title.toUpperCase(java.util.Locale.ROOT), head, W - 2 * SIDE,
                TextUtils.TruncateAt.END).toString(), SIDE, 112, head);
        TextPaint sub = paint(Fonts.bold(c), 30, Neo.STAGE_MUTED);
        sub.setLetterSpacing(0.06f);
        cv.drawText(TextUtils.ellipsize(subtitle.toUpperCase(java.util.Locale.ROOT), sub, W - 2 * SIDE,
                TextUtils.TruncateAt.END).toString(), SIDE, 158, sub);

        int n = Math.min(MAX, cards.size());
        if (n > 0) {
            int cols = columns(n), rows = (n + cols - 1) / cols;
            float cw = cardWidth(n), ch = cw * CardRenderer.RATIO_FULL;
            float gridH = rows * ch + (rows - 1) * GAP;
            float y0 = TOP + (H - TOP - BOTTOM - gridH) / 2;
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < n; i++) {
                int row = i / cols, col = i % cols;
                // baris terakhir yang tidak penuh diletakkan di tengah
                int inRow = Math.min(cols, n - row * cols);
                float rowW = inRow * cw + (inRow - 1) * GAP;
                float x = (W - rowW) / 2 + col * (cw + GAP);
                Bitmap card = CardRenderer.toBitmap(c, cards.get(i), Math.round(cw));
                cv.drawBitmap(card, x, y0 + row * (ch + GAP), p);
            }
        }
        TextPaint foot = paint(Fonts.bold(c), 26, Neo.STAGE_MUTED);
        String f = "KURASI · KARTU KOLEKSI DENGAN QR";
        cv.drawText(f, W / 2f - foot.measureText(f) / 2, H - 34, foot);
        return bmp;
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }
}
