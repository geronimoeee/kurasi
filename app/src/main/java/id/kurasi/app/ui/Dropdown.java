package id.kurasi.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.util.Neo;

/** Kolom pilihan: menampilkan nama filter dan nilainya. Saat diketuk, daftar pilihan turun ke bawah. */
public class Dropdown extends LinearLayout {
    public interface OnPick {
        void pick(int index);
    }

    private final TextView caption, value;
    private List<String> options;
    private int selected;
    private OnPick listener;

    public Dropdown(Context c, String title) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(Neo.dp(c, 12), Neo.dp(c, 6), Neo.dp(c, 10), Neo.dp(c, 9));
        setBackground(Neo.card(c, Neo.PAPER, 16, 3));
        setClickable(true);
        setFocusable(true);

        caption = new TextView(c, null, 0, R.style.Neo_Label);
        caption.setText(title);
        addView(caption);

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        value = new TextView(c, null, 0, R.style.Neo_Body);
        value.setTextSize(14);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(value, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView arrow = new ImageView(c);
        arrow.setImageResource(R.drawable.ic_chevron);
        arrow.setImageTintList(ColorStateList.valueOf(Neo.INK));
        row.addView(arrow, new LayoutParams(Neo.dp(c, 18), Neo.dp(c, 18)));
        addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setOnClickListener(v -> open());
    }

    public void set(List<String> newOptions, int index, OnPick l) {
        options = newOptions;
        selected = Math.max(0, Math.min(index, newOptions.size() - 1));
        listener = l;
        value.setText(options.get(selected));
        setContentDescription(caption.getText() + ": " + options.get(selected));
    }

    private void open() {
        if (options == null) return;
        Context c = getContext();
        // lebar daftar minimal selebar kolom, dan cukup untuk nama koleksi yang panjang
        int width = Math.max(getWidth(), Neo.dp(c, 190));

        LinearLayout list = new LinearLayout(c);
        list.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(list);
        LinearLayout frame = new LinearLayout(c);
        frame.setBackground(Neo.card(c, Neo.PAPER, 16, 4));
        frame.setPadding(Neo.dp(c, 8), Neo.dp(c, 8), Neo.dp(c, 12), Neo.dp(c, 12));
        frame.addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // lebih dari 6 pilihan: tinggi dibatasi dan daftar bisa digulir
        int height = options.size() > 6 ? Neo.dp(c, 6 * 46 + 36) : ViewGroup.LayoutParams.WRAP_CONTENT;
        PopupWindow popup = new PopupWindow(frame, width, height, true);
        popup.setBackgroundDrawable(new ColorDrawable(0));
        popup.setOutsideTouchable(true);

        for (int i = 0; i < options.size(); i++) {
            final int index = i;
            TextView item = new TextView(c, null, 0, R.style.Neo_Body);
            item.setText(options.get(i));
            item.setSingleLine(true);
            item.setEllipsize(TextUtils.TruncateAt.END);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(Neo.dp(c, 12), 0, Neo.dp(c, 12), 0);
            if (i == selected) {
                item.setBackground(Neo.flat(c, Neo.ACCENT, 12));
                item.setTextColor(Neo.ON_FILL);
            }
            item.setOnClickListener(v -> {
                popup.dismiss();
                if (listener != null) listener.pick(index);
            });
            list.addView(item, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(c, 46)));
        }
        // PopupWindow otomatis menggeser daftar supaya tidak keluar layar
        popup.showAsDropDown(this, 0, Neo.dp(c, 4));
    }
}
