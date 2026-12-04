package id.kurasi.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.IntConsumer;

import id.kurasi.app.util.Neo;

/** Belanja dan hasil jual tiap bulan dalam setahun: dua batang per bulan, ketuk satu bulan untuk memilihnya. */
public class SpendChartView extends View {
    private static final String[] LETTERS = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
    public static final int SPEND = Neo.LAVENDER, SOLD = Neo.MINT;

    private long[] spend = new long[12], sold = new long[12];
    private int selected = -1;
    private IntConsumer onPick;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public SpendChartView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(1.5f));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, c.getResources().getDisplayMetrics()));
        text.setFakeBoldText(true);
        setFocusable(true);
    }

    public void setData(long[] spend, long[] sold, int selected, IntConsumer onPick) {
        this.spend = spend;
        this.sold = sold;
        this.selected = selected;
        this.onPick = onPick;
        StringBuilder sb = new StringBuilder("Grafik belanja dan hasil jual per bulan.");
        if (selected >= 0) sb.append(" Bulan ke-").append(selected + 1).append(" dipilih.");
        setContentDescription(sb);
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float labelH = text.getTextSize() + dp(8);
        float top = dp(6), bottom = h - labelH;
        float slot = w / 12f;
        long max = 1;
        for (int i = 0; i < 12; i++) max = Math.max(max, Math.max(spend[i], sold[i]));
        line.setColor(Neo.INK);
        for (int i = 0; i < 12; i++) {
            float x = i * slot;
            if (i == selected) {
                fill.setColor(Neo.ACCENT);
                r.set(x + dp(1), top - dp(4), x + slot - dp(1), h);
                c.drawRoundRect(r, dp(8), dp(8), fill);
            }
            float barW = Math.max(dp(3), (slot - dp(8)) / 2f);
            float left = x + (slot - barW * 2 - dp(2)) / 2f;
            drawBar(c, left, barW, top, bottom, spend[i], max, SPEND);
            drawBar(c, left + barW + dp(2), barW, top, bottom, sold[i], max, SOLD);
            text.setColor(i == selected ? Neo.ON_FILL : Neo.MUTED);
            c.drawText(LETTERS[i], x + slot / 2f, h - dp(4), text);
        }
        c.drawLine(0, bottom, w, bottom, line);
    }

    private void drawBar(Canvas c, float left, float barW, float top, float bottom, long v, long max, int color) {
        if (v <= 0) return;
        float height = Math.max(dp(4), (bottom - top) * v / (float) max);
        r.set(left, bottom - height, left + barW, bottom);
        fill.setColor(color);
        c.drawRoundRect(r, dp(3), dp(3), fill);
        c.drawRoundRect(r, dp(3), dp(3), line);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP && onPick != null && getWidth() > 0) {
            int month = (int) Math.min(11, Math.max(0, e.getX() / (getWidth() / 12f)));
            performClick();
            onPick.accept(month == selected ? -1 : month);
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
