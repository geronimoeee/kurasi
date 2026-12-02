package id.kurasi.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Rarity;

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
    private boolean favorite;
    /** Kemiringan HP untuk kilau foil, -1 sampai 1. */
    private float tiltX, tiltY;
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix shineMove = new Matrix();
    private Shader shineShader;
    private final Path star = new Path();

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
        describeState();
        invalidate();
    }

    public void setFavorite(boolean value) {
        favorite = value;
        describeState();
        invalidate();
    }

    private void describeState() {
        String text = describe(data);
        if (text == null) return;
        if (favorite) text += ", favorit";
        if (picked != null) text += picked ? ", dipilih" : ", belum dipilih";
        setContentDescription(text);
    }

    /** Kilau foil hanya untuk kartu penuh bertier Epic ke atas. */
    public void setTilt(float x, float y) {
        if (Math.abs(x - tiltX) < 0.004f && Math.abs(y - tiltY) < 0.004f) return;
        tiltX = x;
        tiltY = y;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        shineShader = new LinearGradient(0, 0, w, h * 0.55f,
                new int[]{0x00FFFFFF, 0x00FFFFFF, 0x667CF0E0, 0x99FFFFFF, 0x66D59BFF, 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.28f, 0.40f, 0.50f, 0.60f, 0.72f, 1f}, Shader.TileMode.CLAMP);
    }

    private void drawShine(Canvas canvas) {
        float strength = Math.min(1f, (float) Math.hypot(tiltX, tiltY) * 1.4f);
        if (strength < 0.03f || shineShader == null || data.tier.ordinal() < Rarity.EPIC.ordinal()) return;
        float f = getWidth() / 300f;
        shineMove.setTranslate((tiltX - tiltY) * getWidth() * 0.6f, 0);
        shineShader.setLocalMatrix(shineMove);
        shine.setShader(shineShader);
        shine.setAlpha(Math.round(strength * 255));
        frame.set(0, 0, getWidth() - 6 * f, getHeight() - 6 * f);
        canvas.drawRoundRect(frame, 24 * f, 24 * f, shine);
    }

    /** Bintang di pojok atas foto kartu mini. */
    private void drawFavorite(Canvas canvas) {
        float f = getWidth() / 170f;
        float side = getWidth() - 4 * f - 16 * f;
        float cx = 8 * f + side - 15 * f, cy = 8 * f + 21 * f + 8 * f + 15 * f;
        mark.setStyle(Paint.Style.FILL);
        mark.setColor(Neo.ACCENT);
        canvas.drawCircle(cx, cy, 11 * f, mark);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(2f * f);
        mark.setColor(Neo.ON_FILL);
        canvas.drawCircle(cx, cy, 11 * f, mark);
        star.reset();
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * i / 5 - Math.PI / 2;
            float radius = (i % 2 == 0 ? 7f : 3f) * f;
            float x = cx + radius * (float) Math.cos(angle), y = cy + radius * (float) Math.sin(angle);
            if (i == 0) star.moveTo(x, y);
            else star.lineTo(x, y);
        }
        star.close();
        mark.setStyle(Paint.Style.FILL);
        canvas.drawPath(star, mark);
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
        if (!flipped && !compact) drawShine(canvas);
        if (favorite && compact) drawFavorite(canvas);
        if (picked != null && compact) drawPicked(canvas);
    }
}
