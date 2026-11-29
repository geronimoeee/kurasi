package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;

import id.kurasi.app.data.Models.Stat;

/**
 * Gambar ringkasan koleksi yang bisa dibagikan ("kartu pamer"). Memakai warna tetap (tidak ikut mode gelap).
 * Teks diletakkan berdasarkan ukuran huruf sebenarnya (FontMetrics) supaya tidak saling menabrak.
 */
public final class StatsCard {
    private StatsCard() {}

    private static final int W = 1080, H = 1350;
    private static final float LEFT = 70, RIGHT = 1000; // sisa di kanan untuk bayangan

    public static Bitmap build(Context c, int itemCount, long totalSpend, long totalValue, List<Stat> byCollection,
                               int legendary, int epic, int rare) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.LIGHT);

        // judul dan jumlah item
        TextPaint title = paint(Fonts.display(c), 66);
        drawTop(cv, "Koleksiku di Kurasi", LEFT, 56, title);
        TextPaint pill = paint(Fonts.bold(c), 32);
        String count = itemCount + " item";
        float pw = pill.measureText(count) + 56;
        RectF cp = new RectF(RIGHT - pw, 62, RIGHT, 128);
        box(cv, cp, Neo.WHITE, 33, 6);
        drawCenter(cv, count, cp.centerX(), cp.centerY(), pill);

        // nilai koleksi
        RectF hero = new RectF(LEFT, 166, RIGHT, 530);
        box(cv, hero, Neo.ACCENT, 48, 14);
        float x = hero.left + 48;
        float y = drawTop(cv, "Nilai koleksi sekarang", x, hero.top + 30, paint(Fonts.bold(c), 36));

        String total = Fmt.juta(totalValue);
        TextPaint number = paint(Fonts.display(c), 190);
        TextPaint unit = paint(Fonts.display(c), 66);
        String unitText = "juta rp";
        float room = hero.width() - 96 - unit.measureText(unitText) - 24;
        while (number.measureText(total) > room && number.getTextSize() > 90) {
            number.setTextSize(number.getTextSize() - 6);
        }
        float base = y + 4 - number.getFontMetrics().ascent;
        cv.drawText(total, x, base, number);
        cv.drawText(unitText, x + number.measureText(total) + 24, base, unit);
        TextPaint spend = paint(Fonts.semi(c), 34);
        cv.drawText("Modal " + Fmt.rpJt(totalSpend), x, hero.bottom - 30, spend);

        // jumlah per tier
        String[] names = {"Legendary", "Epic", "Rare"};
        int[] counts = {legendary, epic, rare};
        int[] colors = {Neo.ACCENT, Neo.LAVENDER, Neo.CYAN};
        float gap = 30, bw = (RIGHT - LEFT - 2 * gap) / 3f;
        for (int i = 0; i < 3; i++) {
            float l = LEFT + i * (bw + gap);
            RectF r = new RectF(l, 570, l + bw, 750);
            box(cv, r, colors[i], 36, 10);
            drawCenter(cv, String.valueOf(counts[i]), r.centerX(), r.top + 72, paint(Fonts.display(c), 92));
            drawCenter(cv, names[i], r.centerX(), r.bottom - 38, paint(Fonts.bold(c), 32));
        }

        // nilai per koleksi: nama dan angka satu baris, batang di bawahnya
        RectF panel = new RectF(LEFT, 790, RIGHT, 1270);
        box(cv, panel, Neo.WHITE, 40, 12);
        long max = 1;
        for (Stat s : byCollection) max = Math.max(max, s.amount);
        float px = panel.left + 40, pr = panel.right - 40;
        float rowY = panel.top + 24;
        int shown = 0;
        TextPaint label = paint(Fonts.bold(c), 32);
        TextPaint amount = paint(Fonts.semi(c), 30);
        for (Stat s : byCollection) {
            if (s.amount <= 0 || shown >= 5) continue;
            String money = Fmt.jt(s.amount);
            float mw = amount.measureText(money);
            String name = TextUtils.ellipsize(s.label, label, pr - px - mw - 30, TextUtils.TruncateAt.END).toString();
            float textBase = rowY + 32;
            cv.drawText(name, px, textBase, label);
            cv.drawText(money, pr - mw, textBase, amount);
            RectF bar = new RectF(px, textBase + 14, px + Math.max(34, (pr - px) * s.amount / max), textBase + 42);
            box(cv, bar, Neo.soften(s.color), 14, 0);
            rowY += 88;
            shown++;
        }
        if (shown == 0) {
            drawCenter(cv, "Belum ada data pengeluaran", panel.centerX(), panel.centerY(), label);
        }

        drawCenter(cv, "KURASI · KARTU KOLEKSI DENGAN QR", (LEFT + RIGHT) / 2, 1314,
                paint(Fonts.bold(c), 24));
        return bmp;
    }

    private static TextPaint paint(android.graphics.Typeface face, float size) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(Neo.ON_FILL);
        return p;
    }

    /** Tulis teks dengan tepi atas di [top]. Mengembalikan tepi bawahnya. */
    private static float drawTop(Canvas cv, String s, float x, float top, TextPaint p) {
        Paint.FontMetrics m = p.getFontMetrics();
        cv.drawText(s, x, top - m.ascent, p);
        return top - m.ascent + m.descent;
    }

    private static void drawCenter(Canvas cv, String s, float cx, float cy, TextPaint p) {
        Paint.FontMetrics m = p.getFontMetrics();
        cv.drawText(s, cx - p.measureText(s) / 2, cy - (m.ascent + m.descent) / 2, p);
    }

    /** Kotak bersudut bulat dengan garis tebal dan bayangan keras. */
    private static void box(Canvas cv, RectF r, int color, float radius, float shadow) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (shadow > 0) {
            p.setColor(Neo.ON_FILL);
            cv.drawRoundRect(new RectF(r.left + shadow, r.top + shadow, r.right + shadow, r.bottom + shadow),
                    radius, radius, p);
        }
        p.setColor(color);
        cv.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Neo.ON_FILL);
        p.setStrokeWidth(shadow > 0 ? 6 : 4);
        cv.drawRoundRect(r, radius, radius, p);
    }
}
