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
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Repo;

/**
 * Laporan koleksi A4: ringkasan lalu satu baris per barang yang dimiliki, lengkap dengan foto, harga, nilai,
 * garansi, dan peminjamnya. Berguna sebagai arsip atau bukti kepemilikan.
 */
public final class ReportPdf {
    private ReportPdf() {}

    // A4 dalam poin (1/72 inci)
    private static final int PAGE_W = 595, PAGE_H = 842;
    private static final float LEFT = 40, RIGHT = PAGE_W - 40;
    private static final float ROW = 66, PHOTO = 54;
    private static final float FIRST_TOP = 150, NEXT_TOP = 62, BOTTOM = PAGE_H - 46;

    /** Banyak baris yang muat di halaman pertama atau halaman lanjutan. */
    static int rowsOnPage(boolean first) {
        return (int) ((BOTTOM - (first ? FIRST_TOP : NEXT_TOP)) / ROW);
    }

    /** Jumlah halaman untuk sekian barang. Selalu minimal satu. */
    static int pageCount(int items) {
        int rest = Math.max(0, items - rowsOnPage(true));
        return 1 + (rest + rowsOnPage(false) - 1) / rowsOnPage(false);
    }

    /** Tulis laporan ke [out] dan kembalikan jumlah barangnya. Jalankan di thread latar. */
    public static int write(Context c, OutputStream out, boolean withMoney) throws IOException {
        Repo repo = Repo.get(c);
        List<Item> items = new ArrayList<>(repo.items(0, Models.S_OWNED, null, Repo.SORT_NAME));
        // dikelompokkan per koleksi; urutan nama di dalamnya tetap karena pengurutan ini stabil
        Collections.sort(items, (a, b) -> a.collectionName.compareToIgnoreCase(b.collectionName));

        PdfDocument doc = new PdfDocument();
        try {
            int pages = pageCount(items.size()), index = 0;
            for (int p = 0; p < pages; p++) {
                PdfDocument.Page page = doc.startPage(
                        new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, p + 1).create());
                Canvas cv = page.getCanvas();
                float y;
                if (p == 0) {
                    header(c, cv, repo, items.size(), withMoney);
                    y = FIRST_TOP;
                } else {
                    cv.drawText("LAPORAN KOLEKSI (lanjutan)", LEFT, 46,
                            paint(Fonts.bold(c), 10, Neo.MUTED_ON_FILL));
                    y = NEXT_TOP;
                }
                for (int n = 0; n < rowsOnPage(p == 0) && index < items.size(); n++, index++, y += ROW) {
                    row(c, cv, repo, items.get(index), y, withMoney);
                }
                if (items.isEmpty()) {
                    cv.drawText("Belum ada barang yang dimiliki.", LEFT, y + 20,
                            paint(Fonts.semi(c), 12, Neo.ON_FILL));
                }
                TextPaint foot = paint(Fonts.semi(c), 9, Neo.MUTED_ON_FILL);
                cv.drawText("Dibuat dengan Kurasi", LEFT, PAGE_H - 24, foot);
                String number = "Halaman " + (p + 1) + " dari " + pages;
                cv.drawText(number, RIGHT - foot.measureText(number), PAGE_H - 24, foot);
                doc.finishPage(page);
            }
            doc.writeTo(out);
        } finally {
            doc.close();
        }
        return items.size();
    }

    private static void header(Context c, Canvas cv, Repo repo, int count, boolean withMoney) {
        cv.drawText("LAPORAN KOLEKSI", LEFT, 68, paint(Fonts.display(c), 34, Neo.ON_FILL));
        cv.drawText("Dibuat " + Fmt.date(System.currentTimeMillis()), LEFT, 86,
                paint(Fonts.semi(c), 11, Neo.MUTED_ON_FILL));
        Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
        box.setColor(0xFFF1EEE6);
        cv.drawRoundRect(new RectF(LEFT, 100, RIGHT, 136), 8, 8, box);
        String summary = count + " barang dimiliki";
        if (withMoney) {
            summary += "   ·   Modal " + Fmt.rp(repo.ownedSpend()) + "   ·   Nilai sekarang " + Fmt.rp(repo.totalValue());
        }
        TextPaint s = paint(Fonts.bold(c), 11, Neo.ON_FILL);
        cv.drawText(fit(summary, s, RIGHT - LEFT - 24), LEFT + 12, 122, s);
    }

    private static void row(Context c, Canvas cv, Repo repo, Item it, float y, boolean withMoney) {
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0xFFD9D5CA);
        line.setStrokeWidth(0.8f);
        cv.drawLine(LEFT, y, RIGHT, y, line);

        RectF frame = new RectF(LEFT, y + 6, LEFT + PHOTO, y + 6 + PHOTO);
        Bitmap photo = ImageStore.load(it.photo, 300);
        if (photo != null) {
            // foto utuh di tengah bingkai, perbandingannya tetap
            float scale = Math.min(PHOTO / photo.getWidth(), PHOTO / photo.getHeight());
            float w = photo.getWidth() * scale, h = photo.getHeight() * scale;
            cv.drawBitmap(photo, null, new RectF(frame.centerX() - w / 2, frame.centerY() - h / 2,
                    frame.centerX() + w / 2, frame.centerY() + h / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
            empty.setColor(0xFFF1EEE6);
            cv.drawRoundRect(frame, 6, 6, empty);
            TextPaint t = paint(Fonts.semi(c), 8, Neo.MUTED_ON_FILL);
            cv.drawText("Tanpa foto", frame.centerX() - t.measureText("Tanpa foto") / 2, frame.centerY() + 3, t);
        }

        float x = frame.right + 12;
        float moneyW = withMoney ? 140 : 0;
        float textW = RIGHT - x - moneyW;
        TextPaint name = paint(Fonts.bold(c), 12, Neo.ON_FILL);
        TextPaint small = paint(Fonts.semi(c), 9.5f, Neo.MUTED_ON_FILL);
        cv.drawText(fit(it.name, name, textW), x, y + 19, name);
        cv.drawText(fit(it.code + "  ·  " + it.collectionName + "  ·  " + Fmt.cap(it.condition), small, textW),
                x, y + 33, small);
        String bought = it.acquiredAt > 0 ? "Dibeli " + Fmt.date(it.acquiredAt) : "";
        if (!it.store.isEmpty()) bought += (bought.isEmpty() ? "Toko " : " di ") + it.store;
        cv.drawText(fit(bought, small, textW), x, y + 46, small);
        String extra = it.warrantyUntil > System.currentTimeMillis()
                ? "Garansi sampai " + Fmt.date(it.warrantyUntil) : "";
        Loan loan = it.loaned ? repo.activeLoan(it.id) : null;
        if (loan != null) extra += (extra.isEmpty() ? "" : "  ·  ") + "Dipinjam " + loan.borrower;
        cv.drawText(fit(extra, small, textW), x, y + 59, small);

        if (withMoney) {
            TextPaint big = paint(Fonts.bold(c), 12, Neo.ON_FILL);
            right(cv, Fmt.rp(it.value), y + 19, big);
            right(cv, "nilai sekarang", y + 33, small);
            right(cv, "beli " + Fmt.rp(it.price), y + 46, small);
        }
    }

    private static void right(Canvas cv, String s, float baseline, TextPaint p) {
        cv.drawText(s, RIGHT - p.measureText(s), baseline, p);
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
