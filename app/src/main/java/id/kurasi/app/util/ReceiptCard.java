package id.kurasi.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.data.Models.Loan;

/** Gambar bukti pinjam selebar 1080 untuk dibagikan: QR besar di atas, rincian di bawahnya. Tanpa angka rupiah. */
public final class ReceiptCard {
    private ReceiptCard() {}

    private static final int W = 1080;
    private static final float LEFT = 72, RIGHT = W - 72;
    private static final int PANEL = 0xFF23212E;
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A};
    /** Barang yang digambar; sisanya cukup disebut jumlahnya karena semuanya sudah ada di QR. */
    private static final int ROWS = 5;
    private static final float QR_TOP = 250, QR_BOX = 720, ROW_H = 132;

    public static Bitmap build(Context c, String owner, List<Loan> loans, String qrText) {
        int rows = Math.min(loans.size(), ROWS);
        boolean more = loans.size() > rows;
        boolean hasOwner = owner != null && !owner.trim().isEmpty();
        float infoTop = QR_TOP + QR_BOX + 70;
        float listTop = infoTop + (hasOwner ? 220 : 110);
        float end = listTop + rows * (ROW_H + 18) + (more ? 60 : 0);
        int h = (int) (end + 110);

        Bitmap bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Neo.STAGE);
        Paint foil = new Paint(Paint.ANTI_ALIAS_FLAG);
        foil.setShader(new LinearGradient(0, 0, W, 0, FOIL, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, 14, foil);

        Typeface display = Fonts.display(c), bold = Fonts.bold(c), semi = Fonts.semi(c);
        text(cv, "BUKTI PINJAM", LEFT, 150, paint(display, 104, Neo.STAGE_TEXT), RIGHT - LEFT);
        text(cv, "KURASI · TERBACA TANPA INTERNET", LEFT, 204, paint(bold, 30, Neo.STAGE_MUTED), RIGHT - LEFT);

        // QR di atas latar putih dengan tepi kosong supaya mudah dipindai
        RectF box = new RectF((W - QR_BOX) / 2f, QR_TOP, (W + QR_BOX) / 2f, QR_TOP + QR_BOX);
        fill(cv, box, Neo.WHITE, 36);
        int qrSize = (int) (QR_BOX - 96);
        Bitmap qr = QrUtil.textBitmap(qrText, qrSize);
        cv.drawBitmap(qr, box.left + 48, box.top + 48, null);

        Loan first = loans.get(0);
        float y = infoTop;
        y = info(cv, bold, semi, "PEMINJAM", first.borrower, y);
        if (hasOwner) y = info(cv, bold, semi, "PEMILIK", owner.trim(), y);

        for (int i = 0; i < rows; i++) {
            Loan l = loans.get(i);
            RectF row = new RectF(LEFT, y, RIGHT, y + ROW_H);
            fill(cv, row, PANEL, 28);
            float room = row.width() - 64;
            text(cv, l.itemName.toUpperCase(Locale.ROOT), row.left + 32, row.top + 62,
                    paint(display, 50, Neo.STAGE_TEXT), room);
            text(cv, (l.itemCode + " · KEMBALI " + Fmt.date(l.dueAt)).toUpperCase(Locale.ROOT), row.left + 32,
                    row.top + 108, paint(bold, 30, Neo.ACCENT), room);
            y += ROW_H + 18;
        }
        if (more) {
            text(cv, "Dan " + (loans.size() - rows) + " barang lain, semuanya tercatat di QR.", LEFT, y + 34,
                    paint(semi, 34, Neo.STAGE_MUTED), RIGHT - LEFT);
        }
        center(cv, "Scan QR dengan kamera HP untuk membaca bukti ini.", W / 2f, h - 54,
                paint(semi, 32, Neo.STAGE_MUTED));
        return bmp;
    }

    private static float info(Canvas cv, Typeface bold, Typeface semi, String label, String value, float y) {
        text(cv, label, LEFT, y + 30, paint(bold, 28, Neo.STAGE_MUTED), RIGHT - LEFT);
        text(cv, value, LEFT, y + 86, paint(semi, 50, Neo.STAGE_TEXT), RIGHT - LEFT);
        return y + 110;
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
        String fit = TextUtils.ellipsize(s, p, RIGHT - LEFT, TextUtils.TruncateAt.END).toString();
        cv.drawText(fit, cx - p.measureText(fit) / 2, baseline, p);
    }

    private static void fill(Canvas cv, RectF r, int color, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawRoundRect(r, radius, radius, p);
    }
}
