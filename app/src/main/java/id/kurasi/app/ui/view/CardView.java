package id.kurasi.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import id.kurasi.app.util.Neo;

/** View kartu koleksi. Mode compact dipakai di grid Binder, mode penuh di halaman kartu (bisa dibalik). */
public class CardView extends View {
    private static final String BACK_DESCRIPTION = "Sisi belakang kartu, berisi kode QR dan rincian barang";

    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF();
    private CardRenderer.Data data;
    private boolean compact;
    private boolean flipped;
    private boolean animating;
    /** Mode pilih banyak: null = tidak sedang memilih, selain itu kartu ini terpilih atau tidak. */
    private Boolean picked;

    public CardView(Context c) {
        super(c);
    }

    public CardView(Context c, AttributeSet a) {
        super(c, a);
    }

    public void setCompact(boolean compact) {
        this.compact = compact;
        requestLayout();
        invalidate();
    }

    public void setData(CardRenderer.Data d) {
        this.data = d;
        setContentDescription(flipped ? BACK_DESCRIPTION : describe(d));
        invalidate();
    }

    public void setPicked(Boolean value) {
        picked = value;
        String base = describe(data);
        setContentDescription(value == null || base == null ? base
                : base + (value ? ", dipilih" : ", belum dipilih"));
        invalidate();
    }

    /** Lingkaran centang di pojok bawah foto, dan bingkai ungu kalau terpilih. */
    private void drawPicked(Canvas canvas) {
        float f = getWidth() / 170f;
        float side = getWidth() - 4 * f - 16 * f;
        float cx = 8 * f + side - 18 * f, cy = 8 * f + 21 * f + 8 * f + side - 18 * f;
        mark.setStyle(Paint.Style.STROKE);
        if (picked) {
            mark.setColor(Neo.PRIMARY);
            mark.setStrokeWidth(6 * f);
            frame.set(3 * f, 3 * f, getWidth() - 7 * f, getHeight() - 7 * f);
            canvas.drawRoundRect(frame, 16 * f, 16 * f, mark);
        }
        mark.setStyle(Paint.Style.FILL);
        mark.setColor(picked ? Neo.PRIMARY : Neo.WHITE);
        canvas.drawCircle(cx, cy, 13 * f, mark);
        mark.setStyle(Paint.Style.STROKE);
        mark.setColor(Neo.ON_FILL);
        mark.setStrokeWidth(2.5f * f);
        canvas.drawCircle(cx, cy, 13 * f, mark);
        if (picked) {
            mark.setStrokeWidth(3.5f * f);
            mark.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx - 6 * f, cy, cx - 1.5f * f, cy + 5 * f, mark);
            canvas.drawLine(cx - 1.5f * f, cy + 5 * f, cx + 6.5f * f, cy - 4 * f, mark);
        }
    }

    /** Balik kartu dengan animasi putar: separuh putaran, ganti sisi, lalu lanjut. */
    public void flip() {
        if (data == null || compact || animating) return;
        animating = true;
        setCameraDistance(9000 * getResources().getDisplayMetrics().density);
        animate().rotationY(90f).setDuration(150).withEndAction(() -> {
            flipped = !flipped;
            setContentDescription(flipped ? BACK_DESCRIPTION : describe(data));
            invalidate();
            setRotationY(-90f);
            animate().rotationY(0f).setDuration(170).withEndAction(() -> animating = false).start();
        }).start();
    }

    /** Kembali ke sisi depan tanpa animasi, untuk tampilan yang dipakai ulang oleh kartu lain. */
    public void showFront() {
        animate().cancel();
        animating = false;
        flipped = false;
        setRotationY(0f);
    }

    /** Kartu digambar di Canvas, jadi pembaca layar (TalkBack) perlu deskripsi tertulis. */
    private static String describe(CardRenderer.Data d) {
        if (d == null) return null;
        StringBuilder sb = new StringBuilder("Kartu ").append(d.name).append(", ")
                .append(d.tier.label).append(", skor ").append(d.score);
        for (String[] s : d.stats) {
            if (s != null && s[0] != null && s[1] != null && !s[1].isEmpty()) {
                sb.append(", ").append(s[0].toLowerCase(java.util.Locale.ROOT)).append(' ').append(s[1]);
            }
        }
        return sb.toString();
    }

    public CardRenderer.Data getData() {
        return data;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED || w == 0) w = Neo.dp(getContext(), 300);
        float h = compact ? CardRenderer.compactHeight(getContext(), w) : w * CardRenderer.RATIO_FULL;
        setMeasuredDimension(w, Math.round(h));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (data == null) return;
        if (flipped) CardRenderer.drawBack(getContext(), canvas, getWidth(), getHeight(), data);
        else CardRenderer.draw(getContext(), canvas, getWidth(), getHeight(), compact, data);
        if (picked != null && compact) drawPicked(canvas);
    }
}
