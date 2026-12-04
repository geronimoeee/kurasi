package id.kurasi.app.ui.view;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Random;

import id.kurasi.app.util.Rarity;

/**
 * Efek saat kartu baru dibuka: serpihan warna yang memancar dari kartu, dan untuk Legendary juga sinar yang
 * berputar di belakangnya. Digambar di lapisan atas layar, jadi tidak mengubah tata letak.
 */
public final class RevealBurst extends Drawable {
    private static final int[] FOIL = {0xFF7CF0E0, 0xFF8FB4FF, 0xFFD59BFF, 0xFFFFB27A, 0xFFFFC94D};

    private final RectF card;
    private final Rarity tier;
    private final float unit;
    private final float[] angle, speed, size, spin;
    private final int[] color;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ray = new Path();
    /** 0..1 sepanjang animasi. */
    private float t;

    /** [card] posisi kartu di lapisan ini, [unit] satu dp dalam piksel. */
    public RevealBurst(RectF card, Rarity tier, float unit) {
        this.card = new RectF(card);
        this.tier = tier;
        this.unit = unit;
        int n = tier == Rarity.LEGENDARY ? 90 : tier == Rarity.EPIC ? 64 : tier == Rarity.RARE ? 40 : 22;
        Random r = new Random();
        angle = new float[n];
        speed = new float[n];
        size = new float[n];
        spin = new float[n];
        color = new int[n];
        for (int i = 0; i < n; i++) {
            angle[i] = (float) (r.nextFloat() * Math.PI * 2);
            speed[i] = (0.5f + r.nextFloat()) * (tier == Rarity.COMMON ? 150 : 230) * unit;
            size[i] = (3 + r.nextFloat() * 5) * unit;
            spin[i] = r.nextFloat() * 720 - 360;
            // separuh serpihan memakai warna tier, sisanya warna foil
            color[i] = i % 2 == 0 ? tier.color : FOIL[r.nextInt(FOIL.length)];
        }
    }

    public void setProgress(float t) {
        this.t = t;
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas cv) {
        float cx = card.centerX(), cy = card.centerY();
        if (tier == Rarity.LEGENDARY || tier == Rarity.EPIC) drawRays(cv, cx, cy);
        float fade = t < 0.7f ? 1f : Math.max(0f, 1f - (t - 0.7f) / 0.3f);
        float gravity = 260 * unit;
        for (int i = 0; i < angle.length; i++) {
            float d = speed[i] * t;
            float x = cx + (float) Math.cos(angle[i]) * (card.width() * 0.35f + d);
            float y = cy + (float) Math.sin(angle[i]) * (card.height() * 0.3f + d) + gravity * t * t;
            paint.setColor(color[i]);
            paint.setAlpha(Math.round(255 * fade));
            cv.save();
            cv.rotate(spin[i] * t, x, y);
            cv.drawRect(x - size[i], y - size[i] * 0.45f, x + size[i], y + size[i] * 0.45f, paint);
            cv.restore();
        }
    }

    /** Sinar berputar yang hanya terlihat di luar kartu. */
    private void drawRays(Canvas cv, float cx, float cy) {
        float alpha = (float) Math.sin(Math.min(1f, t) * Math.PI);
        if (alpha <= 0.01f) return;
        cv.save();
        if (Build.VERSION.SDK_INT >= 26) cv.clipOutRect(card);
        else cv.clipRect(card, Region.Op.DIFFERENCE);
        int rays = tier == Rarity.LEGENDARY ? 14 : 8;
        float reach = Math.max(card.width(), card.height()) * 1.3f;
        paint.setColor(tier == Rarity.LEGENDARY ? 0xFFFFE08A : 0xFFD59BFF);
        paint.setAlpha(Math.round(90 * alpha));
        cv.rotate(t * 40, cx, cy);
        for (int i = 0; i < rays; i++) {
            double a = Math.PI * 2 * i / rays;
            double w = Math.PI / rays * 0.45;
            ray.reset();
            ray.moveTo(cx, cy);
            ray.lineTo(cx + (float) Math.cos(a - w) * reach, cy + (float) Math.sin(a - w) * reach);
            ray.lineTo(cx + (float) Math.cos(a + w) * reach, cy + (float) Math.sin(a + w) * reach);
            ray.close();
            cv.drawPath(ray, paint);
        }
        cv.restore();
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter cf) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
