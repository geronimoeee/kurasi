package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models.Stat;

/**
 * Gambar ringkasan koleksi yang bisa dibagikan ("kartu pamer"). Tampilannya senada dengan panel Binder dan ikon:
 * latar gelap, motif kartu foil, dan warna tier. Warnanya tetap, tidak ikut mode gelap.
 * Teks diletakkan berdasarkan ukuran huruf sebenarnya (FontMetrics) supaya tidak saling menabrak.
 */
public final class StatsCard {
    private StatsCard() {}

    private static final int W = 1080, H = 1350;
    private static final float LEFT = 72, RIGHT = W - 72;
    private static final int PANEL = 0xFF23212E;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};

    public static Bitmap build(Context c, int itemCount, long totalSpend, long totalValue, List<Stat> byCollection,
                               int legendary, int epic, int rare, boolean hideMoney) {
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);

        // garis foil tipis di tepi atas
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        // kepala: judul, jumlah kartu, dan motif dua kartu dari ikon aplikasi
        float y = drawTop(cv, "KOLEKSIKU", LEFT, 72, paint(Fonts.display(c), 112, Neo.STAGE_TEXT));
        drawTop(cv, itemCount + " kartu di Kurasi", LEFT + 4, y + 2, paint(Fonts.semi(c), 36, Neo.STAGE_MUTED));
        Drawable mark = ContextCompat.getDrawable(c, R.drawable.ic_launcher_foreground);
        if (mark != null) {
            // gambar vektornya 108 satuan dengan isi di tengah, jadi bidangnya dibuat lebih besar dari motifnya
            int side = 390;
            int cx = (int) RIGHT - 105, cy = 170;
            mark.setBounds(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
            mark.draw(cv);
        }

        // nilai koleksi
        float x = LEFT;
        y = drawTop(cv, "Nilai koleksi sekarang", x, 300, paint(Fonts.bold(c), 36, Neo.STAGE_MUTED));
        String total = hideMoney ? "Rp ••••" : "Rp " + Fmt.juta(totalValue);
        TextPaint number = paint(Fonts.display(c), 210, Neo.STAGE_TEXT);
        TextPaint unit = paint(Fonts.display(c), 100, Neo.STAGE_TEXT);
        float room = RIGHT - LEFT - unit.measureText("jt") - 24;
        while (number.measureText(total) > room && number.getTextSize() > 90) {
            number.setTextSize(number.getTextSize() - 6);
        }
        float base = y + 6 - number.getFontMetrics().ascent;
        cv.drawText(total, x, base, number);
        if (!hideMoney) cv.drawText("jt", x + number.measureText(total) + 24, base, unit);
        TextPaint spend = paint(Fonts.semi(c), 36, Neo.STAGE_MUTED);
        String spendText = hideMoney ? "Nilai disembunyikan" : "Modal " + Fmt.rpJt(totalSpend);
        float spendMid = base + 66;
        drawCenter(cv, spendText, x + spend.measureText(spendText) / 2, spendMid, spend);

        // empat tier sama lebar; Common adalah sisanya
        int common = Math.max(0, itemCount - legendary - epic - rare);
        String[] names = {"LEGENDARY", "EPIC", "RARE", "COMMON"};
        int[] counts = {legendary, epic, rare, common};
        int[] colors = {Neo.ACCENT, Neo.LAVENDER, Neo.CYAN, Neo.COMMON};
        float gap = 20, bw = (RIGHT - LEFT - 3 * gap) / 4f;
        float tierTop = 680;
        for (int i = 0; i < 4; i++) {
            float l = LEFT + i * (bw + gap);
            RectF r = new RectF(l, tierTop, l + bw, tierTop + 170);
            fill(cv, r, colors[i], 34);
            drawCenter(cv, String.valueOf(counts[i]), r.centerX(), r.top + 70, paint(Fonts.display(c), 96, Neo.ON_FILL));
            TextPaint name = paint(Fonts.bold(c), 28, Neo.ON_FILL);
            while (name.measureText(names[i]) > bw - 20 && name.getTextSize() > 18) {
                name.setTextSize(name.getTextSize() - 1);
            }
            drawCenter(cv, names[i], r.centerX(), r.bottom - 34, name);
        }

        // pengeluaran per koleksi: nama dan angka satu baris, batang di bawahnya
        RectF panel = new RectF(LEFT, 886, RIGHT, 1260);
        fill(cv, panel, PANEL, 40);
        float px = panel.left + 40, pr = panel.right - 40;
        drawTop(cv, "PENGELUARAN PER KOLEKSI", px, panel.top + 24, paint(Fonts.bold(c), 26, Neo.STAGE_MUTED));
        long max = 1;
        for (Stat s : byCollection) max = Math.max(max, s.amount);
        float rowY = panel.top + 74;
        int shown = 0;
        TextPaint label = paint(Fonts.bold(c), 32, Neo.STAGE_TEXT);
        TextPaint amount = paint(Fonts.semi(c), 30, Neo.STAGE_MUTED);
        for (Stat s : byCollection) {
            if (s.amount <= 0 || shown >= 4) continue;
            String money = hideMoney ? "••••" : Fmt.jt(s.amount);
            float mw = amount.measureText(money);
            String name = TextUtils.ellipsize(s.label, label, pr - px - mw - 30, TextUtils.TruncateAt.END).toString();
            float textBase = rowY + 28;
            cv.drawText(name, px, textBase, label);
            cv.drawText(money, pr - mw, textBase, amount);
            RectF track = new RectF(px, textBase + 14, pr, textBase + 30);
            fill(cv, track, Neo.STAGE, 8);
            RectF bar = new RectF(px, track.top, px + Math.max(16, (pr - px) * s.amount / max), track.bottom);
            fill(cv, bar, Neo.soften(s.color), 8);
            rowY += 72;
            shown++;
        }
        if (shown == 0) {
            drawCenter(cv, "Belum ada data pengeluaran", panel.centerX(), panel.centerY(), label);
        }

        drawCenter(cv, "KURASI · KARTU KOLEKSI DENGAN QR", W / 2f, 1308,
                paint(Fonts.bold(c), 26, Neo.STAGE_MUTED));
        return bmp;
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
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

    private static void fill(Canvas cv, RectF r, int color, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawRoundRect(r, radius, radius, p);
    }
}
