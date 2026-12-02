package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

/** Gambar "rangkuman tahunan" berukuran 1080 x 1350. Warnanya tetap, tidak ikut mode gelap. */
public final class RecapCard {
    private RecapCard() {}

    private static final int W = 1080, H = 1350;
    private static final float LEFT = 72, RIGHT = W - 72;
    private static final int PANEL = 0xFF23212E;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};

    public static Bitmap build(Context c, Recap r, boolean hideMoney) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        Typeface display = Fonts.display(c), bold = Fonts.bold(c), semi = Fonts.semi(c);
        text(cv, "TAHUNKU DI KURASI", LEFT, 110, paint(bold, 34, Neo.STAGE_MUTED), RIGHT - LEFT);
        TextPaint year = paint(display, 230, Neo.STAGE_TEXT);
        year.setShader(new LinearGradient(LEFT, 0, LEFT + 520, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawText(String.valueOf(r.year), LEFT, 320, year);

        // dua angka besar
        stat(cv, bold, display, LEFT, 372, 300, "BARANG BARU", String.valueOf(r.bought), Neo.LAVENDER);
        stat(cv, bold, display, LEFT + 320, 372, RIGHT - LEFT - 320, "TOTAL BELANJA",
                hideMoney ? "Rp ••••" : Fmt.rpJt(r.spend), Neo.CYAN);

        // pembelian termahal dengan fotonya
        RectF panel = new RectF(LEFT, 580, RIGHT, 900);
        fill(cv, panel, PANEL, 40);
        float textX = panel.left + 40;
        if (r.priciest != null) {
            Bitmap photo = ImageStore.load(r.priciest.photo, 500);
            if (photo != null) {
                RectF frame = new RectF(panel.left + 30, panel.top + 30, panel.left + 290, panel.bottom - 30);
                drawPhoto(cv, photo, frame);
                textX = frame.right + 36;
            }
            float room = panel.right - 36 - textX;
            text(cv, "PEMBELIAN TERMAHAL", textX, 660, paint(bold, 30, Neo.STAGE_MUTED), room);
            text(cv, r.priciest.name, textX, 748, paint(display, 66, Neo.STAGE_TEXT), room);
            text(cv, hideMoney ? "Rp ••••" : Fmt.rp(r.priciest.price), textX, 824,
                    paint(semi, 44, Neo.ACCENT), room);
        } else {
            text(cv, "Tidak ada pembelian tahun ini.", textX, 750, paint(semi, 40, Neo.STAGE_TEXT),
                    panel.width() - 80);
        }

        // empat tier
        String[] names = {"LEGENDARY", "EPIC", "RARE", "COMMON"};
        Rarity[] order = {Rarity.LEGENDARY, Rarity.EPIC, Rarity.RARE, Rarity.COMMON};
        float gap = 20, width = (RIGHT - LEFT - 3 * gap) / 4f;
        for (int i = 0; i < 4; i++) {
            float x = LEFT + i * (width + gap);
            RectF box = new RectF(x, 928, x + width, 1090);
            fill(cv, box, order[i].color, 32);
            center(cv, String.valueOf(r.tiers[order[i].ordinal()]), box.centerX(), 1022,
                    paint(display, 86, Neo.ON_FILL));
            center(cv, names[i], box.centerX(), 1064, paint(bold, 26, Neo.ON_FILL));
        }

        float y = 1156;
        if (!r.busiest.isEmpty()) {
            text(cv, "Paling rajin dikumpulkan: " + r.busiest + " (" + r.busiestCount + ")", LEFT, y,
                    paint(semi, 38, Neo.STAGE_TEXT), RIGHT - LEFT);
            y += 58;
        }
        if (r.sold > 0) {
            String sold = r.sold + " barang dijual"
                    + (!hideMoney && r.proceeds > 0 ? ", hasil " + Fmt.rp(r.proceeds) : "");
            text(cv, sold, LEFT, y, paint(semi, 38, Neo.STAGE_MUTED), RIGHT - LEFT);
        }
        center(cv, "KURASI · KARTU KOLEKSI DENGAN QR", W / 2f, 1308, paint(bold, 26, Neo.STAGE_MUTED));
        return bmp;
    }

    private static void stat(Canvas cv, Typeface bold, Typeface display, float x, float top, float width,
                             String label, String value, int color) {
        RectF box = new RectF(x, top, x + width, top + 180);
        fill(cv, box, color, 36);
        text(cv, label, x + 30, top + 58, paint(bold, 28, Neo.ON_FILL), width - 60);
        TextPaint big = paint(display, 96, Neo.ON_FILL);
        while (big.measureText(value) > width - 60 && big.getTextSize() > 44) big.setTextSize(big.getTextSize() - 4);
        cv.drawText(value, x + 30, top + 150, big);
    }

    /** Foto memenuhi bingkai bersudut bulat, bagian tengahnya yang diambil. */
    private static void drawPhoto(Canvas cv, Bitmap photo, RectF frame) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = Math.max(frame.width() / photo.getWidth(), frame.height() / photo.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(frame.centerX() - photo.getWidth() * scale / 2,
                frame.centerY() - photo.getHeight() * scale / 2);
        shader.setLocalMatrix(m);
        p.setShader(shader);
        cv.drawRoundRect(frame, 28, 28, p);
    }

    private static TextPaint paint(Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }

    /** Teks pada garis dasar [baseline], dipotong dengan elipsis kalau melebihi [room]. */
    private static void text(Canvas cv, String s, float x, float baseline, TextPaint p, float room) {
        cv.drawText(TextUtils.ellipsize(s, p, room, TextUtils.TruncateAt.END).toString(), x, baseline, p);
    }

    private static void center(Canvas cv, String s, float cx, float baseline, TextPaint p) {
        cv.drawText(s, cx - p.measureText(s) / 2, baseline, p);
    }

    private static void fill(Canvas cv, RectF r, int color, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawRoundRect(r, radius, radius, p);
    }
}
