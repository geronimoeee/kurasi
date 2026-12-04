package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Locale;

/** Gambar sebelum dan sesudah dari dua foto perkembangan, berukuran 1080 x 1350. Warnanya tetap gelap. */
public final class ProgressCompare {
    private ProgressCompare() {}

    private static final int W = 1080, H = 1350;
    private static final float SIDE = 56, GAP = 22;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};
    private static final long DAY = 24L * 3600 * 1000;

    public static Bitmap build(Context c, String name, Bitmap before, long beforeAt, Bitmap after, long afterAt) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        TextPaint head = SaleCatalog.paint(Fonts.display(c), 72, Neo.STAGE_TEXT);
        head.setShader(new LinearGradient(SIDE, 0, SIDE + 700, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawText(TextUtils.ellipsize(name.toUpperCase(Locale.ROOT), head, W - 2 * SIDE,
                TextUtils.TruncateAt.END).toString(), SIDE, 110, head);
        TextPaint sub = SaleCatalog.paint(Fonts.bold(c), 30, Neo.STAGE_MUTED);
        sub.setLetterSpacing(0.06f);
        String span = Span.days(Math.abs(afterAt - beforeAt) / DAY);
        cv.drawText(("Perkembangan dalam " + span).toUpperCase(Locale.ROOT), SIDE, 158, sub);

        // foto dibuat tinggi supaya gambar 4:5 terisi penuh sampai tanggal di bawahnya
        float pw = (W - 2 * SIDE - GAP) / 2, ph = pw * 1.65f, top = 220;
        RectF left = new RectF(SIDE, top, SIDE + pw, top + ph);
        RectF right = new RectF(SIDE + pw + GAP, top, W - SIDE, top + ph);
        SaleCatalog.cover(cv, before, left, 28);
        SaleCatalog.cover(cv, after, right, 28);

        TextPaint tag = SaleCatalog.paint(Fonts.display(c), 44, Neo.STAGE_TEXT);
        TextPaint date = SaleCatalog.paint(Fonts.bold(c), 28, Neo.STAGE_MUTED);
        date.setLetterSpacing(0.04f);
        cv.drawText("SEBELUM", left.left, left.bottom + 66, tag);
        cv.drawText(Fmt.date(beforeAt).toUpperCase(Locale.ROOT), left.left, left.bottom + 108, date);
        cv.drawText("SESUDAH", right.left, right.bottom + 66, tag);
        cv.drawText(Fmt.date(afterAt).toUpperCase(Locale.ROOT), right.left, right.bottom + 108, date);

        TextPaint foot = SaleCatalog.paint(Fonts.bold(c), 26, Neo.STAGE_MUTED);
        String f = "KURASI · KARTU KOLEKSI DENGAN QR";
        cv.drawText(f, W / 2f - foot.measureText(f) / 2, H - 40, foot);
        return bmp;
    }
}
