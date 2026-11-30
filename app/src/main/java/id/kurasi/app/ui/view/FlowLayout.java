package id.kurasi.app.ui.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import id.kurasi.app.util.Neo;

/** Menyusun anak berjajar dan pindah baris kalau tidak muat, supaya tidak ada pilihan yang terpotong. */
public class FlowLayout extends ViewGroup {
    private final int rowGap;

    public FlowLayout(Context c) {
        this(c, null);
    }

    public FlowLayout(Context c, AttributeSet a) {
        super(c, a);
        rowGap = Neo.dp(c, 8);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int used = arrange(width, widthSpec, heightSpec, false);
        setMeasuredDimension(width, resolveSize(used, heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        arrange(r - l, 0, 0, true);
    }

    /** Hitung (dan kalau [place], tetapkan) posisi anak untuk lebar [width]. Mengembalikan tinggi seluruhnya. */
    private int arrange(int width, int widthSpec, int heightSpec, boolean place) {
        int room = width - getPaddingLeft() - getPaddingRight();
        int x = 0, y = getPaddingTop(), rowHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            if (!place) measureChildWithMargins(child, widthSpec, 0, heightSpec, 0);
            MarginLayoutParams p = (MarginLayoutParams) child.getLayoutParams();
            int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            if (x > 0 && x + p.getMarginStart() + w > room) {
                x = 0;
                y += rowHeight + rowGap;
                rowHeight = 0;
            }
            int left = getPaddingLeft() + x + p.getMarginStart();
            if (place) child.layout(left, y + p.topMargin, left + w, y + p.topMargin + h);
            x += p.getMarginStart() + w + p.getMarginEnd();
            rowHeight = Math.max(rowHeight, p.topMargin + h + p.bottomMargin);
        }
        return y + rowHeight + getPaddingBottom();
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    @Override
    public LayoutParams generateLayoutParams(AttributeSet attrs) {
        return new MarginLayoutParams(getContext(), attrs);
    }

    @Override
    protected LayoutParams generateLayoutParams(LayoutParams p) {
        return new MarginLayoutParams(p);
    }

    @Override
    protected boolean checkLayoutParams(LayoutParams p) {
        return p instanceof MarginLayoutParams;
    }
}
