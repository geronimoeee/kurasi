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
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;

/**
 * Rencana pewarisan dalam PDF A4: tiap penerima beserta barangnya, tempat barang disimpan, dan pesannya.
 * Barang yang belum ditentukan penerimanya ditulis paling akhir supaya tidak terlupa.
 */
public final class HeirPdf {
    private HeirPdf() {}

    private static final int PAGE_W = 595, PAGE_H = 842;
    private static final float LEFT = 40, RIGHT = PAGE_W - 40;
    private static final float ROW = 66, PHOTO = 54, GROUP = 40, TOP = 62, BOTTOM = PAGE_H - 46;

    /** Tulis ke [out] dan kembalikan jumlah barang yang sudah ada penerimanya. Jalankan di thread latar. */
    public static int write(Context c, OutputStream out, boolean withMoney) throws IOException {
        List<Item> items = Repo.get(c).items(0, Models.S_OWNED, null, Repo.SORT_NAME);
        Map<String, List<Item>> groups = Heirs.group(items);
        int assigned = 0;
        for (Map.Entry<String, List<Item>> g : groups.entrySet()) if (!g.getKey().isEmpty()) assigned += g.getValue().size();

        PdfDocument doc = new PdfDocument();
        try {
            Pager p = new Pager(c, doc);
            header(c, p.canvas, groups, assigned, items.size(), withMoney);
            p.y = 150;
            for (Map.Entry<String, List<Item>> g : groups.entrySet()) {
                p.ensure(GROUP + ROW);
                groupTitle(c, p.canvas, g.getKey(), g.getValue(), p.y, withMoney);
                p.y += GROUP;
                for (Item it : g.getValue()) {
                    p.ensure(ROW);
                    row(c, p.canvas, it, p.y, withMoney);
                    p.y += ROW;
                }
                p.y += 8;
            }
            if (items.isEmpty()) {
                p.canvas.drawText("Belum ada barang yang dimiliki.", LEFT, p.y + 20, paint(Fonts.semi(c), 12, Neo.ON_FILL));
            }
            p.finish();
            doc.writeTo(out);
        } finally {
            doc.close();
        }
        return assigned;
    }

    /** Halaman berjalan; halaman baru dibuka kalau sisa ruangnya kurang. */
    private static final class Pager {
        final Context c;
        final PdfDocument doc;
        PdfDocument.Page page;
        Canvas canvas;
        float y;
        int number;

        Pager(Context c, PdfDocument doc) {
            this.c = c;
            this.doc = doc;
            open();
        }

        void open() {
            number++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, number).create());
            canvas = page.getCanvas();
            if (number > 1) {
                canvas.drawText("RENCANA PEWARISAN (lanjutan)", LEFT, 46, paint(Fonts.bold(c), 10, Neo.MUTED_ON_FILL));
            }
            y = TOP;
        }

        void ensure(float space) {
            if (y + space <= BOTTOM) return;
            finish();
            open();
        }

        void finish() {
            TextPaint foot = paint(Fonts.semi(c), 9, Neo.MUTED_ON_FILL);
            canvas.drawText("Dibuat dengan Kurasi · bukan dokumen hukum", LEFT, PAGE_H - 24, foot);
            String n = "Halaman " + number;
            canvas.drawText(n, RIGHT - foot.measureText(n), PAGE_H - 24, foot);
            doc.finishPage(page);
        }
    }

    private static void header(Context c, Canvas cv, Map<String, List<Item>> groups, int assigned, int total,
                               boolean withMoney) {
        cv.drawText("RENCANA PEWARISAN", LEFT, 68, paint(Fonts.display(c), 34, Neo.ON_FILL));
        cv.drawText("Dibuat " + Fmt.date(System.currentTimeMillis()), LEFT, 86, paint(Fonts.semi(c), 11, Neo.MUTED_ON_FILL));
        Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
        box.setColor(0xFFF1EEE6);
        cv.drawRoundRect(new RectF(LEFT, 100, RIGHT, 136), 8, 8, box);
        int people = groups.size() - (groups.containsKey("") ? 1 : 0);
        String summary = assigned + " dari " + total + " barang sudah ada penerimanya, untuk " + people + " orang";
        TextPaint s = paint(Fonts.bold(c), 11, Neo.ON_FILL);
        cv.drawText(fit(summary, s, RIGHT - LEFT - 24), LEFT + 12, 122, s);
    }

    private static void groupTitle(Context c, Canvas cv, String heir, List<Item> items, float y, boolean withMoney) {
        TextPaint t = paint(Fonts.display(c), 20, Neo.ON_FILL);
        String title = heir.isEmpty() ? "BELUM DITENTUKAN" : "UNTUK " + heir.toUpperCase(java.util.Locale.ROOT);
        cv.drawText(fit(title, t, RIGHT - LEFT - 160), LEFT, y + 26, t);
        TextPaint small = paint(Fonts.semi(c), 10, Neo.MUTED_ON_FILL);
        String meta = items.size() + " barang" + (withMoney ? " · " + Fmt.rp(Heirs.value(items)) : "");
        cv.drawText(meta, RIGHT - small.measureText(meta), y + 26, small);
    }

    private static void row(Context c, Canvas cv, Item it, float y, boolean withMoney) {
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0xFFD9D5CA);
        line.setStrokeWidth(0.8f);
        cv.drawLine(LEFT, y, RIGHT, y, line);
        RectF frame = new RectF(LEFT, y + 6, LEFT + PHOTO, y + 6 + PHOTO);
        Bitmap photo = ImageStore.load(it.photo, 300);
        if (photo != null) {
            float scale = Math.min(PHOTO / photo.getWidth(), PHOTO / photo.getHeight());
            float w = photo.getWidth() * scale, h = photo.getHeight() * scale;
            cv.drawBitmap(photo, null, new RectF(frame.centerX() - w / 2, frame.centerY() - h / 2,
                    frame.centerX() + w / 2, frame.centerY() + h / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
            empty.setColor(0xFFF1EEE6);
            cv.drawRoundRect(frame, 6, 6, empty);
        }
        float x = frame.right + 12;
        float moneyW = withMoney ? 110 : 0;
        float textW = RIGHT - x - moneyW;
        TextPaint name = paint(Fonts.bold(c), 12, Neo.ON_FILL);
        TextPaint small = paint(Fonts.semi(c), 9.5f, Neo.MUTED_ON_FILL);
        cv.drawText(fit(it.name, name, textW), x, y + 19, name);
        cv.drawText(fit(it.code + "  ·  " + it.collectionName + "  ·  " + Fmt.cap(it.condition), small, textW),
                x, y + 33, small);
        cv.drawText(fit(it.location.isEmpty() ? "Tempat simpan belum dicatat" : "Disimpan di " + it.location,
                small, textW), x, y + 46, small);
        if (!it.heirNote.isEmpty()) cv.drawText(fit("Pesan: " + it.heirNote, small, textW), x, y + 59, small);
        if (withMoney) {
            TextPaint big = paint(Fonts.bold(c), 12, Neo.ON_FILL);
            String v = Fmt.rp(it.value);
            cv.drawText(v, RIGHT - big.measureText(v), y + 19, big);
        }
    }

    private static String fit(String s, TextPaint p, float width) {
        return TextUtils.ellipsize(s, p, width, TextUtils.TruncateAt.END).toString();
    }

    private static TextPaint paint(android.graphics.Typeface face, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(size);
        p.setColor(color);
        return p;
    }
}
