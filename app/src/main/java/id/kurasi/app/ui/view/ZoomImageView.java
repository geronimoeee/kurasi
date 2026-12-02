package id.kurasi.app.ui.view;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * Foto yang bisa diperbesar dengan cubitan atau ketuk dua kali, lalu digeser. Saat belum diperbesar, geseran
 * satu jari diteruskan ke pager supaya tetap bisa pindah foto.
 */
public class ZoomImageView extends AppCompatImageView {
    private static final float MAX = 5f, DOUBLE_TAP = 2.5f;

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector pinch;
    private final GestureDetector taps;
    /** Perbesaran di atas ukuran pas layar. */
    private float zoom = 1f;
    private float fit = 1f, offsetX, offsetY;

    public ZoomImageView(Context c) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector d) {
                zoomTo(zoom * d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                zoomTo(zoom > 1.05f ? 1f : DOUBLE_TAP, e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent from, @NonNull MotionEvent to, float dx, float dy) {
                if (zoom <= 1f) return false;
                offsetX -= dx;
                offsetY -= dy;
                apply();
                return true;
            }
        });
    }

    @Override
    public void setImageDrawable(@Nullable Drawable d) {
        super.setImageDrawable(d);
        reset();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        reset();
    }

    /** Kembali ke ukuran pas layar. */
    public void reset() {
        // dipanggil juga dari konstruktor induk, sebelum field kelas ini siap
        if (matrix == null) return;
        Drawable d = getDrawable();
        zoom = 1f;
        offsetX = offsetY = 0;
        if (d == null || getWidth() == 0 || d.getIntrinsicWidth() <= 0) return;
        fit = Math.min(getWidth() / (float) d.getIntrinsicWidth(), getHeight() / (float) d.getIntrinsicHeight());
        apply();
    }

    /** Ubah perbesaran dengan titik (fx, fy) tetap di tempatnya. */
    private void zoomTo(float target, float fx, float fy) {
        float next = Math.max(1f, Math.min(MAX, target));
        float ratio = next / zoom;
        offsetX = fx - (fx - offsetX) * ratio;
        offsetY = fy - (fy - offsetY) * ratio;
        zoom = next;
        apply();
    }

    private void apply() {
        Drawable d = getDrawable();
        if (d == null) return;
        float scale = fit * zoom;
        offsetX = ZoomMath.clamp(offsetX, d.getIntrinsicWidth() * scale, getWidth());
        offsetY = ZoomMath.clamp(offsetY, d.getIntrinsicHeight() * scale, getHeight());
        matrix.setScale(scale, scale);
        matrix.postTranslate(offsetX, offsetY);
        setImageMatrix(matrix);
    }

    @SuppressLint("ClickableViewAccessibility") // gerakan memperbesar tidak punya padanan klik
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        taps.onTouchEvent(e);
        // saat diperbesar atau dicubit dengan dua jari, pager tidak boleh mengambil geserannya
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(zoom > 1f || e.getPointerCount() > 1);
        return true;
    }
}
