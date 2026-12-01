package id.kurasi.app.ui.view;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import id.kurasi.app.util.Analytics.Point;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Fonts;
import id.kurasi.app.util.Neo;

/**
 * Grafik garis nilai koleksi (garis penuh) dibanding modal (garis putus-putus), digambar di atas panggung gelap.
 * Ketuk atau geser mendatar untuk membaca satu titik; geser tegak tetap menggulung halaman.
 */
public class ValueChartView extends View {
    private final List<Point> points = new ArrayList<>();
    private boolean hideMoney;
    private int selected;
    private IntConsumer listener;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final DashPathEffect dashes;
    /** Gradasi isian, dibuat ulang hanya saat tinggi berubah. */
    private Shader shade;
    private final int slop;
    private float downX, downY;
    private boolean scrubbing;

    public ValueChartView(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        label.setTypeface(Fonts.semi(c));
        label.setTextSize(dp(10));
        label.setColor(Neo.STAGE_MUTED);
        setFocusable(true);
        dashes = new DashPathEffect(new float[]{dp(6), dp(5)}, 0);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        shade = new LinearGradient(0, dp(8), 0, h - dp(20), 0x99C3B1F5, 0x10C3B1F5, Shader.TileMode.CLAMP);
    }

    /** [onSelect] dipanggil dengan indeks titik yang sedang dibaca, termasuk sekali saat data dipasang. */
    public void setData(List<Point> data, boolean hide, IntConsumer onSelect) {
        points.clear();
        points.addAll(data);
        hideMoney = hide;
        listener = onSelect;
        select(points.size() - 1);
    }

    private void select(int index) {
        if (points.isEmpty()) return;
        selected = Math.max(0, Math.min(points.size() - 1, index));
        if (listener != null) listener.accept(selected);
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float plotLeft() {
        return hideMoney ? dp(8) : dp(46);
    }

    private float plotRight() {
        return getWidth() - dp(8);
    }

    private float x(int i) {
        return plotLeft() + (plotRight() - plotLeft()) * i / Math.max(1, points.size() - 1);
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (points.size() < 2) return;
        float top = dp(8), bottom = getHeight() - dp(20);
        long max = 1;
        for (Point p : points) max = Math.max(max, Math.max(p.value, p.cost));
        float scale = (bottom - top) / (max * 1.1f);

        // garis bantu: nol, tengah, dan puncak
        line.setPathEffect(null);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(1));
        line.setColor(Neo.STAGE_LINE);
        for (int step = 0; step <= 2; step++) {
            long g = max * step / 2;
            float y = bottom - g * scale;
            cv.drawLine(plotLeft(), y, plotRight(), y, line);
            if (!hideMoney) cv.drawText(Fmt.jt(g), 0, y + dp(3), label);
        }

        // isian di bawah garis nilai
        path.reset();
        path.moveTo(x(0), bottom);
        for (int i = 0; i < points.size(); i++) path.lineTo(x(i), bottom - points.get(i).value * scale);
        path.lineTo(x(points.size() - 1), bottom);
        path.close();
        fill.setShader(shade);
        cv.drawPath(path, fill);

        line.setStrokeWidth(dp(2));
        line.setColor(Neo.STAGE_MUTED);
        line.setPathEffect(dashes);
        drawSeries(cv, bottom, scale, false);

        line.setPathEffect(null);
        line.setStrokeWidth(dp(3));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(Neo.PRIMARY);
        drawSeries(cv, bottom, scale, true);

        // titik yang sedang dibaca
        float sx = x(selected), sy = bottom - points.get(selected).value * scale;
        line.setStrokeWidth(dp(1));
        line.setColor(Neo.STAGE_TEXT);
        cv.drawLine(sx, top, sx, bottom, line);
        fill.setShader(null);
        fill.setColor(Neo.STAGE_TEXT);
        cv.drawCircle(sx, sy, dp(6), fill);
        fill.setColor(Neo.PRIMARY);
        cv.drawCircle(sx, sy, dp(3.5f), fill);

        // tanggal awal, tengah, dan akhir
        float base = getHeight() - dp(4);
        date(cv, 0, base, 0f);
        date(cv, (points.size() - 1) / 2, base, 0.5f);
        date(cv, points.size() - 1, base, 1f);
    }

    private void drawSeries(Canvas cv, float bottom, float scale, boolean value) {
        path.reset();
        for (int i = 0; i < points.size(); i++) {
            long v = value ? points.get(i).value : points.get(i).cost;
            if (i == 0) path.moveTo(x(i), bottom - v * scale);
            else path.lineTo(x(i), bottom - v * scale);
        }
        cv.drawPath(path, line);
    }

    /** [align] 0 rata kiri, 0.5 tengah, 1 rata kanan terhadap titiknya. */
    private void date(Canvas cv, int i, float baseline, float align) {
        String text = Fmt.dayMonth(points.get(i).at);
        cv.drawText(text, x(i) - label.measureText(text) * align, baseline, label);
    }

    private int indexAt(float px) {
        float span = Math.max(1, plotRight() - plotLeft());
        return Math.round((px - plotLeft()) / span * (points.size() - 1));
    }

    @SuppressLint("ClickableViewAccessibility") // pembaca layar memakai deskripsi dan aksi klik di bawah
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (points.size() < 2) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                scrubbing = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                if (!scrubbing && dx > slop && dx > dy) {
                    scrubbing = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (scrubbing) select(indexAt(e.getX()));
                return true;
            case MotionEvent.ACTION_UP:
                if (!scrubbing) select(indexAt(e.getX()));
                return true;
            default:
                return true;
        }
    }

    /** Untuk pembaca layar: klik berpindah ke titik sebelumnya, lalu kembali ke yang terbaru. */
    @Override
    public boolean performClick() {
        super.performClick();
        select(selected == 0 ? points.size() - 1 : selected - 1);
        return true;
    }
}
