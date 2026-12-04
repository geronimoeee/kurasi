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
import id.kurasi.app.util.Frames;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.PhotoColor;
import id.kurasi.app.util.Prefs;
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
        /** Tanda tangan (PNG transparan), hanya digambar di kartu penuh. Bisa null. */
        public Bitmap signature;
        /** Bentuk tanda tangan sebagai topeng, untuk garis tepinya. Dibuat saat pertama kali dibutuhkan. */
        private Bitmap signatureMask;
        /** Gaya bingkai koleksinya (lihat Frames). */
        public String frame = Frames.STANDARD;

        /** Samarkan semua angka rupiah di kartu, mengikuti tombol mata. */
        public void hideMoney() {
            String hidden = "••••";
            priceText = "RP " + hidden + " · " + stats[1][1];
            stats[2] = new String[]{"HARGA", hidden};
            for (String[] row : details) if ("Harga beli".equals(row[0])) row[1] = hidden;
        }

        public static Data from(Context c, Models.Item it, Models.Collection col) {
            Data d = withoutPhoto(it, col);
            d.photo = ImageStore.load(it.photo, 700);
            if (it.signature != null && !it.signature.isEmpty()) d.signature = ImageStore.load(it.signature, 600);
            return d;
        }

        /** Seperti from(...) tanpa membaca berkas foto, untuk daftar yang memuat fotonya belakangan. */
        public static Data withoutPhoto(Models.Item it, Models.Collection col) {
            Data d = new Data();
            d.code = it.code.isEmpty() ? "NEW" : it.code;
            d.name = it.name.isEmpty() ? "NAMA ITEM" : it.name;
            d.tier = Rarity.of(it.score);
            d.score = it.score;
            d.frame = Frames.normalize(col != null ? col.frame : it.collectionFrame);
            d.priceText = Fmt.rpJt(it.price).toUpperCase(Locale.ROOT) + " · " + it.condition;

            String l1 = "STATUS";
            String v1 = Models.S_WISHLIST.equals(it.status) ? "WISHLIST"
                    : it.traded() ? "DITUKAR" : Models.S_SOLD.equals(it.status) ? "TERJUAL" : "DIMILIKI";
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
        boolean minimal = Frames.MINIMAL.equals(d.frame);
        float f = compact ? w / 170f : w / 300f;
        float s = (compact ? 4 : 6) * f;       // bayangan keras
        float stroke = (compact ? 2.5f : 3f) * f * (minimal ? 0.55f : 1f);
        float radius = (compact ? 18 : 24) * f;
        float fw = w - s, fh = h - s;           // ukuran kartu tanpa bayangan
        float pad = (compact ? 8 : 14) * f;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(outline);

        // bayangan + badan kartu; gaya minimal tanpa bayangan keras
        if (!minimal) {
            fill.setColor(outline);
            cv.drawRoundRect(new RectF(s, s, w, h), radius, radius, fill);
        }
        fill.setColor(bodyColor(ctx, d));
        RectF body = new RectF(stroke / 2, stroke / 2, fw - stroke / 2, fh - stroke / 2);
        cv.drawRoundRect(body, radius, radius, fill);
        float bandBottom = pad + (compact ? 10 : 11) * f * 2.1f + (compact ? 8 : 12) * f / 2;
        drawFrame(cv, body, radius, f, d, bandBottom);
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

        if (!compact && d.signature != null) drawSignature(cv, photo, f, d);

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
        fill.setColor(bodyColor(ctx, d));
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
            Bitmap soft = null;
            if (PhotoFit.needsBackdrop(r, photo)) {
                if (d.blurSource != photo) {
                    d.blur = PhotoFit.soften(photo);
                    d.blurSource = photo;
                }
                soft = d.blur;
            }
            PhotoFit.draw(cv, r, photo, soft);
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

    /** Warna badan kartu: warna tier, atau warna dari fotonya kalau dipilih di Pengaturan, lalu disesuaikan bingkai. */
    public static int bodyColor(Context ctx, Data d) {
        int base = toneColor(ctx, d);
        switch (d.frame) {
            case Frames.POLAROID: return POLAROID_PAPER;
            case Frames.RETRO: return mix(base, RETRO_PAPER, 0.55f);
            case Frames.MINIMAL: return mix(base, Neo.WHITE, 0.45f);
            default: return base;
        }
    }

    private static int toneColor(Context ctx, Data d) {
        if (d.photo != null && Prefs.cardToneFromPhoto(ctx)) return PhotoColor.cardTone(PhotoTone.dominant(d.photo));
        return d.tier.color;
    }

    private static final int POLAROID_PAPER = 0xFFFBF8F1, RETRO_PAPER = 0xFFF1E3C4, RETRO_INK = 0xFF7A5A3A;
    private static final int[] HOLO = {0x66FF9AC8, 0x6696E6FF, 0x66B8FFB0, 0x66FFE27A, 0x66C9A6FF};

    /** Hiasan khas tiap bingkai di atas badan kartu, sebelum isinya digambar. */
    private static void drawFrame(Canvas cv, RectF body, float radius, float f, Data d, float bandBottom) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        switch (d.frame) {
            case Frames.HOLO: {
                Path clip = new Path();
                clip.addRoundRect(body, radius, radius, Path.Direction.CW);
                cv.save();
                cv.clipPath(clip);
                p.setShader(new android.graphics.LinearGradient(body.left, body.top, body.right, body.bottom, HOLO,
                        null, android.graphics.Shader.TileMode.MIRROR));
                cv.drawRect(body, p);
                cv.restore();
                break;
            }
            case Frames.POLAROID: {
                // pita warna tier di bagian atas, tempat kode dan tier
                Path clip = new Path();
                clip.addRoundRect(body, radius, radius, Path.Direction.CW);
                cv.save();
                cv.clipPath(clip);
                p.setColor(d.tier.color);
                cv.drawRect(body.left, body.top, body.right, bandBottom, p);
                cv.restore();
                break;
            }
            case Frames.RETRO: {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(RETRO_INK);
                p.setStrokeWidth(1.2f * f);
                // dekat tepi supaya tidak menyentuh kode dan harga, juga di kartu kecil yang jaraknya sempit
                float in = 3.5f * f;
                RectF inner = new RectF(body.left + in, body.top + in, body.right - in, body.bottom - in);
                cv.drawRoundRect(inner, Math.max(0, radius - in), Math.max(0, radius - in), p);
                break;
            }
            default:
                break;
        }
    }

    /** Campuran dua warna: [t] 0 = [a] saja, 1 = [b] saja. */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Tanda tangan miring di pojok kiri bawah foto, dengan tepi kontras supaya terbaca di foto apa pun. */
    private static void drawSignature(Canvas cv, RectF photo, float f, Data d) {
        Bitmap sig = d.signature;
        float width = photo.width() * 0.58f;
        float height = width * sig.getHeight() / Math.max(1f, sig.getWidth());
        if (height > photo.height() * 0.4f) {
            height = photo.height() * 0.4f;
            width = height * sig.getWidth() / Math.max(1f, sig.getHeight());
        }
        RectF dst = new RectF(photo.left + 10 * f, photo.bottom - 12 * f - height, photo.left + 10 * f + width,
                photo.bottom - 12 * f);
        if (d.signatureMask == null) d.signatureMask = sig.extractAlpha();
        int ink = PhotoTone.dominant(sig);
        double lum = PhotoColor.luminance((ink >> 16) & 0xFF, (ink >> 8) & 0xFF, ink & 0xFF);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        edge.setColor(lum > 0.45 ? 0x99000000 : 0xCCFFFFFF);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cv.save();
        cv.rotate(-6, dst.centerX(), dst.centerY());
        float o = 1.4f * f;
        float[][] around = {{-o, 0}, {o, 0}, {0, -o}, {0, o}, {-o, -o}, {o, o}, {-o, o}, {o, -o}};
        for (float[] a : around) {
            cv.drawBitmap(d.signatureMask, null, new RectF(dst.left + a[0], dst.top + a[1], dst.right + a[0],
                    dst.bottom + a[1]), edge);
        }
        cv.drawBitmap(sig, null, dst, p);
        cv.restore();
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
        p.setColor(Neo.STAGE);
        cv.drawRoundRect(box, 14 * f, 14 * f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Neo.ON_FILL);
        p.setStrokeWidth(2.5f * f);
        cv.drawRoundRect(box, 14 * f, 14 * f, p);
        TextPaint lab = text(ctx, 1, 10 * f, Neo.STAGE_MUTED);
        cv.drawText("SKOR", box.left + 12 * f, cy + 4 * f, lab);
        TextPaint num = text(ctx, 0, 44 * f, Neo.STAGE_TEXT);
        String sc = String.valueOf(score);
        cv.drawText(sc, box.right - 12 * f - num.measureText(sc), cy + 16 * f, num);
        cv.restore();
    }
}
