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

/** Satu tombol pilihan bergaris tipis. Saat diketuk, daftar pilihan turun ke bawah. Hanya dibuat lewat kode. */
@android.annotation.SuppressLint("ViewConstructor")
public class Dropdown extends LinearLayout {
    public interface OnPick {
        void pick(int index);
    }

    private final String title;
    private final TextView value;
    private List<String> options;
    private int selected;
    private OnPick listener;

    public Dropdown(Context c, String title) {
        super(c);
        this.title = title;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Neo.dp(c, 14), 0, Neo.dp(c, 12), 0);
        setBackgroundResource(R.drawable.bg_thin);
        setClickable(true);
        setFocusable(true);

        value = new TextView(c, null, 0, R.style.Neo_Body);
        value.setMaxLines(1);
        value.setGravity(Gravity.CENTER_VERTICAL);
        value.setEllipsize(TextUtils.TruncateAt.END);
        // di layar sempit atau huruf besar, teksnya mengecil dulu sebelum terpotong
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                value, 10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        addView(value, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ImageView arrow = new ImageView(c);
        arrow.setImageResource(R.drawable.ic_chevron);
        arrow.setImageTintList(ColorStateList.valueOf(Neo.INK));
        addView(arrow, new LayoutParams(Neo.dp(c, 18), Neo.dp(c, 18)));

        setOnClickListener(v -> open());
    }

    /** [label] teks di tombol, boleh berbeda dari pilihan di daftar (misalnya ditambah jumlah kartu). */
    public void set(List<String> newOptions, int index, String label, OnPick l) {
        options = newOptions;
        selected = Math.max(0, Math.min(index, newOptions.size() - 1));
        listener = l;
        value.setText(label);
        setContentDescription(title + ": " + label);
    }

    private void open() {
        if (options == null) return;
        Context c = getContext();
        // lebar daftar minimal selebar tombol
        int width = Math.max(getWidth(), Neo.dp(c, 190));

        LinearLayout list = new LinearLayout(c);
        list.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(list);
        LinearLayout frame = new LinearLayout(c);
        frame.setBackground(Neo.card(c, Neo.PAPER, 16, 4));
        frame.setPadding(Neo.dp(c, 8), Neo.dp(c, 8), Neo.dp(c, 12), Neo.dp(c, 12));
        frame.addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // lebih dari 6 pilihan: tinggi dibatasi dan daftar bisa digulir; setengah baris ketujuh sengaja
        // terlihat supaya jelas masih ada pilihan di bawahnya
        int height = options.size() > 6 ? Neo.dp(c, 6 * 46 + 23 + 20) : ViewGroup.LayoutParams.WRAP_CONTENT;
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
                item.setBackground(Neo.flat(c, Neo.PRIMARY, 12));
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
        // pilihan aktif yang jauh di bawah langsung terlihat
        if (selected > 5) scroll.post(() -> scroll.scrollTo(0, Neo.dp(c, (selected - 4) * 46)));
    }
}
