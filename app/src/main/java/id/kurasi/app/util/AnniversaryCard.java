package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.TextPaint;

import id.kurasi.app.ui.view.CardRenderer;

/** Gambar hari jadi barang berukuran 1080 x 1350: angka tahun besar dan kartunya. Warnanya tetap gelap. */
public final class AnniversaryCard {
    private AnniversaryCard() {}

    private static final int W = 1080, H = 1350;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};

    public static Bitmap build(Context c, CardRenderer.Data card, int years, long since) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        TextPaint label = paint(Fonts.bold(c), 34, Neo.STAGE_MUTED);
        label.setLetterSpacing(0.12f);
        center(cv, "HARI JADI KOLEKSI", 104, label);

        TextPaint big = paint(Fonts.display(c), 150, Neo.STAGE_TEXT);
        String title = years + " TAHUN";
        float width = big.measureText(title);
        big.setShader(new LinearGradient(W / 2f - width / 2, 0, W / 2f + width / 2, 0, FOIL, null,
                Shader.TileMode.CLAMP));
        center(cv, title, 250, big);

        int cardWidth = 620;
        Bitmap face = CardRenderer.toBitmap(c, card, cardWidth);
        cv.drawBitmap(face, (W - cardWidth) / 2f, 300, new Paint(Paint.FILTER_BITMAP_FLAG));

        TextPaint sub = paint(Fonts.semi(c), 40, Neo.STAGE_TEXT);
        center(cv, "Bersama sejak " + Fmt.date(since), 1232, sub);
        TextPaint foot = paint(Fonts.bold(c), 26, Neo.STAGE_MUTED);
        center(cv, "KURASI · KARTU KOLEKSI DENGAN QR", 1308, foot);
        return bmp;
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }

    private static void center(Canvas cv, String s, float baseline, TextPaint p) {
        cv.drawText(s, W / 2f - p.measureText(s) / 2, baseline, p);
    }
}
