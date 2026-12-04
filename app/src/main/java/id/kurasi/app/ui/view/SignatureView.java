package id.kurasi.app.ui.view;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.util.Neo;

/** Bidang tanda tangan: digambar dengan jari, lalu diekspor sebagai PNG transparan. */
@SuppressLint("ViewConstructor")
public class SignatureView extends View {
    private final List<Path> strokes = new ArrayList<>();
    private Path current;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float lastX, lastY;
    private int backdrop;

    /** [backdrop] warna bidang gambar, supaya tinta terang (putih, emas) tetap terlihat saat ditulis. */
    public SignatureView(Context c, int backdrop) {
        super(c);
        this.backdrop = backdrop;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeWidth(Neo.dp(c, 3.5f));
        ink.setColor(0xFF111112);
        guide.setColor(0x55888888);
        guide.setStrokeWidth(Neo.dp(c, 1));
        setContentDescription("Bidang tanda tangan, tulis dengan jari");
    }

    public void setBackdrop(int color) {
        backdrop = color;
        invalidate();
    }

    public void setInk(int color) {
        ink.setColor(color);
        invalidate();
    }

    public int ink() {
        return ink.getColor();
    }

    public boolean isEmpty() {
        return strokes.isEmpty();
    }

    public void clear() {
        strokes.clear();
        current = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        cv.drawColor(backdrop);
        float y = getHeight() * 0.72f, pad = Neo.dp(getContext(), 18);
        cv.drawLine(pad, y, getWidth() - pad, y, guide);
        for (Path p : strokes) cv.drawPath(p, ink);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                current = new Path();
                current.moveTo(x, y);
                // titik tunggal (misalnya titik di atas huruf i) tetap tergambar
                current.lineTo(x + 0.1f, y + 0.1f);
                strokes.add(current);
                lastX = x;
                lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (current == null) return false;
                for (int i = 0; i < e.getHistorySize(); i++) smooth(e.getHistoricalX(i), e.getHistoricalY(i));
                smooth(x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                current = null;
                return true;
            default:
                return false;
        }
    }

    /** Garis lengkung lewat titik tengah, supaya coretan cepat tidak patah-patah. */
    private void smooth(float x, float y) {
        current.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2);
        lastX = x;
        lastY = y;
    }

    /** Tanda tangan sebagai gambar transparan yang dirapatkan ke coretannya, lebar paling besar [maxWidth]. */
    public Bitmap export(int maxWidth) {
        RectF bounds = new RectF();
        RectF one = new RectF();
        for (int i = 0; i < strokes.size(); i++) {
            strokes.get(i).computeBounds(one, true);
            if (i == 0) bounds.set(one);
            else bounds.union(one);
        }
        float pad = ink.getStrokeWidth() * 2;
        bounds.inset(-pad, -pad);
        float scale = Math.min(1f, maxWidth / Math.max(1f, bounds.width()));
        int w = Math.max(1, Math.round(bounds.width() * scale)), h = Math.max(1, Math.round(bounds.height() * scale));
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.scale(scale, scale);
        cv.translate(-bounds.left, -bounds.top);
        for (Path p : strokes) cv.drawPath(p, ink);
        return out;
    }
}
