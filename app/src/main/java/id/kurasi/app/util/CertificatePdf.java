package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.ItemPhotos;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/**
 * Lembar catatan kepemilikan satu barang (A4): foto, data, nota, dan QR-nya. Berguna untuk arsip, jual beli,
 * atau lampiran laporan kehilangan. Ini catatan buatan pemilik sendiri, bukan dokumen resmi, dan lembarnya
 * menyatakan itu.
 */
public final class CertificatePdf {
    private CertificatePdf() {}

    private static final int PAGE_W = 595, PAGE_H = 842;
    private static final float LEFT = 44, RIGHT = PAGE_W - 44;

    /** Jalankan di thread latar karena memuat foto. */
    public static void write(Context c, Item it, Models.Collection col, OutputStream out, boolean withMoney)
            throws IOException {
        PdfDocument doc = new PdfDocument();
        try {
            PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
            draw(c, page.getCanvas(), it, col, withMoney);
            doc.finishPage(page);
            doc.writeTo(out);
        } finally {
            doc.close();
        }
    }

    private static void draw(Context c, Canvas cv, Item it, Models.Collection col, boolean withMoney) {
        Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
        band.setColor(Neo.STAGE);
        cv.drawRect(0, 0, PAGE_W, 96, band);
        cv.drawText("CATATAN KEPEMILIKAN", LEFT, 52, paint(Fonts.display(c), 30, Neo.STAGE_TEXT));
        cv.drawText("Dibuat dengan Kurasi pada " + Fmt.date(System.currentTimeMillis()), LEFT, 74,
                paint(Fonts.semi(c), 10, Neo.STAGE_MUTED));

        // foto utama di kiri, QR di kanan
        RectF frame = new RectF(LEFT, 120, LEFT + 250, 370);
        photo(c, cv, it.photo, frame);
        Bitmap qr = QrUtil.bitmap(QrUtil.payload(it.code), 360);
        RectF qrBox = new RectF(RIGHT - 110, 120, RIGHT, 230);
        cv.drawBitmap(qr, null, qrBox, new Paint());
        TextPaint code = paint(Fonts.display(c), 22, Neo.ON_FILL);
        cv.drawText(it.code, qrBox.centerX() - code.measureText(it.code) / 2, 256, code);

        float x = frame.right + 18;
        TextPaint name = paint(Fonts.display(c), 24, Neo.ON_FILL);
        float y = 300;
        for (String line : wrap(it.name, name, RIGHT - x, 2)) {
            cv.drawText(line, x, y, name);
            y += 26;
        }
        cv.drawText(fit(col == null ? it.collectionName : col.name, paint(Fonts.semi(c), 12, Neo.ON_FILL),
                RIGHT - x), x, y + 4, paint(Fonts.semi(c), 12, Neo.MUTED_ON_FILL));

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Kondisi", Fmt.cap(it.condition)});
        if (it.acquiredAt > 0) rows.add(new String[]{"Tanggal beli", Fmt.date(it.acquiredAt)});
        if (!it.store.isEmpty()) rows.add(new String[]{"Toko", it.store});
        if (withMoney) {
            rows.add(new String[]{"Harga beli", Fmt.rp(it.price)});
            rows.add(new String[]{"Nilai sekarang", Fmt.rp(it.value)});
        }
        if (it.warrantyUntil > 0) rows.add(new String[]{"Garansi sampai", Fmt.date(it.warrantyUntil)});
        if (col != null) {
            for (Models.FieldDef f : col.fields) {
                String v = it.values.get(f.id);
                if (v == null || v.trim().isEmpty()) continue;
                if (Models.T_DATE.equals(f.type)) v = Fmt.fromStoredDate(v, false);
                rows.add(new String[]{f.name, v});
            }
        }
        if (!it.note.isEmpty()) rows.add(new String[]{"Catatan", it.note});

        // dua puluh baris paling banyak supaya tetap satu halaman bersama nota
        Paint line = new Paint();
        line.setColor(0xFFD9D5CA);
        TextPaint label = paint(Fonts.semi(c), 10, Neo.MUTED_ON_FILL);
        TextPaint value = paint(Fonts.bold(c), 11, Neo.ON_FILL);
        y = 404;
        for (int i = 0; i < Math.min(rows.size(), 16); i++) {
            cv.drawLine(LEFT, y - 13, RIGHT, y - 13, line);
            cv.drawText(fit(rows.get(i)[0], label, 120), LEFT, y, label);
            cv.drawText(fit(rows.get(i)[1], value, RIGHT - LEFT - 134), LEFT + 134, y, value);
            y += 20;
        }

        // foto lain dan nota di bagian bawah
        List<String> more = ItemPhotos.all(it);
        if (!more.isEmpty()) more.remove(0);
        if (!it.receiptPhoto.isEmpty()) more.add(0, it.receiptPhoto);
        float top = Math.max(y + 8, 640);
        if (!more.isEmpty() && top < 690) {
            cv.drawText(it.receiptPhoto.isEmpty() ? "Foto lain" : "Nota dan foto lain", LEFT, top, label);
            float size = Math.min(96, PAGE_H - 70 - top - 8);
            float px = LEFT;
            for (int i = 0; i < more.size() && px + size <= RIGHT; i++, px += size + 10) {
                photo(c, cv, more.get(i), new RectF(px, top + 8, px + size, top + 8 + size));
            }
        }

        TextPaint foot = paint(Fonts.semi(c), 8.5f, Neo.MUTED_ON_FILL);
        cv.drawText("Lembar ini disusun dari catatan pribadi pemilik di aplikasi Kurasi.", LEFT, PAGE_H - 40, foot);
        cv.drawText("Bukan dokumen resmi dan tidak menggantikan bukti pembelian asli.", LEFT, PAGE_H - 28, foot);
    }

    /** Foto utuh di tengah bingkai, perbandingannya tetap. */
    private static void photo(Context c, Canvas cv, String path, RectF frame) {
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(0xFFF1EEE6);
        cv.drawRoundRect(frame, 8, 8, back);
        Bitmap b = ImageStore.load(path, 700);
        if (b == null) {
            TextPaint t = paint(Fonts.semi(c), 9, Neo.MUTED_ON_FILL);
            cv.drawText("Tanpa foto", frame.centerX() - t.measureText("Tanpa foto") / 2, frame.centerY(), t);
            return;
        }
        float scale = Math.min(frame.width() / b.getWidth(), frame.height() / b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        cv.drawBitmap(b, null, new RectF(frame.centerX() - w / 2, frame.centerY() - h / 2,
                frame.centerX() + w / 2, frame.centerY() + h / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    private static List<String> wrap(String text, TextPaint p, float width, int maxLines) {
        List<String> out = new ArrayList<>();
        String rest = text.trim();
        while (!rest.isEmpty() && out.size() < maxLines - 1) {
            int n = p.breakText(rest, true, width, null);
            if (n >= rest.length()) break;
            int space = rest.lastIndexOf(' ', n);
            if (space > 0) n = space;
            out.add(rest.substring(0, n).trim());
            rest = rest.substring(n).trim();
        }
        if (!rest.isEmpty()) out.add(fit(rest, p, width));
        return out;
    }

    private static String fit(String s, TextPaint p, float width) {
        return TextUtils.ellipsize(s.replace('\n', ' '), p, width, TextUtils.TruncateAt.END).toString();
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }
}
