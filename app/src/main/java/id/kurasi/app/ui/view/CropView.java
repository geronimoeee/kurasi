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

import id.kurasi.app.util.Neo;

/** Foto dengan bingkai potong yang bisa digeser dan diubah ukurannya dari keempat sudutnya. */
@SuppressLint("ViewConstructor")
public class CropView extends View {
    private final Bitmap photo;
    private final RectF image = new RectF();
    private final RectF crop = new RectF();
    /** Lebar dibagi tinggi bingkai, 0 = bebas. */
    private float ratio;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shade = new Paint();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outside = new Path();
    private final float touch, minSide;

    private static final int NONE = -1, MOVE = 4;
    /** Sudut yang sedang ditarik: 0 kiri atas, 1 kanan atas, 2 kanan bawah, 3 kiri bawah. */
    private int dragging = NONE;
    private float lastX, lastY;

    public CropView(Context c, Bitmap photo) {
        super(c);
        this.photo = photo;
        touch = Neo.dp(c, 30);
        minSide = Neo.dp(c, 56);
        shade.setColor(0xA6000000);
        line.setStyle(Paint.Style.STROKE);
        outside.setFillType(Path.FillType.EVEN_ODD);
        setContentDescription("Bingkai potong foto. Geser bingkai atau tarik sudutnya.");
    }

    /** Ganti perbandingan bingkai; bingkai disusun ulang di tengah foto. */
    public void setRatio(float ratio) {
        this.ratio = ratio;
        resetCrop();
        invalidate();
    }

    /** Bingkai potong dalam pecahan 0..1 dari lebar dan tinggi foto. */
    public RectF fraction() {
        return new RectF((crop.left - image.left) / image.width(), (crop.top - image.top) / image.height(),
                (crop.right - image.left) / image.width(), (crop.bottom - image.top) / image.height());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float pad = Neo.dp(getContext(), 18);
        float scale = Math.min((w - 2 * pad) / photo.getWidth(), (h - 2 * pad) / photo.getHeight());
        float iw = photo.getWidth() * scale, ih = photo.getHeight() * scale;
        image.set((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2);
        resetCrop();
    }

    private void resetCrop() {
        if (image.isEmpty()) return;
        float w = image.width() * 0.86f, h = image.height() * 0.86f;
        if (ratio > 0) {
            if (w / h > ratio) w = h * ratio;
            else h = w / ratio;
        }
        crop.set(image.centerX() - w / 2, image.centerY() - h / 2, image.centerX() + w / 2, image.centerY() + h / 2);
    }

    @Override
    protected void onDraw(Canvas cv) {
        cv.drawBitmap(photo, null, image, bitmapPaint);
        outside.reset();
        outside.addRect(image, Path.Direction.CW);
        outside.addRect(crop, Path.Direction.CW);
        cv.drawPath(outside, shade);

        float d = Neo.dp(getContext(), 1);
        line.setColor(0x99FFFFFF);
        line.setStrokeWidth(d);
        for (int i = 1; i < 3; i++) {
            float x = crop.left + crop.width() * i / 3f, y = crop.top + crop.height() * i / 3f;
            cv.drawLine(x, crop.top, x, crop.bottom, line);
            cv.drawLine(crop.left, y, crop.right, y, line);
        }
        line.setColor(Neo.WHITE);
        line.setStrokeWidth(2 * d);
        cv.drawRect(crop, line);

        // sudut tebal sebagai pegangan
        line.setColor(Neo.ACCENT);
        line.setStrokeWidth(5 * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        float arm = Math.min(22 * d, Math.min(crop.width(), crop.height()) / 3);
        float[][] corners = {{crop.left, crop.top, 1, 1}, {crop.right, crop.top, -1, 1},
                {crop.right, crop.bottom, -1, -1}, {crop.left, crop.bottom, 1, -1}};
        for (float[] k : corners) {
            cv.drawLine(k[0], k[1], k[0] + arm * k[2], k[1], line);
            cv.drawLine(k[0], k[1], k[0], k[1] + arm * k[3], line);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = corner(x, y);
                if (dragging == NONE && crop.contains(x, y)) dragging = MOVE;
                lastX = x;
                lastY = y;
                if (dragging != NONE) getParent().requestDisallowInterceptTouchEvent(true);
                return dragging != NONE;
            case MotionEvent.ACTION_MOVE:
                if (dragging == MOVE) move(x - lastX, y - lastY);
                else if (dragging != NONE) resize(dragging, x, y);
                lastX = x;
                lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = NONE;
                return true;
            default:
                return false;
        }
    }

    private int corner(float x, float y) {
        float[][] pts = {{crop.left, crop.top}, {crop.right, crop.top}, {crop.right, crop.bottom}, {crop.left, crop.bottom}};
        for (int i = 0; i < 4; i++) {
            if (Math.hypot(x - pts[i][0], y - pts[i][1]) <= touch) return i;
        }
        return NONE;
    }

    private void move(float dx, float dy) {
        dx = Math.max(image.left - crop.left, Math.min(image.right - crop.right, dx));
        dy = Math.max(image.top - crop.top, Math.min(image.bottom - crop.bottom, dy));
        crop.offset(dx, dy);
    }

    /** Tarik sudut [which] ke (x, y); sudut seberangnya diam. */
    private void resize(int which, float x, float y) {
        float ax = which == 0 || which == 3 ? crop.right : crop.left;
        float ay = which == 0 || which == 1 ? crop.bottom : crop.top;
        float sx = which == 0 || which == 3 ? -1 : 1, sy = which == 0 || which == 1 ? -1 : 1;
        // ukuran paling besar yang masih di dalam foto, dari titik diam ke arah tarikan
        float maxW = sx > 0 ? image.right - ax : ax - image.left;
        float maxH = sy > 0 ? image.bottom - ay : ay - image.top;
        float w = Math.min(maxW, Math.max(minSide, (x - ax) * sx));
        float h = Math.min(maxH, Math.max(minSide, (y - ay) * sy));
        if (ratio > 0) {
            // ikuti arah tarikan yang lebih jauh, lalu pastikan masih muat
            if (w / h > ratio) h = w / ratio;
            else w = h * ratio;
            if (w > maxW) {
                w = maxW;
                h = w / ratio;
            }
            if (h > maxH) {
                h = maxH;
                w = h * ratio;
            }
        }
        float l = sx > 0 ? ax : ax - w, t = sy > 0 ? ay : ay - h;
        crop.set(l, t, l + w, t + h);
    }
}
