package id.kurasi.app.ui.view;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.annotation.RequiresApi;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.util.Neo;

/**
 * Dock berbahan "kaca": isi halaman di belakangnya diburamkan (Android 12+), diberi tint warna kertas,
 * kilau tipis di atas, dan tepi tinta tipis. Di Android lama, blur diganti tint yang lebih pekat.
 * Menggambar isi saudara-saudaranya (yang berada di belakang dock) ke RenderNode berefek blur,
 * lalu dihitung ulang saat halaman di-scroll.
 */
public class GlassDock extends LinearLayout {
    private static final boolean CAN_BLUR = Build.VERSION.SDK_INT >= 31;

    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pill = new RectF();
    private final RectF lensBox = new RectF();
    private final Path clip = new Path();
    // gradasi dibuat sekali dalam satuan 0..1 lalu diregangkan lewat matriks, supaya onDraw tidak membuat objek
    private final LinearGradient sheenLight = unitGradient(0x88FFFFFF, 0x00FFFFFF);
    private final LinearGradient sheenDark = unitGradient(0x30FFFFFF, 0x00FFFFFF);
    private final LinearGradient lensGloss = unitGradient(0xA0FFFFFF, 0x00FFFFFF);
    private final Matrix stretchMatrix = new Matrix();
    private Object blurNode; // RenderNode, disimpan sebagai Object supaya kelas ini aman dimuat di Android lama

    private final List<RecyclerView> lists = new ArrayList<>();
    private final List<ScrollView> scrolls = new ArrayList<>();
    private final RecyclerView.OnScrollListener onListScroll = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrolled(RecyclerView rv, int dx, int dy) {
            invalidate();
        }
    };

    // ---- lensa tab yang bisa digeser (3 tab pertama; anak ke-4 adalah tombol tambah)
    /** Dipanggil saat tab diketuk, atau saat jari dilepas setelah menggeser lensa. */
    public interface OnTabSelected {
        void onSelected(int index);
    }

    private static final int TABS = 3;
    private final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] tabTint = new int[TABS];
    private OnTabSelected tapListener;
    private float progress; // posisi lensa dalam satuan tab (0..2), diisi pager saat halaman bergeser
    private float lensX = -1, lensScale = 1f, stretch, downX;
    private boolean dragging;
    private int lastNear = -1;
    private ValueAnimator scaleAnim, settleAnim;

    public GlassDock(Context c) {
        this(c, null);
    }

    public GlassDock(Context c, AttributeSet a) {
        super(c, a);
        setWillNotDraw(false);
        rim.setStyle(Paint.Style.STROKE);
        outline.setStyle(Paint.Style.STROKE);
        shadow.setStyle(Paint.Style.FILL);
        lensRim.setStyle(Paint.Style.STROKE);
    }

    public void setListeners(OnTabSelected tap) {
        tapListener = tap;
    }

    /** Luncurkan lensa dari posisinya sekarang ke tab tujuan, dengan sedikit membal. */
    public void settle(int index) {
        if (settleAnim != null) settleAnim.cancel();
        if (getChildCount() <= TABS || getWidth() == 0 || lensX < 0) {
            progress = index;
            return;
        }
        final float from = lensX, to = tabCenter(index);
        progress = index;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(320);
        a.setInterpolator(new OvershootInterpolator(1.1f));
        a.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            float next = from + (to - from) * t;
            stretch = Math.min(0.35f, Math.abs(next - lensX) / dp(60));
            lensX = next;
            updateTints();
            invalidate();
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (settleAnim != animation) return;
                settleAnim = null;
                stretch = 0;
                lensX = xOf(progress);
                updateTints();
                invalidate();
            }
        });
        settleAnim = a;
        a.start();
    }

    /** Posisi lensa mengikuti pager: 0 = Binder, 1 = Scan, 2 = Statistik, dengan pecahan saat halaman bergeser. */
    public void setProgress(float p) {
        // selama lensa digeser atau meluncur, posisinya diatur dock sendiri
        if (dragging || settleAnim != null) return;
        progress = Math.max(0, Math.min(TABS - 1, p));
        if (getChildCount() <= TABS || getWidth() == 0) return;
        lensX = xOf(progress);
        updateTints();
        invalidate();
    }

    private float tabCenter(int i) {
        View f = getChildAt(i);
        return f.getLeft() + f.getWidth() / 2f;
    }

    /** Titik tengah lensa untuk posisi tab pecahan. */
    private float xOf(float idx) {
        int i = Math.max(0, Math.min(TABS - 1, (int) Math.floor(idx)));
        int j = Math.min(i + 1, TABS - 1);
        return tabCenter(i) + (tabCenter(j) - tabCenter(i)) * (idx - i);
    }

    /** Kebalikan xOf: posisi tab pecahan untuk koordinat x. */
    private float idxOf(float x) {
        float c0 = tabCenter(0), span = tabCenter(1) - c0;
        return span <= 0 ? 0 : (x - c0) / span;
    }

    private int nearest(float x) {
        return Math.round(Math.max(0, Math.min(TABS - 1, idxOf(x))));
    }

    /** Ikon tab yang sedang berada di bawah lensa memakai warna aksen, yang lain warna tinta. */
    private void updateTints() {
        int accent = Neo.ON_FILL; // lensanya berwarna terang
        for (int i = 0; i < TABS; i++) {
            boolean under = Math.abs(lensX - tabCenter(i)) < dp(26);
            int color = under ? accent : Neo.INK;
            if (tabTint[i] == color) continue;
            tabTint[i] = color;
            View icon = ((ViewGroup) getChildAt(i)).getChildAt(0);
            if (icon instanceof android.widget.ImageView) {
                ((android.widget.ImageView) icon).setImageTintList(android.content.res.ColorStateList.valueOf(color));
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!dragging && settleAnim == null && getChildCount() > TABS) {
            lensX = xOf(progress);
            updateTints();
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        // sentuhan di area tab diambil alih supaya bisa ditekan maupun digeser; tombol tambah tetap normal
        return e.getActionMasked() == MotionEvent.ACTION_DOWN && getChildCount() > TABS
                && e.getX() < getChildAt(TABS).getLeft();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(x - downX) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    dragging = true;
                    if (settleAnim != null) {
                        ValueAnimator old = settleAnim;
                        settleAnim = null;
                        old.cancel();
                    }
                    lastNear = nearest(lensX);
                    animateScale(1.18f);
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    float next = Math.max(tabCenter(0), Math.min(tabCenter(TABS - 1), x));
                    // makin cepat digeser, lensa makin melar seperti tetesan
                    stretch = Math.min(0.45f, Math.abs(next - lensX) / dp(36));
                    lensX = next;
                    int near = nearest(lensX);
                    if (near != lastNear) {
                        lastNear = near;
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    updateTints();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                if (dragging) {
                    dragging = false;
                    animateScale(1f);
                    int target = up ? nearest(lensX) : Math.round(progress);
                    if (tapListener != null) tapListener.onSelected(target);
                } else if (up) {
                    performClick();
                    if (tapListener != null) tapListener.onSelected(nearest(x));
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    /** Gradasi tegak dari y = 0 (warna [top]) sampai y = 1 (warna [bottom]). */
    private static LinearGradient unitGradient(int top, int bottom) {
        return new LinearGradient(0, 0, 0, 1, top, bottom, Shader.TileMode.CLAMP);
    }

    /** Regangkan gradasi satuan supaya mulai di [top] dan habis setelah [height] piksel. */
    private void stretch(LinearGradient g, float top, float height) {
        stretchMatrix.setScale(1, Math.max(1f, height));
        stretchMatrix.postTranslate(0, top);
        g.setLocalMatrix(stretchMatrix);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void animateScale(float to) {
        if (scaleAnim != null) scaleAnim.cancel();
        scaleAnim = ValueAnimator.ofFloat(lensScale, to);
        scaleAnim.setDuration(160);
        scaleAnim.addUpdateListener(a -> {
            lensScale = (float) a.getAnimatedValue();
            invalidate();
        });
        scaleAnim.start();
    }

    /** Daftar atau scroll yang digeser di belakang dock; blur dihitung ulang tiap isinya bergeser. */
    public void watch(RecyclerView rv) {
        if (lists.contains(rv)) return;
        lists.add(rv);
        rv.addOnScrollListener(onListScroll);
    }

    public void watch(ScrollView sv) {
        if (scrolls.contains(sv)) return;
        scrolls.add(sv);
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> invalidate());
    }

    private float dp(float v) {
        return Neo.dp(getContext(), v);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // blur harus dihitung ulang saat isi di belakang dock bergeser
        if (getParent() instanceof ViewGroup) {
            ViewGroup p = (ViewGroup) getParent();
            for (int i = 0; i < p.indexOfChild(this); i++) collectScrollers(p.getChildAt(i));
        }
        for (RecyclerView rv : lists) rv.addOnScrollListener(onListScroll);
        for (ScrollView sv : scrolls) sv.setOnScrollChangeListener((v, x, y, ox, oy) -> invalidate());
    }

    @Override
    protected void onDetachedFromWindow() {
        for (RecyclerView rv : lists) rv.removeOnScrollListener(onListScroll);
        for (ScrollView sv : scrolls) sv.setOnScrollChangeListener(null);
        lists.clear();
        scrolls.clear();
        super.onDetachedFromWindow();
    }

    private void collectScrollers(View v) {
        if (v instanceof RecyclerView) lists.add((RecyclerView) v);
        else if (v instanceof ScrollView) scrolls.add((ScrollView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectScrollers(g.getChildAt(i));
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        // bidang kaca, menyisakan ruang di dalam batas view untuk bayangan lembut
        pill.set(dp(3), dp(3), w - dp(3), h - dp(9));
        float r = pill.height() / 2f;

        // bayangan lembut: beberapa lapis tipis semi-transparan
        for (int i = 4; i >= 1; i--) {
            shadow.setColor((0x16 << 24));
            c.drawRoundRect(pill.left + dp(i), pill.top + dp(i), pill.right - dp(i), pill.bottom + dp(i + 1), r, r, shadow);
        }

        boolean blurred = CAN_BLUR && c.isHardwareAccelerated() && getParent() instanceof ViewGroup;
        clip.reset();
        clip.addRoundRect(pill, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (blurred) Blur.draw(this, c, pill);

        // tint warna kertas (ikut mode terang atau gelap). Tanpa blur dibuat lebih pekat supaya teks tetap terbaca.
        boolean darkTheme = (Neo.INK & 0xFF) > 0x80; // ink terang berarti mode gelap
        int base = Neo.PAPER & 0x00FFFFFF;
        int tintAlpha = blurred ? (darkTheme ? 0xB0 : 0x80) : 0xDD;
        tint.setColor((tintAlpha << 24) | base);
        c.drawRect(pill, tint);

        // kilau di bagian atas: putih memudar ke bening
        LinearGradient glow = darkTheme ? sheenDark : sheenLight;
        stretch(glow, pill.top, pill.height() * 0.6f);
        sheen.setShader(glow);
        c.drawRect(pill, sheen);
        c.restore();

        // tepi dalam yang terang (kesan ketebalan kaca), lalu tepi tinta tipis di luar
        rim.setStrokeWidth(dp(1));
        rim.setColor(darkTheme ? 0x40FFFFFF : 0xB0FFFFFF);
        c.drawRoundRect(pill.left + dp(2), pill.top + dp(2), pill.right - dp(2), pill.bottom - dp(2), r, r, rim);
        outline.setStrokeWidth(dp(2));
        outline.setColor((0xD8 << 24) | (Neo.INK & 0x00FFFFFF));
        c.drawRoundRect(pill.left + dp(1), pill.top + dp(1), pill.right - dp(1), pill.bottom - dp(1), r, r, outline);

        // lensa tab aktif: tetesan kaca berwarna yang membesar dan melar saat digeser
        if (lensX >= 0 && getChildCount() > TABS) {
            float cy = pill.centerY();
            float rad = dp(23) * lensScale;
            float rx = rad * (1 + stretch), ry = rad * (1 - stretch * 0.25f);
            lensBox.set(lensX - rx, cy - ry, lensX + rx, cy + ry);
            lens.setShader(null);
            lens.setColor(dragging ? 0xB8C3B1F5 : 0xE6C3B1F5);
            c.drawRoundRect(lensBox, ry, ry, lens);
            stretch(lensGloss, lensBox.top, lensBox.height() / 2);
            lens.setShader(lensGloss);
            c.drawRoundRect(lensBox, ry, ry, lens);
            lensRim.setStrokeWidth(dp(1.5f));
            lensRim.setColor((0xCC << 24) | (Neo.INK & 0x00FFFFFF));
            c.drawRoundRect(lensBox, ry, ry, lensRim);
            lensBox.inset(dp(1.8f), dp(1.8f));
            lensRim.setStrokeWidth(dp(1f));
            lensRim.setColor(0x99FFFFFF);
            c.drawRoundRect(lensBox, ry, ry, lensRim);
        }
    }

    /** Bagian yang hanya jalan di Android 12+: gambar isi di belakang dock lalu buramkan. */
    @RequiresApi(31)
    private static final class Blur {
        static void draw(GlassDock d, Canvas c, RectF area) {
            int w = d.getWidth(), h = d.getHeight();
            RenderNode node = (RenderNode) d.blurNode;
            if (node == null) {
                node = new RenderNode("glass-dock");
                d.blurNode = node;
            }
            node.setPosition(0, 0, w, h);
            float radius = d.dp(14);
            node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));

            Canvas rc = node.beginRecording(w, h);
            try {
                rc.drawColor(Neo.BG);
                ViewGroup p = (ViewGroup) d.getParent();
                int me = p.indexOfChild(d);
                for (int i = 0; i < me; i++) {
                    View ch = p.getChildAt(i);
                    if (ch.getVisibility() != View.VISIBLE) continue;
                    rc.save();
                    rc.translate(ch.getLeft() - d.getLeft() + ch.getTranslationX(),
                            ch.getTop() - d.getTop() + ch.getTranslationY());
                    ch.draw(rc);
                    rc.restore();
                }
            } finally {
                node.endRecording();
            }
            c.drawRenderNode(node);
        }
    }
}
