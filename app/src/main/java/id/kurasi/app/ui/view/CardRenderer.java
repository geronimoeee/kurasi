package id.kurasi.app.ui.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Locale;

import id.kurasi.app.data.Models;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Fonts;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.QrUtil;
import id.kurasi.app.util.Rarity;

/**
 * Menggambar kartu koleksi langsung di Canvas. Dipakai oleh tampilan layar (CardView)
 * dan oleh ekspor gambar untuk dibagikan, jadi hasilnya selalu sama.
 */
public final class CardRenderer {
    private CardRenderer() {}

    /** Data yang dibutuhkan kartu. */
    public static class Data {
        public String code = "";
        public String name = "";
        public String priceText = "";
        public Rarity tier = Rarity.COMMON;
        public int score;
        public Bitmap photo;
        /** True selama foto masih dibaca di thread latar, supaya tidak sempat digambar sebagai "tanpa foto". */
        public boolean photoLoading;
        /** Versi buram foto untuk mengisi sisa bingkai, dibuat saat pertama kali dibutuhkan. */
        private Bitmap blur, blurSource;
        /** Tiga kotak statistik: {label, nilai}. */
        public String[][] stats = new String[3][2];
        /** Baris rincian untuk sisi belakang: {label, nilai}. */
        public final java.util.List<String[]> details = new java.util.ArrayList<>();
        /** QR sisi belakang, dibuat saat pertama kali digambar. */
        Bitmap qr;

        public static Data from(Context c, Models.Item it, Models.Collection col) {
            Data d = withoutPhoto(it, col);
            d.photo = ImageStore.load(it.photo, 700);
            return d;
        }

        /** Seperti from(...) tanpa membaca berkas foto, untuk daftar yang memuat fotonya belakangan. */
        public static Data withoutPhoto(Models.Item it, Models.Collection col) {
            Data d = new Data();
            d.code = it.code.isEmpty() ? "NEW" : it.code;
            d.name = it.name.isEmpty() ? "NAMA ITEM" : it.name;
            d.tier = Rarity.of(it.score);
            d.score = it.score;
            d.priceText = Fmt.rpJt(it.price).toUpperCase(Locale.ROOT) + " · " + it.condition;

            String l1 = "STATUS";
            String v1 = Models.S_WISHLIST.equals(it.status) ? "WISHLIST"
                    : Models.S_SOLD.equals(it.status) ? "TERJUAL" : "DIMILIKI";
            if (col != null) {
                for (Models.FieldDef f : col.fields) {
                    String v = it.values.get(f.id);
                    if (v != null && !v.trim().isEmpty()) {
                        l1 = f.name.toUpperCase(Locale.ROOT);
                        v1 = v;
                        break;
                    }
                }
            }
            d.stats[0] = new String[]{l1, v1};
            d.stats[1] = new String[]{"KONDISI", it.condition};
            d.stats[2] = new String[]{"HARGA", Fmt.jt(it.price).toUpperCase(Locale.ROOT)};
            if (col != null) {
                for (Models.FieldDef f : col.fields) {
                    String v = it.values.get(f.id);
                    if (v == null || v.trim().isEmpty()) continue;
                    if (Models.T_DATE.equals(f.type)) {
                        try {
                            v = Fmt.date(Long.parseLong(v));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    d.details.add(new String[]{f.name, v});
                }
            }
            d.details.add(new String[]{"Kondisi", Fmt.cap(it.condition)});
            d.details.add(new String[]{"Harga beli", Fmt.rp(it.price)});
            if (it.acquiredAt > 0) d.details.add(new String[]{"Tanggal beli", Fmt.date(it.acquiredAt)});
            return d;
        }
    }

    /** Rasio tinggi/lebar kartu penuh. Tinggi kartu mini dihitung compactHeight(). */
    public static final float RATIO_FULL = 1.4f;

    private static TextPaint text(Context c, int kind, float size, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(kind == 0 ? Fonts.display(c) : kind == 1 ? Fonts.bold(c) : Fonts.semi(c));
        p.setTextSize(size);
        p.setColor(color);
        if (kind != 0) p.setLetterSpacing(0.03f);
        return p;
    }

    /** Ruang nama selalu setinggi dua baris, supaya bingkai foto semua kartu sama besar. */
    private static float nameAreaHeight(TextPaint paint) {
        return StaticLayout.Builder.obtain("A\nA", 0, 3, paint, 10_000)
                .setLineSpacing(0, 0.95f).build().getHeight();
    }

    /** Tinggi kartu mini untuk lebar [w] supaya bingkai fotonya kotak. Ukurannya sama dengan yang dipakai draw(). */
    public static float compactHeight(Context ctx, float w) {
        float f = w / 170f;
        float s = 4 * f, pad = 8 * f, gap = 8 * f;
        float pillH = 10 * f * 2.1f;
        float photoSide = w - s - 2 * pad;
        float lower = nameAreaHeight(text(ctx, 0, 22 * f, Neo.ON_FILL)) + 14 * f;
        return pad + pillH + gap + photoSide + gap + lower + pad + s;
    }

    public static Bitmap toBitmap(Context c, Data d, int widthPx) {
        int h = Math.round(widthPx * RATIO_FULL);
        Bitmap bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888);
        draw(c, new Canvas(bmp), widthPx, h, false, d, true);
        return bmp;
    }

    public static void draw(Context ctx, Canvas cv, float w, float h, boolean compact, Data d) {
        draw(ctx, cv, w, h, compact, d, false);
    }

    /** export = true: untuk gambar yang dibagikan, selalu memakai garis gelap (tidak mengikuti tema). */
    public static void draw(Context ctx, Canvas cv, float w, float h, boolean compact, Data d, boolean export) {
        final int outline = export ? Neo.ON_FILL : Neo.INK;
        float f = compact ? w / 170f : w / 300f;
        float s = (compact ? 4 : 6) * f;       // bayangan keras
        float stroke = (compact ? 2.5f : 3f) * f;
        float radius = (compact ? 18 : 24) * f;
        float fw = w - s, fh = h - s;           // ukuran kartu tanpa bayangan
        float pad = (compact ? 8 : 14) * f;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(outline);

        // bayangan + badan kartu
        fill.setColor(outline);
        cv.drawRoundRect(new RectF(s, s, w, h), radius, radius, fill);
        fill.setColor(d.tier.color);
        RectF body = new RectF(stroke / 2, stroke / 2, fw - stroke / 2, fh - stroke / 2);
        cv.drawRoundRect(body, radius, radius, fill);
        line.setStrokeWidth(stroke);
        cv.drawRoundRect(body, radius, radius, line);

        // header: kode kiri, tier kanan
        float hs = (compact ? 10 : 11) * f;
        TextPaint mono = text(ctx, 1, hs, Neo.ON_FILL);
        float pillH = hs * 2.1f;
        float cy = pad + pillH / 2;
        cv.drawText(TextUtils.ellipsize(d.code, mono, fw * 0.5f, TextUtils.TruncateAt.END).toString(),
                pad, cy + hs * 0.36f, mono);
        TextPaint pillText = text(ctx, 1, hs, Neo.LIGHT);
        String tierLabel = d.tier.label;
        float pw = pillText.measureText(tierLabel) + hs * 1.6f;
        fill.setColor(Neo.ON_FILL);
        cv.drawRoundRect(new RectF(fw - pad - pw, pad, fw - pad, pad + pillH), pillH, pillH, fill);
        cv.drawText(tierLabel, fw - pad - pw + hs * 0.8f, cy + hs * 0.36f, pillText);

        // blok bawah: nama + (harga | statistik)
        float nameSize = (compact ? 22 : 40) * f;
        TextPaint namePaint = text(ctx, 0, nameSize, Neo.ON_FILL);
        StaticLayout nameLayout = StaticLayout.Builder
                .obtain(d.name.toUpperCase(Locale.ROOT), 0, d.name.length(), namePaint, Math.max(1, Math.round(fw - 2 * pad)))
                .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END)
                .setLineSpacing(0, 0.95f).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
        float gap = (compact ? 8 : 12) * f;
        float nameArea = nameAreaHeight(namePaint);
        float lowerH = nameArea;
        float statH = 0;
        if (compact) {
            lowerH += 4 * f + (10 * f);
        } else {
            statH = 48 * f;
            lowerH += gap + statH;
        }
        float photoTop = pad + pillH + gap;
        float photoBottom = fh - pad - lowerH - gap;
        RectF photo = new RectF(pad, photoTop, fw - pad, Math.max(photoTop + 20 * f, photoBottom));
        drawPhoto(ctx, cv, photo, (compact ? 12 : 16) * f, (compact ? 2 : 2.5f) * f, f, d);

        // skor (hanya kartu penuh)
        if (!compact) drawScore(ctx, cv, photo, f, d.score);

        // nama
        cv.save();
        cv.translate(pad, photo.bottom + gap);
        nameLayout.draw(cv);
        cv.restore();
        float afterName = photo.bottom + gap + nameArea;

        if (compact) {
            TextPaint price = text(ctx, 1, 10 * f, Neo.ON_FILL);
            String t = TextUtils.ellipsize(d.priceText, price, fw - 2 * pad, TextUtils.TruncateAt.END).toString();
            cv.drawText(t, pad, afterName + 4 * f + 9 * f, price);
        } else {
            float bw = (fw - 2 * pad - 2 * 8 * f) / 3f;
            float top = afterName + gap;
            for (int i = 0; i < 3; i++) {
                float l = pad + i * (bw + 8 * f);
                RectF box = new RectF(l, top, l + bw, top + statH);
                fill.setColor(Neo.WHITE);
                cv.drawRoundRect(box, 12 * f, 12 * f, fill);
                line.setColor(Neo.ON_FILL);
                line.setStrokeWidth(2 * f);
                cv.drawRoundRect(box, 12 * f, 12 * f, line);
                TextPaint lab = text(ctx, 1, 10 * f, Neo.MUTED_ON_FILL);
                cv.drawText(TextUtils.ellipsize(d.stats[i][0], lab, bw - 16 * f, TextUtils.TruncateAt.END).toString(),
                        l + 10 * f, top + 14 * f, lab);
                float vs = 26 * f;
                TextPaint val = text(ctx, 0, vs, Neo.ON_FILL);
                String v = d.stats[i][1].toUpperCase(Locale.ROOT);
                while (val.measureText(v) > bw - 16 * f && vs > 14 * f) {
                    vs -= f;
                    val.setTextSize(vs);
                }
                // isian yang sangat panjang (misalnya nama penulis) dipotong dengan "…", isi lengkapnya ada di Rincian
                v = TextUtils.ellipsize(v, val, bw - 16 * f, TextUtils.TruncateAt.END).toString();
                cv.drawText(v, l + 10 * f, top + statH - 9 * f, val);
            }
        }
    }

    /** Sisi belakang kartu: kode QR dan rincian barang. Ukurannya sama dengan sisi depan. */
    public static void drawBack(Context ctx, Canvas cv, float w, float h, Data d) {
        float f = w / 300f;
        float s = 6 * f, stroke = 3f * f, radius = 24 * f, pad = 14 * f;
        float fw = w - s, fh = h - s;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(Neo.INK);

        fill.setColor(Neo.INK);
        cv.drawRoundRect(new RectF(s, s, w, h), radius, radius, fill);
        fill.setColor(d.tier.color);
        RectF body = new RectF(stroke / 2, stroke / 2, fw - stroke / 2, fh - stroke / 2);
        cv.drawRoundRect(body, radius, radius, fill);
        line.setStrokeWidth(stroke);
        cv.drawRoundRect(body, radius, radius, line);

        // header: kode kiri, tier kanan (sama dengan sisi depan)
        float hs = 11 * f;
        TextPaint head = text(ctx, 1, hs, Neo.ON_FILL);
        float pillH = hs * 2.1f;
        float cy = pad + pillH / 2;
        cv.drawText(d.code, pad, cy + hs * 0.36f, head);
        TextPaint pillText = text(ctx, 1, hs, Neo.LIGHT);
        float pw = pillText.measureText(d.tier.label) + hs * 1.6f;
        fill.setColor(Neo.ON_FILL);
        cv.drawRoundRect(new RectF(fw - pad - pw, pad, fw - pad, pad + pillH), pillH, pillH, fill);
        cv.drawText(d.tier.label, fw - pad - pw + hs * 0.8f, cy + hs * 0.36f, pillText);

        // QR hitam di atas putih
        float qrSide = 150 * f;
        float qrTop = pad + pillH + 10 * f;
        RectF qrBox = new RectF(fw / 2 - qrSide / 2, qrTop, fw / 2 + qrSide / 2, qrTop + qrSide);
        line.setColor(Neo.ON_FILL);
        line.setStrokeWidth(2.5f * f);
        fill.setColor(Neo.WHITE);
        cv.drawRoundRect(qrBox, 14 * f, 14 * f, fill);
        cv.drawRoundRect(qrBox, 14 * f, 14 * f, line);
        if (d.qr == null) d.qr = QrUtil.bitmap(QrUtil.payload(d.code), 480);
        float in = 10 * f;
        cv.drawBitmap(d.qr, null,
                new RectF(qrBox.left + in, qrBox.top + in, qrBox.right - in, qrBox.bottom - in), new Paint());

        // nama satu baris
        TextPaint name = text(ctx, 0, 24 * f, Neo.ON_FILL);
        String n = TextUtils.ellipsize(d.name, name, fw - 2 * pad, TextUtils.TruncateAt.END).toString();
        float nameBase = qrBox.bottom + 6 * f - name.getFontMetrics().ascent;
        cv.drawText(n, fw / 2 - name.measureText(n) / 2, nameBase, name);

        // rincian dalam panel putih
        float panelTop = nameBase + name.getFontMetrics().descent + 6 * f;
        float panelBottom = fh - pad - 16 * f;
        RectF panel = new RectF(pad, panelTop, fw - pad, panelBottom);
        cv.drawRoundRect(panel, 14 * f, 14 * f, fill);
        cv.drawRoundRect(panel, 14 * f, 14 * f, line);
        float rowH = 21 * f;
        int rows = Math.min(d.details.size(), Math.max(0, (int) ((panel.height() - 8 * f) / rowH)));
        float y = panel.top + (panel.height() - rows * rowH) / 2;
        float inner = panel.width() - 24 * f;
        for (int i = 0; i < rows; i++) {
            String[] row = d.details.get(i);
            TextPaint lab = text(ctx, 2, 10.5f * f, Neo.MUTED_ON_FILL);
            TextPaint val = text(ctx, 1, 11.5f * f, Neo.ON_FILL);
            String l = TextUtils.ellipsize(row[0], lab, inner * 0.42f, TextUtils.TruncateAt.END).toString();
            String v = TextUtils.ellipsize(row[1], val, inner * 0.55f, TextUtils.TruncateAt.END).toString();
            float base = y + rowH * 0.68f;
            cv.drawText(l, panel.left + 12 * f, base, lab);
            cv.drawText(v, panel.right - 12 * f - val.measureText(v), base, val);
            y += rowH;
        }

        TextPaint hint = text(ctx, 1, 9 * f, Neo.ON_FILL);
        String ht = "KETUK UNTUK MEMBALIK";
        cv.drawText(ht, fw / 2 - hint.measureText(ht) / 2, fh - pad + 2 * f, hint);
    }

    /** Kecilkan bertahap sampai tinggal beberapa piksel; saat dibesarkan lagi hasilnya tampak buram. */
    private static Bitmap soften(Bitmap source) {
        Bitmap b = source;
        while (Math.max(b.getWidth(), b.getHeight()) > 24) {
            b = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() / 2), Math.max(1, b.getHeight() / 2), true);
        }
        return b;
    }

    /** Kotak gambar yang berpusat di [r], diskalakan [scale] kali ukuran asli. */
    private static RectF centered(RectF r, Bitmap b, float scale) {
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        return new RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2);
    }

    /** Foto ditampilkan utuh di dalam bingkai; sisa ruangnya diisi foto yang sama dalam keadaan buram. */
    private static void drawPhoto(Context ctx, Canvas cv, RectF r, float radius, float stroke, float f, Data d) {
        Bitmap photo = d.photo;
        boolean loading = d.photoLoading;
        Path clip = new Path();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Neo.WHITE);
        cv.drawRect(r, p);
        if (photo != null) {
            float sx = r.width() / photo.getWidth(), sy = r.height() / photo.getHeight();
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            // bingkai tidak terisi penuh oleh foto utuh: gambar latar buramnya dulu
            if (Math.abs(sx - sy) > 0.02f * Math.max(sx, sy)) {
                if (d.blurSource != photo) {
                    d.blur = soften(photo);
                    d.blurSource = photo;
                }
                float cover = Math.max(r.width() / d.blur.getWidth(), r.height() / d.blur.getHeight()) * 1.15f;
                cv.drawBitmap(d.blur, null, centered(r, d.blur, cover), bp);
                Paint shade = new Paint();
                shade.setColor(0x26000000);
                cv.drawRect(r, shade);
            }
            cv.drawBitmap(photo, null, centered(r, photo, Math.min(sx, sy)), bp);
        } else if (!loading) {
            p.setColor(Neo.HATCH_B);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6 * f);
            float step = 12 * f * 1.4142f;
            for (float x = r.left - r.height(); x < r.right; x += step) {
                cv.drawLine(x, r.bottom, x + r.height(), r.top, p);
            }
            TextPaint t = text(ctx, 1, 10 * f, Neo.MUTED_ON_FILL);
            String label = "FOTO";
            cv.drawText(label, r.centerX() - t.measureText(label) / 2, r.centerY() + 4 * f, t);
        }
        cv.restore();
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(Neo.ON_FILL);
        line.setStrokeWidth(stroke);
        cv.drawRoundRect(r, radius, radius, line);
    }

    private static void drawScore(Context ctx, Canvas cv, RectF photo, float f, int score) {
        float bw = 96 * f, bh = 52 * f;
        float cx = photo.right + 4 * f - bw / 2 + 10 * f;
        float cy = photo.bottom + 8 * f - bh / 2 + 6 * f;
        cv.save();
        cv.rotate(-4, cx, cy);
        RectF box = new RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Neo.ON_FILL);
        cv.drawRoundRect(new RectF(box.left + 3 * f, box.top + 3 * f, box.right + 3 * f, box.bottom + 3 * f),
                14 * f, 14 * f, p);
        p.setColor(Neo.ORANGE);
        cv.drawRoundRect(box, 14 * f, 14 * f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Neo.ON_FILL);
        p.setStrokeWidth(2.5f * f);
        cv.drawRoundRect(box, 14 * f, 14 * f, p);
        TextPaint lab = text(ctx, 1, 10 * f, Neo.ON_FILL);
        cv.drawText("SKOR", box.left + 12 * f, cy + 4 * f, lab);
        TextPaint num = text(ctx, 0, 44 * f, Neo.ON_FILL);
        String sc = String.valueOf(score);
        cv.drawText(sc, box.right - 12 * f - num.measureText(sc), cy + 16 * f, num);
        cv.restore();
    }
}
