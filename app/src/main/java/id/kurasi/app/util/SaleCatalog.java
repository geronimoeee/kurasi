package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;
import java.util.Locale;

/** Gambar katalog jual: daftar beberapa barang dengan foto, kondisi, dan harganya. Warnanya tetap gelap. */
public final class SaleCatalog {
    private SaleCatalog() {}

    public static final int MAX = 12;
    private static final int W = 1080;
    private static final float SIDE = 56, TOP = 200, ROW = 156, GAP = 16, BOTTOM = 96;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};

    /** [photos] sejajar dengan [entries]; isinya boleh null untuk barang tanpa foto. */
    public static Bitmap build(Context c, List<SaleList.Entry> entries, List<Bitmap> photos, String title,
                               boolean nego) {
        int n = Math.min(MAX, entries.size());
        int h = Math.round(TOP + n * ROW + Math.max(0, n - 1) * GAP + BOTTOM);
        Bitmap bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        TextPaint head = paint(Fonts.display(c), 78, Neo.STAGE_TEXT);
        head.setShader(new LinearGradient(SIDE, 0, SIDE + 700, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawText(TextUtils.ellipsize(title.toUpperCase(Locale.ROOT), head, W - 2 * SIDE,
                TextUtils.TruncateAt.END).toString(), SIDE, 112, head);
        TextPaint sub = paint(Fonts.bold(c), 30, Neo.STAGE_MUTED);
        sub.setLetterSpacing(0.06f);
        String s = n + " barang · " + (nego ? "bisa nego" : "harga pas");
        cv.drawText(s.toUpperCase(Locale.ROOT), SIDE, 160, sub);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        TextPaint name = paint(Fonts.bold(c), 38, Neo.ON_FILL);
        TextPaint cond = paint(Fonts.bold(c), 24, Neo.MUTED_ON_FILL);
        cond.setLetterSpacing(0.06f);
        TextPaint price = paint(Fonts.display(c), 42, Neo.ON_FILL);
        for (int i = 0; i < n; i++) {
            SaleList.Entry e = entries.get(i);
            float top = TOP + i * (ROW + GAP);
            RectF row = new RectF(SIDE, top, W - SIDE, top + ROW);
            fill.setColor(Neo.LIGHT);
            cv.drawRoundRect(row, 26, 26, fill);

            RectF thumb = new RectF(row.left + 14, top + 14, row.left + 14 + ROW - 28, top + ROW - 14);
            Bitmap photo = i < photos.size() ? photos.get(i) : null;
            if (photo != null) {
                cover(cv, photo, thumb, 18);
            } else {
                fill.setColor(Neo.HATCH_B);
                cv.drawRoundRect(thumb, 18, 18, fill);
            }

            String priceText = e.price > 0 ? Fmt.rpJt(e.price).toUpperCase(Locale.ROOT) : "TANYA";
            float pw = price.measureText(priceText) + 40;
            RectF pill = new RectF(row.right - 18 - pw, row.centerY() - 34, row.right - 18, row.centerY() + 34);
            fill.setColor(Neo.ACCENT);
            cv.drawRoundRect(pill, 34, 34, fill);
            cv.drawText(priceText, pill.left + 20, pill.centerY() + 15, price);

            float textLeft = thumb.right + 24, textWidth = pill.left - 20 - textLeft;
            cv.drawText(TextUtils.ellipsize((i + 1) + ". " + e.name, name, textWidth, TextUtils.TruncateAt.END)
                    .toString(), textLeft, row.centerY() - 6, name);
            if (e.condition != null && !e.condition.isEmpty()) {
                cv.drawText(TextUtils.ellipsize(e.condition.toUpperCase(Locale.ROOT), cond, textWidth,
                        TextUtils.TruncateAt.END).toString(), textLeft, row.centerY() + 36, cond);
            }
        }
        TextPaint foot = paint(Fonts.bold(c), 26, Neo.STAGE_MUTED);
        String f = "MINAT? KIRIM PESAN SAJA · DIBUAT DENGAN KURASI";
        cv.drawText(f, W / 2f - foot.measureText(f) / 2, h - 40, foot);
        return bmp;
    }

    /** Gambar [b] memenuhi [dst] dengan sudut membulat; sisi yang berlebih dipotong rata tengah. */
    static void cover(Canvas cv, Bitmap b, RectF dst, float radius) {
        float scale = Math.max(dst.width() / b.getWidth(), dst.height() / b.getHeight());
        float sw = dst.width() / scale, sh = dst.height() / scale;
        int left = Math.round((b.getWidth() - sw) / 2), top = Math.round((b.getHeight() - sh) / 2);
        Rect src = new Rect(left, top, Math.round(left + sw), Math.round(top + sh));
        Path clip = new Path();
        clip.addRoundRect(dst, radius, radius, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawColor(Neo.WHITE);
        cv.drawBitmap(b, src, dst, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        cv.restore();
    }

    static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }
}
