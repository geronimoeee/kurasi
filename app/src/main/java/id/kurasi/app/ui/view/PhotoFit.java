package id.kurasi.app.ui.view;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Cara menampilkan foto di bingkai: utuh, dengan sisa ruang diisi foto yang sama dalam keadaan buram. */
public final class PhotoFit {
    private PhotoFit() {}

    /** Kecilkan bertahap sampai tinggal beberapa piksel; saat dibesarkan lagi hasilnya tampak buram. */
    static Bitmap soften(Bitmap source) {
        Bitmap b = source;
        while (Math.max(b.getWidth(), b.getHeight()) > 24) {
            b = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() / 2), Math.max(1, b.getHeight() / 2), true);
        }
        return b;
    }

    /** True kalau foto utuh tidak mengisi penuh bingkai [r], jadi perlu latar buram. */
    static boolean needsBackdrop(RectF r, Bitmap photo) {
        float sx = r.width() / photo.getWidth(), sy = r.height() / photo.getHeight();
        return Math.abs(sx - sy) > 0.02f * Math.max(sx, sy);
    }

    /** Gambar foto di dalam [r] (bingkainya sudah dipotong pemanggil). [soft] boleh null kalau tidak perlu latar. */
    static void draw(Canvas cv, RectF r, Bitmap photo, @Nullable Bitmap soft) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (PhotoTone.isCutout(photo)) {
            studio(cv, r, photo, p);
            return;
        }
        if (soft != null) {
            float cover = Math.max(r.width() / soft.getWidth(), r.height() / soft.getHeight()) * 1.15f;
            cv.drawBitmap(soft, null, centered(r, soft, cover), p);
            Paint shade = new Paint();
            shade.setColor(0x26000000);
            cv.drawRect(r, shade);
        }
        float contain = Math.min(r.width() / photo.getWidth(), r.height() / photo.getHeight());
        cv.drawBitmap(photo, null, centered(r, photo, contain), p);
    }

    /**
     * Foto tanpa latar dipajang seperti foto produk: latar lembut sewarna bendanya, terang di tengah,
     * dengan bayangan tipis di bawah benda.
     */
    private static void studio(Canvas cv, RectF r, Bitmap photo, Paint p) {
        int tone = PhotoTone.dominant(photo);
        int light = PhotoTone.mix(tone, 0xFFFFFFFF, 0.88f), deep = PhotoTone.mix(tone, 0xFFFFFFFF, 0.62f);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setShader(new RadialGradient(r.centerX(), r.top + r.height() * 0.42f,
                Math.max(r.width(), r.height()) * 0.75f, light, deep, Shader.TileMode.CLAMP));
        cv.drawRect(r, back);
        float contain = Math.min(r.width() / photo.getWidth(), r.height() / photo.getHeight()) * 0.88f;
        RectF dst = centered(r, photo, contain);
        float floorY = Math.min(r.bottom - 2, dst.bottom - dst.height() * 0.01f);
        float radius = dst.width() * 0.45f;
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setShader(new RadialGradient(dst.centerX(), floorY, Math.max(1f, radius),
                0x38000000, 0x00000000, Shader.TileMode.CLAMP));
        cv.save();
        cv.scale(1f, 0.16f, dst.centerX(), floorY);
        cv.drawCircle(dst.centerX(), floorY, Math.max(1f, radius), shadow);
        cv.restore();
        cv.drawBitmap(photo, null, dst, p);
    }

    /** Kotak gambar yang berpusat di [r], diskalakan [scale] kali ukuran asli. */
    private static RectF centered(RectF r, Bitmap b, float scale) {
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        return new RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2);
    }

    /** Untuk ImageView (pakai scaleType fitXY): foto utuh bersudut bulat. */
    public static Drawable drawable(Bitmap photo, float radius) {
        Bitmap soft = soften(photo);
        return new Drawable() {
            private final RectF box = new RectF();
            private final Path clip = new Path();

            @Override
            public void draw(@NonNull Canvas cv) {
                box.set(getBounds());
                clip.reset();
                clip.addRoundRect(box, radius, radius, Path.Direction.CW);
                cv.save();
                cv.clipPath(clip);
                PhotoFit.draw(cv, box, photo, needsBackdrop(box, photo) ? soft : null);
                cv.restore();
            }

            @Override
            public void setAlpha(int alpha) {
            }

            @Override
            public void setColorFilter(@Nullable ColorFilter filter) {
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }
}
