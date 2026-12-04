package id.kurasi.app.util;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Label QR untuk rak atau kotak: dipindai dari tab Scan untuk melihat barang yang disimpan di sana. */
public final class LocationLabel {
    private LocationLabel() {}

    private static final int W = 900, H = 1140;

    public static Bitmap bitmap(String location) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        draw(new Canvas(out), location);
        return out;
    }

    /** Satu halaman A6 berisi label, untuk dicetak. */
    public static PdfDocument pdf(String location) {
        PdfDocument doc = new PdfDocument();
        // A6 dalam point: 105 x 148 mm
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(298, 420, 1).create());
        Canvas c = page.getCanvas();
        float scale = Math.min(258f / W, 380f / H);
        c.translate((298 - W * scale) / 2f, (420 - H * scale) / 2f);
        c.scale(scale, scale);
        draw(c, location);
        doc.finishPage(page);
        return doc;
    }

    private static void draw(Canvas c, String location) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(Color.WHITE);
        // sudut di luar bingkai dibiarkan transparan, supaya rapi di atas latar apa pun
        c.drawRoundRect(14, 14, W - 14, H - 14, 48, 48, bg);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(Color.rgb(17, 17, 18));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(8);
        c.drawRoundRect(14, 14, W - 14, H - 14, 48, 48, line);

        Bitmap qr = QrUtil.textBitmap(QrUtil.locationPayload(location), 700);
        c.drawBitmap(qr, (W - qr.getWidth()) / 2f, 70, null);

        TextPaint small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        small.setColor(Color.rgb(90, 90, 96));
        small.setTextSize(30);
        small.setLetterSpacing(0.12f);
        small.setTextAlign(Paint.Align.CENTER);
        c.drawText("LOKASI SIMPAN · KURASI", W / 2f, 820, small);

        // nama lokasi panjang dipecah ke dua baris, lalu diperkecil kalau masih terlalu tinggi
        TextPaint big = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        big.setColor(Color.rgb(17, 17, 18));
        big.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        float size = 76;
        StaticLayout text;
        do {
            big.setTextSize(size);
            text = StaticLayout.Builder.obtain(location, 0, location.length(), big, W - 120)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END).build();
            size -= 6;
        } while (text.getHeight() > 220 && size > 34);
        c.save();
        c.translate(60, 860 + (220 - text.getHeight()) / 2f);
        text.draw(c);
        c.restore();
    }
}
