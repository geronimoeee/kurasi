package id.kurasi.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.util.Analytics.Share;
import id.kurasi.app.util.Neo;

/** Diagram donat komposisi nilai per koleksi. Warnanya sama dengan warna koleksi. */
public class DonutView extends View {
    private final List<Share> shares = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF outer = new RectF(), inner = new RectF(), middle = new RectF();

    public DonutView(Context c) {
        super(c);
    }

    public void setData(List<Share> data) {
        shares.clear();
        shares.addAll(data);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float density = getResources().getDisplayMetrics().density;
        float stroke = 2 * density, ring = 26 * density;
        float side = Math.min(getWidth(), getHeight()) - stroke;
        outer.set((getWidth() - side) / 2, (getHeight() - side) / 2,
                (getWidth() + side) / 2, (getHeight() + side) / 2);
        inner.set(outer);
        inner.inset(ring, ring);

        long total = 0;
        for (Share s : shares) total += s.value;
        if (total <= 0) return;

        // cincin digambar sebagai busur tebal di tengah antara lingkaran luar dan dalam
        middle.set(outer);
        middle.inset(ring / 2, ring / 2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ring);
        float angle = -90;
        for (Share s : shares) {
            float sweep = s.value * 360f / total;
            paint.setColor(s.color);
            cv.drawArc(middle, angle, sweep, false, paint);
            angle += sweep;
        }

        paint.setStrokeWidth(stroke);
        paint.setColor(Neo.INK);
        cv.drawOval(outer, paint);
        cv.drawOval(inner, paint);
        if (shares.size() < 2) return;
        angle = -90;
        for (Share s : shares) {
            double rad = Math.toRadians(angle);
            float cos = (float) Math.cos(rad), sin = (float) Math.sin(rad);
            cv.drawLine(outer.centerX() + cos * inner.width() / 2, outer.centerY() + sin * inner.height() / 2,
                    outer.centerX() + cos * outer.width() / 2, outer.centerY() + sin * outer.height() / 2, paint);
            angle += s.value * 360f / total;
        }
    }
}
