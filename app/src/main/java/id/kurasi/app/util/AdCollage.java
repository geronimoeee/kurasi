package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Gambar iklan jual 1080 x 1080: sampai empat foto barang, pita "DIJUAL", nama, dan harga. */
public final class AdCollage {
    private AdCollage() {}

    private static final int S = 1080, BAND = 170, GAP = 10;

    public static Bitmap build(Context c, List<String> photoPaths, String name, String priceText) {
        Bitmap bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.WHITE);
        List<Bitmap> photos = new ArrayList<>();
        for (String p : photoPaths) {
            Bitmap b = ImageStore.load(p, 900);
            if (b != null) photos.add(b);
            if (photos.size() == 4) break;
        }
        float bottom = S - BAND;
        List<RectF> cells = cells(photos.size(), bottom);
        for (int i = 0; i < photos.size(); i++) fill(cv, photos.get(i), cells.get(i));
        if (photos.isEmpty()) {
            Paint p = new Paint();
            p.setColor(Neo.HATCH_B);
            cv.drawRect(0, 0, S, bottom, p);
        }

        Paint band = new Paint();
        band.setColor(Neo.STAGE);
        cv.drawRect(0, bottom, S, S, band);
        TextPaint title = paint(Fonts.display(c), 64, Neo.STAGE_TEXT);
        cv.drawText(TextUtils.ellipsize(name.toUpperCase(java.util.Locale.ROOT), title, S - 80,
                TextUtils.TruncateAt.END).toString(), 40, bottom + 78, title);
        TextPaint price = paint(Fonts.semi(c), 42, Neo.ACCENT);
        cv.drawText(priceText, 40, bottom + 138, price);

        // pita DIJUAL di pojok kiri atas
        TextPaint tag = paint(Fonts.bold(c), 34, Neo.ON_FILL);
        tag.setLetterSpacing(0.1f);
        float tw = tag.measureText("DIJUAL") + 56;
        RectF pill = new RectF(32, 32, 32 + tw, 96);
        Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillPaint.setColor(Neo.ON_FILL);
        cv.drawRoundRect(new RectF(pill.left + 5, pill.top + 5, pill.right + 5, pill.bottom + 5), 32, 32, pillPaint);
        pillPaint.setColor(Neo.ACCENT);
        cv.drawRoundRect(pill, 32, 32, pillPaint);
        cv.drawText("DIJUAL", pill.left + 28, pill.bottom - 20, tag);
        return bmp;
    }

    /** Petak foto: satu penuh, dua berdampingan, tiga (satu besar dan dua kecil), atau empat kotak. */
    private static List<RectF> cells(int n, float bottom) {
        List<RectF> out = new ArrayList<>();
        float half = S / 2f, mid = bottom / 2f;
        switch (n) {
            case 0:
                break;
            case 1:
                out.add(new RectF(0, 0, S, bottom));
                break;
            case 2:
                out.add(new RectF(0, 0, half - GAP / 2f, bottom));
                out.add(new RectF(half + GAP / 2f, 0, S, bottom));
                break;
            case 3:
                out.add(new RectF(0, 0, half - GAP / 2f, bottom));
                out.add(new RectF(half + GAP / 2f, 0, S, mid - GAP / 2f));
                out.add(new RectF(half + GAP / 2f, mid + GAP / 2f, S, bottom));
                break;
            default:
                out.add(new RectF(0, 0, half - GAP / 2f, mid - GAP / 2f));
                out.add(new RectF(half + GAP / 2f, 0, S, mid - GAP / 2f));
                out.add(new RectF(0, mid + GAP / 2f, half - GAP / 2f, bottom));
                out.add(new RectF(half + GAP / 2f, mid + GAP / 2f, S, bottom));
        }
        return out;
    }

    /** Foto memenuhi petak, bagian tengahnya yang diambil. Foto tanpa latar diberi latar putih bersih. */
    private static void fill(Canvas cv, Bitmap photo, RectF cell) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (photo.hasAlpha()) {
            Paint white = new Paint();
            white.setColor(0xFFF4F2EC);
            cv.drawRect(cell, white);
            float scale = Math.min(cell.width() / photo.getWidth(), cell.height() / photo.getHeight()) * 0.9f;
            float w = photo.getWidth() * scale, h = photo.getHeight() * scale;
            cv.drawBitmap(photo, null, new RectF(cell.centerX() - w / 2, cell.centerY() - h / 2,
                    cell.centerX() + w / 2, cell.centerY() + h / 2), p);
            return;
        }
        BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = Math.max(cell.width() / photo.getWidth(), cell.height() / photo.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(cell.centerX() - photo.getWidth() * scale / 2, cell.centerY() - photo.getHeight() * scale / 2);
        shader.setLocalMatrix(m);
        p.setShader(shader);
        cv.drawRect(cell, p);
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }
}
