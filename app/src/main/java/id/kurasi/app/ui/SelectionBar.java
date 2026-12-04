package id.kurasi.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.util.Neo;

/** Bilah bawah selama memilih banyak kartu: jumlah terpilih dan aksinya. */
final class SelectionBar {
    interface Actions {
        void close();

        void selectAll();

        void collage();

        void labels();

        void lend();

        void move();

        void sold();

        void trash();
    }

    private final TextView count;
    private final List<View> buttons = new ArrayList<>();

    SelectionBar(LinearLayout bar, Actions actions) {
        Context c = bar.getContext();
        bar.removeAllViews();

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView close = new ImageView(c);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(ColorStateList.valueOf(Neo.STAGE_TEXT));
        close.setBackgroundResource(R.drawable.bg_stage_button);
        close.setPadding(Neo.dp(c, 11), Neo.dp(c, 11), Neo.dp(c, 11), Neo.dp(c, 11));
        close.setContentDescription("Selesai memilih");
        close.setOnClickListener(v -> actions.close());
        top.addView(close, new LinearLayout.LayoutParams(Neo.dp(c, 44), Neo.dp(c, 44)));

        count = new TextView(c, null, 0, R.style.Neo_Display);
        count.setTextSize(22);
        count.setTextColor(Neo.STAGE_TEXT);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        // satu baris dan mengecil di layar sempit atau huruf besar, tidak dipatahkan per huruf
        count.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                count, 14, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Neo.dp(c, 30), 1);
        cl.setMarginStart(Neo.dp(c, 12));
        top.addView(count, cl);

        TextView all = Ui.chip(c, "Pilih semua", false, v -> actions.selectAll());
        top.addView(all);
        bar.addView(top);

        LinearLayout row = new LinearLayout(c);
        row.setBaselineAligned(false);
        buttons.add(action(row, "Label", R.drawable.ic_qr, Neo.CYAN, actions::labels));
        buttons.add(action(row, "Pinjam", R.drawable.ic_swap, Neo.SKY, actions::lend));
        buttons.add(action(row, "Pindah", R.drawable.ic_grid, Neo.LAVENDER, actions::move));
        buttons.add(action(row, "Kolase", R.drawable.ic_image, Neo.ACCENT, actions::collage));
        buttons.add(action(row, "Terjual", R.drawable.ic_check, Neo.MINT, actions::sold));
        buttons.add(action(row, "Hapus", R.drawable.ic_trash, Neo.PINK, actions::trash));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = Neo.dp(c, 10);
        bar.addView(row, rl);
    }

    private static View action(LinearLayout row, String text, int icon, int color, Runnable r) {
        Context c = row.getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Neo.flatOnFill(c, color, 14));
        box.setPadding(Neo.dp(c, 4), Neo.dp(c, 8), Neo.dp(c, 4), Neo.dp(c, 8));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> r.run());
        ImageView image = new ImageView(c);
        image.setImageResource(icon);
        image.setImageTintList(ColorStateList.valueOf(Neo.ON_FILL));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(image, new LinearLayout.LayoutParams(Neo.dp(c, 22), Neo.dp(c, 22)));
        TextView label = new TextView(c, null, 0, R.style.Neo_Mono);
        label.setText(text.toUpperCase(java.util.Locale.ROOT));
        label.setTextColor(Neo.ON_FILL);
        label.setTextSize(10);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setLetterSpacing(0f);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                label, 7, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        box.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(c, 15)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(Neo.dp(c, 6));
        row.addView(box, lp);
        return box;
    }

    void show(int selected) {
        count.setText(selected + " DIPILIH");
        for (View b : buttons) {
            b.setEnabled(selected > 0);
            b.setAlpha(selected > 0 ? 1f : 0.4f);
        }
    }
}
